"""Sinh migration phân khu nam/nữ cho dữ liệu đang có, giữ nguyên số người ở từng phòng theo từng giờ (số đo IoT).

Quy tắc khu: Tòa A nữ, Tòa B nam, Tòa C theo tầng (1 nam, 2 nữ, 3 nam). Không ai bị dời khỏi phòng đã ở:
  * Sinh viên chỉ ở một khu nhưng khác giới tính khu đó → đổi giới tính, họ tên đệm + tên (giữ họ), email, CCCD.
  * Sinh viên từng ở cả hai khu → phần hồ sơ ở khu không phải khu đang/ở gần nhất tách sang một sinh viên mới
    (cùng khóa, đúng giới tính khu). Chuyển phòng xuyên khu trong cùng một đơn: tách tại ngày chuyển (người cũ trả
    phòng, người mới nhận phòng bằng một đơn mới), yêu cầu chuyển phòng đó bị xóa.
  * Tài khoản thật (email không phải @example.edu.vn) đang ở sai khu → dời sang một giường trống đúng khu.
  * Đơn không có lưu trú (hết hạn/hủy/chờ nhận phòng) giữ giường sai khu → chuyển sang giường cùng giá đúng khu.

Cách dùng (từ thư mục smart-dormitory-management-system-server):
    python -I scripts/gender_zoning/main.py .env
Đọc DB ở chế độ chỉ đọc rồi ghi src/main/resources/database/migrations/2026_12_05_gender_zoning.sql.
"""
from __future__ import annotations

import collections
import hashlib
import random
import re
import sys
import uuid
from dataclasses import dataclass, field
from datetime import date, datetime, timedelta, timezone
from decimal import Decimal
from pathlib import Path
from typing import Any, Optional

import psycopg
from psycopg.rows import dict_row

SERVER_ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(SERVER_ROOT / "scripts" / "historical_data"))

from domain import StayMath  # noqa: E402
from people import (FEMALE_GIVEN, FEMALE_MIDDLE, MALE_GIVEN, MALE_MIDDLE, PHONE_PREFIXES,  # noqa: E402
                    PeopleFactory)
from sql_writer import SqlLiteral  # noqa: E402

OUTPUT = SERVER_ROOT / "src/main/resources/database/migrations/2026_12_05_gender_zoning.sql"
VN = timezone(timedelta(hours=7))
FEMALE, MALE = "female", "male"
NAMESPACE = uuid.UUID("0b8f7c3e-6a51-4d0e-9f7a-5c2e1d4b9a77")
SPLIT_NOTE = "Tách hồ sơ khi phân khu nam/nữ"
FAR_FUTURE = datetime(2999, 1, 1, tzinfo=timezone.utc)


class EnvDatabase:
    """Kết nối DB theo DB_URL/DB_USERNAME/DB_PASSWORD trong file .env, luôn ở chế độ chỉ đọc."""

    def __init__(self, env_path: Path):
        env: dict[str, str] = {}
        for line in env_path.read_text(encoding="utf-8").splitlines():
            if "=" in line and not line.lstrip().startswith("#"):
                key, value = line.split("=", 1)
                env[key.strip()] = value.strip().strip('"').strip("'")
        match = re.match(r"jdbc:postgresql://([^:/]+)(?::(\d+))?/([^?]+)(?:\?(.*))?", env["DB_URL"])
        host, port, name, query = match.groups()
        params = dict(p.split("=", 1) for p in (query or "").split("&") if "=" in p)
        self.connection = psycopg.connect(host=host, port=int(port or 5432), dbname=name, user=env["DB_USERNAME"],
                                          password=env["DB_PASSWORD"], sslmode=params.get("sslmode", "prefer"),
                                          row_factory=dict_row)
        self.connection.read_only = True

    def rows(self, sql: str) -> list[dict[str, Any]]:
        with self.connection.cursor() as cursor:
            cursor.execute(sql)
            return cursor.fetchall()

    def value(self, sql: str) -> Any:
        return next(iter(self.rows(sql)[0].values()))


class ZonePolicy:
    """Giới tính khu theo tòa/tầng."""

    BUILDINGS = {"Tòa A": FEMALE, "Tòa B": MALE}
    C_FLOORS = {1: MALE, 2: FEMALE, 3: MALE}
    C_BUILDING = "Tòa C"

    def __init__(self, buildings: dict[str, dict], floors: dict[str, dict]):
        self.buildings = buildings
        self.floors = floors

    @staticmethod
    def floor_number(floor: dict) -> Optional[int]:
        digits = "".join(ch for ch in floor["name"] if ch.isdigit())
        return int(digits) if digits else None

    def of_floor(self, floor_id: Optional[str]) -> Optional[str]:
        if floor_id is None:
            return None
        floor = self.floors[floor_id]
        building = self.buildings[floor["building_id"]]["name"]
        if building in self.BUILDINGS:
            return self.BUILDINGS[building]
        if building == self.C_BUILDING:
            return self.C_FLOORS.get(self.floor_number(floor))
        return None

    def of_building(self, building_id: str) -> Optional[str]:
        return self.BUILDINGS.get(self.buildings[building_id]["name"])

    def building_ids(self, name: str) -> str:
        return next(b["id"] for b in self.buildings.values() if b["name"] == name)


@dataclass
class Segment:
    """Một khoảng ở liên tục trên một giường, thuộc một đơn đăng ký."""

    student_id: str
    registration_id: str
    bed_id: str
    room_id: str
    floor_id: str
    building_id: str
    start: datetime
    end: datetime
    opened_by: str  # id dòng residency mở khoảng ở
    closed_by: Optional[str] = None

    def overlaps(self, start: datetime, end: datetime) -> bool:
        return self.start < end and start < self.end


@dataclass
class NewStudent:
    """Sinh viên tách ra từ một sinh viên ở cả hai khu."""

    id: str
    code: str
    full_name: str
    gender: str
    email: str
    phone: str
    cccd: str
    account_number: str
    source_id: str


@dataclass
class Plan:
    flips: dict[str, dict] = field(default_factory=dict)  # student id → {gender, full_name, email, cccd}
    splits: dict[str, NewStudent] = field(default_factory=dict)  # source id → new student
    moved_registrations: dict[str, str] = field(default_factory=dict)  # registration → new owner
    intra: list[dict] = field(default_factory=list)
    relocations: list[dict] = field(default_factory=list)
    rebinds: list[dict] = field(default_factory=list)
    boundaries: list[dict] = field(default_factory=list)  # dòng trả phòng chèn khi hai khoảng ở liền nhau đổi chủ


class Snapshot:
    """Dữ liệu đọc một lần từ DB."""

    def __init__(self, db: EnvDatabase):
        self.buildings = {r["id"]: r for r in db.rows("select id, name from buildings")}
        self.floors = {r["id"]: r for r in db.rows("select id, building_id, name from floors")}
        self.rooms = {r["id"]: r for r in db.rows("select id, code, floor_id, price from rooms")}
        self.beds = {r["id"]: r for r in db.rows("select id, room_id, status, student_id, code from beds")}
        self.users = {r["id"]: r for r in db.rows(
            "select u.*, s.student_code, s.cccd, s.account_number, s.account_holder from users u "
            "join students s on s.user_id = u.id where u.role = 'STUDENT'")}
        self.residency = db.rows("select * from residency_records order by student_id, effective_date, created_at")
        self.registrations = {r["id"]: r for r in db.rows("select * from registrations")}
        self.transfers = {r["id"]: r for r in db.rows("select * from room_transfer_requests")}
        self.check_ins = db.rows("select id, registration_id, room_transfer_request_id, bed_id from check_in_records")
        self.checkouts = db.rows("select id, student_id, bed_id, created_at, vacated_at from room_checkout_requests")
        self.maintenance = db.rows("select id, student_id, room_id, created_at from support_maintenance_requests")
        self.bills = db.rows("select id, room_id, period_from, period_to, member_ids, representative_id, paid_by "
                             "from room_utility_bill")
        self.bill_attempts = db.rows("select id, bill_id, student_id from room_utility_payment_attempt")
        self.handovers = db.rows("select id, room_id, representative_id, previous_representative_id, created_at "
                                 "from room_utility_handover")
        self.notifications = db.rows("select id, bill_id, recipient_ids, content, created_at "
                                     "from room_utility_notification")
        self.accounts = db.rows("select room_id, representative_id from room_utility_account")
        self.codes = {r["student_code"] for r in db.rows("select student_code from students")}
        self.usernames = {r["username"] for r in db.rows("select username from users")}
        self.cccds = {r["cccd"] for r in db.rows("select cccd from students where cccd is not null")}
        self.residency_codes = {r["code"] for r in self.residency}
        self.guard = db.rows("select (select count(*) from residency_records) residency, "
                             "(select count(*) from registrations) registrations, "
                             "(select max(created_at) from residency_records) last_residency, "
                             "(select max(created_at) from registrations) last_registration")[0]

    def bed_location(self, bed_id: str) -> tuple[str, str, str]:
        room = self.rooms[self.beds[bed_id]["room_id"]]
        floor = self.floors[room["floor_id"]]
        return room["id"], floor["id"], floor["building_id"]


class StayBuilder:
    """Dựng các khoảng ở từ residency_records (NEW mở, ROOM_TRANSFER đổi giường, CHECKOUT đóng)."""

    def __init__(self, snapshot: Snapshot):
        self.snapshot = snapshot

    def build(self) -> dict[str, list[Segment]]:
        by_student: dict[str, list[Segment]] = collections.defaultdict(list)
        open_: dict[str, Segment] = {}
        for row in self.snapshot.residency:
            sid, kind, moment = row["student_id"], row["record_type"], row["effective_date"]
            current = open_.pop(sid, None)
            if current is not None:
                current.end, current.closed_by = moment, row["id"]
                by_student[sid].append(current)
            if kind in ("NEW", "ROOM_TRANSFER"):
                room_id, floor_id, building_id = self.snapshot.bed_location(row["bed_id"])
                open_[sid] = Segment(sid, row["registration_id"], row["bed_id"], room_id, floor_id, building_id,
                                     moment, FAR_FUTURE, row["id"])
        for sid, segment in open_.items():
            by_student[sid].append(segment)
        return by_student


class NameForge:
    """Tên, email, CCCD, số điện thoại tất định theo id sinh viên (chạy lại ra cùng kết quả)."""

    def __init__(self, snapshot: Snapshot):
        self.snapshot = snapshot
        self.phones: set[str] = {u["phone"] for u in snapshot.users.values() if u["phone"]}

    @staticmethod
    def rng(*parts: object) -> random.Random:
        seed = hashlib.sha256("|".join(str(p) for p in parts).encode()).hexdigest()
        return random.Random(int(seed[:16], 16))

    def name(self, last: str, gender: str, *seed: object) -> str:
        rng = self.rng("name", *seed)
        middle = rng.choice(MALE_MIDDLE if gender == MALE else FEMALE_MIDDLE)
        given = rng.choice(MALE_GIVEN if gender == MALE else FEMALE_GIVEN)
        return f"{last} {middle} {given}"

    @staticmethod
    def email(full_name: str, code: str) -> str:
        return f"{PeopleFactory._slug(full_name)}.{code}@example.edu.vn"

    def cccd(self, old: Optional[str], gender: str, *seed: object) -> Optional[str]:
        if not old or len(old) < 4:
            return old
        digit = "2" if gender == MALE else "3"
        candidate = old[:3] + digit + old[4:]
        rng = self.rng("cccd", *seed)
        while candidate in self.snapshot.cccds and candidate != old:
            candidate = old[:3] + digit + old[4:6] + f"{rng.randint(0, 999999):06d}"
        self.snapshot.cccds.add(candidate)
        return candidate

    def phone(self, *seed: object) -> str:
        rng = self.rng("phone", *seed)
        while True:
            phone = rng.choice(PHONE_PREFIXES) + f"{rng.randint(0, 9_999_999):07d}"
            if phone not in self.phones:
                self.phones.add(phone)
                return phone


class ZoningPlanner:
    """Quyết định đổi/tách/dời cho từng sinh viên."""

    ACTIVE_HOLD = {"APPROVED", "PENDING", "AWAITING_PAYMENT", "PAID"}

    def __init__(self, snapshot: Snapshot, zones: ZonePolicy, segments: dict[str, list[Segment]]):
        self.s = snapshot
        self.zones = zones
        self.segments = segments
        self.names = NameForge(snapshot)
        self.plan = Plan()
        self.final_gender: dict[str, str] = {}

    def run(self) -> Plan:
        for sid, segs in sorted(self.segments.items()):
            self._student(sid, segs)
        self._boundaries()
        self._rebind_registrations_without_stay()
        return self.plan

    def row_owners(self) -> dict[str, str]:
        """Chủ của từng dòng residency sau khi tách hồ sơ."""
        owner = {r["id"]: r["student_id"] for r in self.s.residency}
        for row in self.s.residency:
            if row["registration_id"] in self.plan.moved_registrations:
                owner[row["id"]] = self.plan.moved_registrations[row["registration_id"]]
        for item in self.plan.intra:
            for row in self.s.residency:
                if row["registration_id"] == item["registration_id"]:
                    owner[row["id"]] = (item["before_owner"] if row["effective_date"] < item["moment"]
                                        else item["after_owner"])
        return owner

    def _boundaries(self) -> None:
        owner = self.row_owners()
        for segs in self.segments.values():
            for x in segs:
                if x.closed_by is None or owner[x.opened_by] == owner[x.closed_by]:
                    continue
                stay_end = self.s.registrations[x.registration_id]["stay_end_date"]
                reason = "Hết kỳ lưu trú" if x.end.astimezone(VN).date() >= stay_end else "Trả phòng trước hạn"
                self.plan.boundaries.append(dict(
                    id=str(uuid.uuid5(NAMESPACE, f"boundary|{x.opened_by}")), code=self._residency_code(x.end),
                    student_id=owner[x.opened_by], registration_id=x.registration_id, bed_id=x.bed_id,
                    moment=x.end, reason=reason, opened_by=x.opened_by))

    # -- sinh viên có lưu trú --------------------------------------------------------------------------------------
    def zone(self, segment: Segment) -> str:
        zone = self.zones.of_floor(segment.floor_id)
        if zone is None:
            raise ValueError(f"Phòng {self.s.rooms[segment.room_id]['code']} không thuộc khu nào")
        return zone

    def _student(self, sid: str, segs: list[Segment]) -> None:
        user = self.s.users[sid]
        zones = {self.zone(x) for x in segs}
        generated = (user["email"] or "").endswith("@example.edu.vn")
        if not generated:
            if zones != {user["gender"]}:
                self._relocate(sid, segs)
            self.final_gender[sid] = user["gender"]
            return
        latest = max(segs, key=lambda x: x.start)
        keep = self.zone(latest)
        if keep != user["gender"]:
            self._flip(sid, keep)
        self.final_gender[sid] = keep
        if len(zones) == 1:
            return
        other = FEMALE if keep == MALE else MALE
        new = self._new_student(sid, other)
        by_registration: dict[str, list[Segment]] = collections.defaultdict(list)
        for x in segs:
            by_registration[x.registration_id].append(x)
        for registration_id, parts in by_registration.items():
            part_zones = {self.zone(x) for x in parts}
            if part_zones == {other}:
                self.plan.moved_registrations[registration_id] = new.id
            elif len(part_zones) > 1:
                self._intra(sid, new, registration_id, sorted(parts, key=lambda x: x.start), keep)

    def _flip(self, sid: str, gender: str) -> None:
        user = self.s.users[sid]
        last = user["full_name"].split()[0]
        full_name = self.names.name(last, gender, sid)
        self.plan.flips[sid] = dict(gender=gender, full_name=full_name,
                                    email=self.names.email(full_name, user["student_code"]),
                                    cccd=self.names.cccd(user["cccd"], gender, sid), old_name=user["full_name"],
                                    old_gender=user["gender"])

    def _next_code(self, source_code: str) -> str:
        prefix = source_code[:2]
        sequence = 900
        while True:
            code = f"{prefix}{sequence:06d}"
            if code not in self.s.codes and code not in self.s.usernames:
                self.s.codes.add(code)
                return code
            sequence += 1

    def _new_student(self, sid: str, gender: str) -> NewStudent:
        user = self.s.users[sid]
        code = self._next_code(user["student_code"])
        last = user["full_name"].split()[0]
        full_name = self.names.name(last, gender, "split", sid)
        new = NewStudent(id=str(uuid.uuid5(NAMESPACE, f"split|{sid}")), code=code, full_name=full_name,
                         gender=gender, email=self.names.email(full_name, code), phone=self.names.phone("split", sid),
                         cccd=self.names.cccd(user["cccd"], gender, "split", sid), account_number=f"1903{code}",
                         source_id=sid)
        self.plan.splits[sid] = new
        self.final_gender[new.id] = gender
        return new

    def _intra(self, sid: str, new: NewStudent, registration_id: str, parts: list[Segment], keep: str) -> None:
        cut = next(i for i in range(1, len(parts)) if self.zone(parts[i]) != self.zone(parts[0]))
        before, after = parts[:cut], parts[cut:]
        if len({self.zone(x) for x in after}) > 1:
            raise ValueError(f"Đơn {registration_id} đổi khu nhiều lần, cần xử lý tay")
        before_owner = sid if self.zone(before[0]) == keep else new.id
        after_owner = sid if self.zone(after[0]) == keep else new.id
        transfer_row = next(r for r in self.s.residency if r["id"] == after[0].opened_by)
        registration = self.s.registrations[registration_id]
        moment = after[0].start
        start_day = moment.astimezone(VN).date()
        months = StayMath.months_inclusive(start_day, registration["stay_end_date"])
        self.plan.intra.append(dict(
            registration_id=registration_id, before_owner=before_owner, after_owner=after_owner,
            transfer_residency_id=transfer_row["id"], transfer_request_id=transfer_row["room_transfer_request_id"],
            moment=moment, start_day=start_day, months=months, before_bed=before[-1].bed_id, after_bed=after[0].bed_id,
            new_registration_id=str(uuid.uuid5(NAMESPACE, f"intra-registration|{registration_id}")),
            before_rows=[r["id"] for r in self.s.residency
                         if r["registration_id"] == registration_id and r["effective_date"] < moment],
            later_rows=[r["id"] for r in self.s.residency
                        if r["registration_id"] == registration_id and r["effective_date"] > moment]))

    def _residency_code(self, moment: datetime) -> str:
        day = moment.astimezone(timezone.utc).date()
        for sequence in range(900, 1000):
            code = f"RSD{day:%Y%m%d}{sequence:03d}"
            if code not in self.s.residency_codes:
                self.s.residency_codes.add(code)
                return code
        raise ValueError("Hết mã hồ sơ lưu trú")

    def _relocate(self, sid: str, segs: list[Segment]) -> None:
        current = [x for x in segs if x.end == FAR_FUTURE]
        if len(segs) != 1 or len(current) != 1:
            raise ValueError(f"Tài khoản thật {self.s.users[sid]['username']} có lịch sử phức tạp, cần xử lý tay")
        gender = self.s.users[sid]["gender"]
        seg = current[0]
        target = self._free_bed(gender, prefer_price=self.s.rooms[seg.room_id]["price"])
        self.plan.relocations.append(dict(student_id=sid, registration_id=seg.registration_id, from_bed=seg.bed_id,
                                          to_bed=target, residency_id=seg.opened_by))

    def _occupied_rooms_gender(self) -> dict[str, set[str]]:
        result: dict[str, set[str]] = collections.defaultdict(set)
        for sid, segs in self.segments.items():
            for x in segs:
                if x.end == FAR_FUTURE:
                    result[x.room_id].add(sid)
        return result

    def _free_bed(self, gender: str, prefer_price: Optional[Decimal] = None) -> str:
        taken = {r["to_bed"] for r in self.plan.relocations} | {r["bed_id"] for r in self.plan.rebinds if r["hold"]}
        candidates = []
        for bed in self.s.beds.values():
            room = self.s.rooms[bed["room_id"]]
            if bed["status"] != "AVAILABLE" or bed["student_id"] or bed["id"] in taken:
                continue
            if self.zones.of_floor(room["floor_id"]) != gender:
                continue
            candidates.append((room["price"] != prefer_price, room["code"], bed["code"], bed["id"]))
        if not candidates:
            raise ValueError(f"Không còn giường trống cho khu {gender}")
        return sorted(candidates)[0][3]

    # -- đơn không có lưu trú --------------------------------------------------------------------------------------
    def _rebind_registrations_without_stay(self) -> None:
        with_stay = {r["registration_id"] for r in self.s.residency if r["registration_id"]}
        for registration in sorted(self.s.registrations.values(), key=lambda r: r["id"]):
            if registration["id"] in with_stay or registration["floor_id"] is None:
                continue
            owner = registration["student_id"]
            gender = self.final_gender.get(owner) or self.s.users[owner]["gender"]
            if self.zones.of_floor(registration["floor_id"]) in (None, gender):
                continue
            hold = registration["status"] in self.ACTIVE_HOLD and registration["bed_id"] is not None
            if registration["bed_id"] is not None:
                price = self.s.rooms[self.s.beds[registration["bed_id"]]["room_id"]]["price"]
                bed_id = self._free_bed(gender, price) if hold else self._same_price_bed(gender, price)
                room_id, floor_id, building_id = self.s.bed_location(bed_id)
            else:
                bed_id, floor_id = None, self._equivalent_floor(registration["floor_id"], gender)
                building_id = self.s.floors[floor_id]["building_id"]
            self.plan.rebinds.append(dict(registration_id=registration["id"], bed_id=bed_id, floor_id=floor_id,
                                          building_id=building_id, hold=hold,
                                          old_bed=registration["bed_id"]))

    def _same_price_bed(self, gender: str, price: Decimal) -> str:
        candidates = sorted(
            (self.s.rooms[b["room_id"]]["price"] != price, self.s.rooms[b["room_id"]]["code"], b["code"], b["id"])
            for b in self.s.beds.values() if self.zones.of_floor(self.s.rooms[b["room_id"]]["floor_id"]) == gender)
        return candidates[0][3]

    def _equivalent_floor(self, floor_id: str, gender: str) -> str:
        number = ZonePolicy.floor_number(self.s.floors[floor_id])
        options = sorted((ZonePolicy.floor_number(f) != number, f["name"], f["id"]) for f in self.s.floors.values()
                         if self.zones.of_floor(f["id"]) == gender)
        return options[0][2]


class SqlEmitter:
    """Xuất kế hoạch thành một khối DO (chạy trọn hoặc không), có kiểm tra dữ liệu chưa đổi kể từ lúc sinh."""

    def __init__(self, snapshot: Snapshot, zones: ZonePolicy, segments: dict[str, list[Segment]], plan: Plan):
        self.s = snapshot
        self.zones = zones
        self.segments = segments
        self.plan = plan
        self.lines: list[str] = []

    @staticmethod
    def q(value: Any) -> str:
        return SqlLiteral.of(value)

    def emit(self, line: str = "") -> None:
        self.lines.append(line)

    def render(self) -> str:
        g = self.s.guard
        self.emit("-- @statement-separator: EOF")
        self.emit("-- Phân khu nam/nữ: Tòa A nữ, Tòa B nam, Tòa C tầng 1 nam - tầng 2 nữ - tầng 3 nam.")
        self.emit("-- Sinh bởi scripts/gender_zoning/main.py. Không dời ai khỏi phòng đã ở nên số người từng phòng theo")
        self.emit("-- giờ (số đo IoT, hóa đơn điện nước) giữ nguyên. Đã phân khu (Tòa A = FEMALE) thì bỏ qua; dữ liệu")
        self.emit("-- khác lúc sinh thì bỏ qua cả khối. Mọi lỗi đều được hoàn tác.")
        self.emit("DO $gender_zoning$")
        self.emit("BEGIN")
        self.emit("  IF EXISTS (SELECT 1 FROM buildings WHERE name = 'Tòa A' AND gender = 'FEMALE') THEN")
        self.emit("    RAISE NOTICE 'Đã phân khu nam/nữ, bỏ qua'; RETURN;")
        self.emit("  END IF;")
        self.emit(f"  IF (SELECT count(*) FROM residency_records) <> {g['residency']}"
                  f" OR (SELECT count(*) FROM registrations) <> {g['registrations']}"
                  f" OR (SELECT max(created_at) FROM residency_records) IS DISTINCT FROM {self.q(g['last_residency'])}"
                  f" OR (SELECT max(created_at) FROM registrations) IS DISTINCT FROM {self.q(g['last_registration'])}"
                  " THEN")
        self.emit("    RAISE NOTICE 'Bỏ qua phân khu: dữ liệu lưu trú/đơn đã thay đổi kể từ lúc sinh migration'; RETURN;")
        self.emit("  END IF;")
        expected = {sid: self.s.users[sid]["gender"] for sid in set(self.plan.flips) | set(self.plan.splits)}
        if expected:
            pairs = ", ".join(f"({self.q(k)}, {self.q(v)})" for k, v in sorted(expected.items()))
            self.emit(f"  IF EXISTS (SELECT 1 FROM (VALUES {pairs}) e(id, gender) LEFT JOIN users u ON u.id = e.id"
                      " WHERE u.gender IS DISTINCT FROM e.gender) THEN")
            self.emit("    RAISE NOTICE 'Bỏ qua phân khu: giới tính sinh viên đã thay đổi'; RETURN;")
            self.emit("  END IF;")
        self._splits()
        self._intra()
        self._boundaries()
        self._flips()
        self._relocations()
        self._rebinds()
        self._zones()
        if self.plan.splits:
            self.emit("  DROP TABLE IF EXISTS zoning_student;")
        self.emit("  RAISE NOTICE 'Đã phân khu nam/nữ';")
        self.emit("END")
        self.emit("$gender_zoning$;")
        return "\n".join(self.lines) + "\n"

    # -- tách hồ sơ ------------------------------------------------------------------------------------------------
    def _new_segments(self, source: str, new_id: str) -> list[Segment]:
        moved = {k for k, v in self.plan.moved_registrations.items() if v == new_id}
        result = [x for x in self.segments[source] if x.registration_id in moved]
        for item in self.plan.intra:
            parts = [x for x in self.segments[source] if x.registration_id == item["registration_id"]]
            if item["after_owner"] == new_id:
                result += [x for x in parts if x.start >= item["moment"]]
            if item["before_owner"] == new_id:
                result += [x for x in parts if x.start < item["moment"]]
        return result

    def _splits(self) -> None:
        if self.plan.splits:
            self.emit("  DROP TABLE IF EXISTS zoning_student;")
            self.emit("  CREATE TEMP TABLE zoning_student AS SELECT * FROM students WITH NO DATA;")
        for source, new in sorted(self.plan.splits.items()):
            q = self.q
            self.emit(f"  -- tách {self.s.users[source]['student_code']} → {new.code}")
            self.emit("  INSERT INTO users (id, username, password_hash, full_name, email, phone, role, gender, "
                      "birth_date, address, is_active, created_at)")
            self.emit(f"  SELECT {q(new.id)}, {q(new.code)}, password_hash, {q(new.full_name)}, {q(new.email)}, "
                      f"{q(new.phone)}, role, {q(new.gender)}, birth_date, address, is_active, created_at "
                      f"FROM users WHERE id = {q(source)};")
            self.emit("  DELETE FROM zoning_student;")
            self.emit(f"  INSERT INTO zoning_student SELECT * FROM students WHERE user_id = {q(source)};")
            self.emit(f"  UPDATE zoning_student SET user_id = {q(new.id)}, student_code = {q(new.code)}, "
                      f"cccd = {q(new.cccd)}, account_number = {q(new.account_number)}, "
                      f"account_holder = {q(new.full_name)}, building = NULL, room_number = NULL, floor = NULL, "
                      "bed_number = NULL, start_date = NULL, end_date = NULL;")
            self.emit("  INSERT INTO students SELECT * FROM zoning_student;")
            self.emit("  INSERT INTO student_emergency_contacts (id, student_id, full_name, relationship, phone, "
                      "address, created_at, updated_at)")
            self.emit(f"  SELECT md5({q(new.id)} || id)::uuid::varchar, {q(new.id)}, full_name, relationship, phone, "
                      f"address, created_at, updated_at FROM student_emergency_contacts WHERE student_id = {q(source)};")
            moved = sorted(k for k, v in self.plan.moved_registrations.items() if v == new.id)
            if moved:
                ids = ", ".join(q(x) for x in moved)
                self.emit(f"  UPDATE registrations SET student_id = {q(new.id)} WHERE id IN ({ids});")
                self.emit(f"  UPDATE residency_records SET student_id = {q(new.id)}, student_code = {q(new.code)} "
                          f"WHERE registration_id IN ({ids});")
            self._follow_segments(source, new)

    def _follow_segments(self, source: str, new: NewStudent) -> None:
        """Các yêu cầu, hóa đơn điện nước, thông báo phát sinh trong khoảng ở của người mới."""
        q = self.q
        segs = self._new_segments(source, new.id)
        profile = (f"student_id = {q(new.id)}, student_code = {q(new.code)}, student_name = {q(new.full_name)}, "
                   f"email = {q(new.email)}, phone = {q(new.phone)}")
        for row in self.s.checkouts:
            if row["student_id"] == source and any(
                    x.bed_id == row["bed_id"] and x.start <= row["created_at"] <= x.end + timedelta(days=1)
                    for x in segs):
                self.emit(f"  UPDATE room_checkout_requests SET {profile} WHERE id = {q(row['id'])};")
        for row in self.s.transfers.values():
            if row["student_id"] == source and row["id"] not in {i["transfer_request_id"] for i in self.plan.intra} \
                    and any(x.bed_id == row["current_bed_id"] and x.start <= row["created_at"] <= x.end for x in segs):
                self.emit(f"  UPDATE room_transfer_requests SET {profile} WHERE id = {q(row['id'])};")
        for row in self.s.maintenance:
            if row["student_id"] == source and any(
                    x.room_id == row["room_id"] and x.start <= row["created_at"] <= x.end for x in segs):
                self.emit(f"  UPDATE support_maintenance_requests SET {profile} WHERE id = {q(row['id'])};")
        moved_bills = set()
        for bill in self.s.bills:
            start = datetime.combine(bill["period_from"], datetime.min.time(), VN)
            end = datetime.combine(bill["period_to"], datetime.min.time(), VN) + timedelta(days=1)
            if not any(x.room_id == bill["room_id"] and x.overlaps(start, end) for x in segs):
                continue
            members = (bill["member_ids"] or "").split(",")
            if source not in members and source not in (bill["representative_id"], bill["paid_by"]):
                continue
            moved_bills.add(bill["id"])
            new_members = ",".join(new.id if m == source else m for m in members) if bill["member_ids"] else None
            self.emit(f"  UPDATE room_utility_bill SET member_ids = {q(new_members)}, "
                      f"representative_id = CASE WHEN representative_id = {q(source)} THEN {q(new.id)} "
                      "ELSE representative_id END, "
                      f"paid_by = CASE WHEN paid_by = {q(source)} THEN {q(new.id)} ELSE paid_by END "
                      f"WHERE id = {q(bill['id'])};")
        for attempt in self.s.bill_attempts:
            if attempt["bill_id"] in moved_bills and attempt["student_id"] == source:
                self.emit(f"  UPDATE room_utility_payment_attempt SET student_id = {q(new.id)} "
                          f"WHERE id = {q(attempt['id'])};")
        for row in self.s.handovers:
            if any(x.room_id == row["room_id"] and x.start <= row["created_at"] <= x.end for x in segs) and \
                    source in (row["representative_id"], row["previous_representative_id"]):
                self.emit(f"  UPDATE room_utility_handover SET "
                          f"representative_id = CASE WHEN representative_id = {q(source)} THEN {q(new.id)} "
                          "ELSE representative_id END, previous_representative_id = CASE WHEN "
                          f"previous_representative_id = {q(source)} THEN {q(new.id)} "
                          f"ELSE previous_representative_id END WHERE id = {q(row['id'])};")
        old_name = self.s.users[source]["full_name"]
        for row in self.s.notifications:
            recipients = (row["recipient_ids"] or "").split(",")
            in_period = row["bill_id"] in moved_bills or (
                source in recipients and any(x.start <= row["created_at"] <= x.end for x in segs))
            if not in_period or source not in recipients:
                continue
            new_recipients = ",".join(new.id if r == source else r for r in recipients)
            content = (row["content"] or "").replace(old_name, new.full_name)
            self.emit(f"  UPDATE room_utility_notification SET recipient_ids = {q(new_recipients)}, "
                      f"content = {q(content)} WHERE id = {q(row['id'])};")

    def _intra(self) -> None:
        q = self.q
        for item in self.plan.intra:
            registration = self.s.registrations[item["registration_id"]]
            owner = item["after_owner"]
            room_id, floor_id, building_id = self.s.bed_location(item["after_bed"])
            b_room, b_floor, b_building = self.s.bed_location(item["before_bed"])
            code = self._code_of(owner)
            amount = (registration["monthly_price"] or Decimal(0)) * item["months"]
            self.emit(f"  -- chuyển phòng xuyên khu của đơn {registration['id']}: tách tại {item['start_day']}")
            self.emit("  INSERT INTO registrations (id, student_id, campaign_id, cohort, building_id, floor_id, bed_id, "
                      "total_amount, stay_start_date, stay_end_date, total_months, billed_months, monthly_price, "
                      "bed_handover_pending, status, paid_at, processed_note, processed_by, processed_by_user_id, "
                      "processed_at, created_at, updated_at)")
            self.emit(f"  SELECT {q(item['new_registration_id'])}, {q(owner)}, campaign_id, cohort, {q(building_id)}, "
                      f"{q(floor_id)}, {q(item['after_bed'])}, {q(amount)}, {q(item['start_day'])}, stay_end_date, "
                      f"{q(item['months'])}, {q(item['months'])}, monthly_price, false, status, {q(item['moment'])}, "
                      f"{q(SPLIT_NOTE)}, processed_by, processed_by_user_id, {q(item['moment'])}, "
                      f"{q(item['moment'])}, {q(item['moment'])} FROM registrations WHERE id = {q(registration['id'])};")
            self.emit(f"  UPDATE registrations SET student_id = {q(item['before_owner'])}, "
                      f"building_id = {q(b_building)}, floor_id = {q(b_floor)}, bed_id = {q(item['before_bed'])} "
                      f"WHERE id = {q(registration['id'])};")
            self.emit("  UPDATE check_in_records SET room_transfer_request_id = NULL, check_in_type = 'REGISTRATION', "
                      f"registration_id = {q(item['new_registration_id'])} "
                      f"WHERE room_transfer_request_id = {q(item['transfer_request_id'])};")
            self.emit(f"  UPDATE residency_records SET record_type = 'NEW', student_id = {q(owner)}, "
                      f"student_code = {q(code)}, registration_id = {q(item['new_registration_id'])}, "
                      "old_building_id = NULL, old_floor_id = NULL, old_bed_id = NULL, room_transfer_request_id = NULL "
                      f"WHERE id = {q(item['transfer_residency_id'])};")
            if item["later_rows"]:
                ids = ", ".join(q(x) for x in item["later_rows"])
                self.emit(f"  UPDATE residency_records SET student_id = {q(owner)}, student_code = {q(code)}, "
                          f"registration_id = {q(item['new_registration_id'])} WHERE id IN ({ids});")
            before_code = self._code_of(item["before_owner"])
            ids = ", ".join(q(x) for x in item["before_rows"])
            self.emit(f"  UPDATE residency_records SET student_id = {q(item['before_owner'])}, "
                      f"student_code = {q(before_code)} WHERE id IN ({ids});")
            transfer = q(item["transfer_request_id"])
            for table in ("room_transfer_asset_evaluation_evidence",):
                self.emit(f"  DELETE FROM {table} WHERE evaluation_id IN (SELECT id FROM "
                          f"room_transfer_asset_evaluations WHERE room_transfer_request_id = {transfer});")
            self.emit(f"  DELETE FROM room_transfer_asset_evaluations WHERE room_transfer_request_id = {transfer};")
            for table in ("room_transfer_request_attachments", "room_transfer_request_refund_proofs"):
                self.emit(f"  DELETE FROM {table} WHERE request_id = {transfer};")
            self.emit(f"  UPDATE residency_records SET room_transfer_request_id = NULL "
                      f"WHERE room_transfer_request_id = {transfer};")
            self.emit(f"  DELETE FROM room_transfer_requests WHERE id = {transfer};")

    def _boundaries(self) -> None:
        q = self.q
        for item in self.plan.boundaries:
            room_id, floor_id, building_id = self.s.bed_location(item["bed_id"])
            self.emit("  INSERT INTO residency_records (id, code, student_id, student_code, record_type, building_id, "
                      "floor_id, bed_id, registration_id, effective_date, ended_reason, stay_start_date, "
                      "monthly_price, created_at)")
            self.emit(f"  SELECT {q(item['id'])}, {q(item['code'])}, {q(item['student_id'])}, "
                      f"{q(self._code_of(item['student_id']))}, 'CHECKOUT', {q(building_id)}, {q(floor_id)}, "
                      f"{q(item['bed_id'])}, {q(item['registration_id'])}, {q(item['moment'])}, {q(item['reason'])}, "
                      f"stay_start_date, monthly_price, {q(item['moment'])} FROM residency_records "
                      f"WHERE id = {q(item['opened_by'])};")

    def _code_of(self, student_id: str) -> str:
        for new in self.plan.splits.values():
            if new.id == student_id:
                return new.code
        return self.s.users[student_id]["student_code"]

    # -- đổi giới tính ---------------------------------------------------------------------------------------------
    def _flips(self) -> None:
        q = self.q
        for sid, flip in sorted(self.plan.flips.items()):
            self.emit(f"  -- đổi {self.s.users[sid]['student_code']}: {flip['old_name']} → {flip['full_name']}")
            self.emit(f"  UPDATE users SET gender = {q(flip['gender'])}, full_name = {q(flip['full_name'])}, "
                      f"email = {q(flip['email'])} WHERE id = {q(sid)};")
            self.emit(f"  UPDATE students SET cccd = {q(flip['cccd'])}, account_holder = {q(flip['full_name'])} "
                      f"WHERE user_id = {q(sid)};")
            for table in ("room_checkout_requests", "room_transfer_requests", "support_maintenance_requests",
                          "bills", "refund_log"):
                extra = ", email = " + q(flip["email"]) if table not in ("bills", "refund_log") else ""
                self.emit(f"  UPDATE {table} SET student_name = {q(flip['full_name'])}{extra} "
                          f"WHERE student_id = {q(sid)};")
            rooms = {x.room_id for x in self.segments.get(sid, [])}
            room_bills = [b["id"] for b in self.s.bills if b["room_id"] in rooms]
            bill_filter = f" OR bill_id IN ({', '.join(q(b) for b in room_bills)})" if room_bills else ""
            self.emit(f"  UPDATE room_utility_notification SET content = replace(content, {q(flip['old_name'])}, "
                      f"{q(flip['full_name'])}) WHERE position({q(flip['old_name'])} in content) > 0 AND "
                      f"(recipient_ids LIKE {q('%' + sid + '%')}{bill_filter});")

    # -- dời tài khoản thật / đổi giường đơn không lưu trú ---------------------------------------------------------
    def _relocations(self) -> None:
        q = self.q
        for item in self.plan.relocations:
            room_id, floor_id, building_id = self.s.bed_location(item["to_bed"])
            room = self.s.rooms[room_id]
            bed = self.s.beds[item["to_bed"]]
            floor = self.s.floors[floor_id]
            sid = item["student_id"]
            self.emit(f"  -- dời {self.s.users[sid]['student_code']} sang {room['code']}")
            self.emit(f"  UPDATE beds SET status = 'AVAILABLE', student_id = NULL WHERE id = {q(item['from_bed'])};")
            self.emit(f"  UPDATE beds SET status = 'OCCUPIED', student_id = {q(sid)} WHERE id = {q(item['to_bed'])};")
            self.emit(f"  UPDATE registrations SET building_id = {q(building_id)}, floor_id = {q(floor_id)}, "
                      f"bed_id = {q(item['to_bed'])} WHERE id = {q(item['registration_id'])};")
            self.emit(f"  UPDATE residency_records SET building_id = {q(building_id)}, floor_id = {q(floor_id)}, "
                      f"bed_id = {q(item['to_bed'])} WHERE registration_id = {q(item['registration_id'])};")
            self.emit(f"  UPDATE check_in_records SET bed_id = {q(item['to_bed'])} "
                      f"WHERE registration_id = {q(item['registration_id'])};")
            self.emit(f"  UPDATE students SET building = {q(self.s.buildings[building_id]['name'])}, "
                      f"room_number = {q(room['code'])}, floor = {q(ZonePolicy.floor_number(floor))}, "
                      f"bed_number = {q(bed['code'])} WHERE user_id = {q(sid)};")
            old_room = self.s.beds[item["from_bed"]]["room_id"]
            self.emit(f"  UPDATE room_utility_account SET representative_id = NULL WHERE room_id = {q(old_room)} "
                      f"AND representative_id = {q(sid)};")

    def _rebinds(self) -> None:
        q = self.q
        for item in self.plan.rebinds:
            self.emit(f"  UPDATE registrations SET building_id = {q(item['building_id'])}, "
                      f"floor_id = {q(item['floor_id'])}, bed_id = {q(item['bed_id'])} "
                      f"WHERE id = {q(item['registration_id'])};")
            if item["hold"] and item["old_bed"]:
                self.emit(f"  UPDATE beds SET status = b.status, student_id = b.student_id FROM beds b "
                          f"WHERE beds.id = {q(item['bed_id'])} AND b.id = {q(item['old_bed'])};")
                self.emit(f"  UPDATE beds SET status = 'AVAILABLE', student_id = NULL WHERE id = {q(item['old_bed'])};")

    def _zones(self) -> None:
        q = self.q
        for name, gender in ZonePolicy.BUILDINGS.items():
            building_id = self.zones.building_ids(name)
            self.emit(f"  UPDATE buildings SET gender = {q(gender.upper())} WHERE id = {q(building_id)};")
            self.emit(f"  UPDATE floors SET gender = {q(gender.upper())} WHERE building_id = {q(building_id)};")
        c_id = self.zones.building_ids(ZonePolicy.C_BUILDING)
        self.emit(f"  UPDATE buildings SET gender = NULL WHERE id = {q(c_id)};")
        for floor in self.s.floors.values():
            if floor["building_id"] == c_id:
                gender = ZonePolicy.C_FLOORS[ZonePolicy.floor_number(floor)]
                self.emit(f"  UPDATE floors SET gender = {q(gender.upper())} WHERE id = {q(floor['id'])};")


class GenderZoningJob:
    """Đọc DB, lập kế hoạch, kiểm tra và ghi file migration."""

    def __init__(self, env_path: Path, output: Path):
        self.env_path = env_path
        self.output = output

    def run(self) -> None:
        db = EnvDatabase(self.env_path)
        snapshot = Snapshot(db)
        zones = ZonePolicy(snapshot.buildings, snapshot.floors)
        segments = StayBuilder(snapshot).build()
        plan = ZoningPlanner(snapshot, zones, segments).run()
        self.output.write_text(SqlEmitter(snapshot, zones, segments, plan).render(), encoding="utf-8", newline="\n")
        print(f"đổi giới tính: {len(plan.flips)}, tách hồ sơ: {len(plan.splits)}, "
              f"dòng trả phòng chèn tại ranh giới: {len(plan.boundaries)}, "
              f"(chuyển phòng xuyên khu: {len(plan.intra)}), dời tài khoản thật: {len(plan.relocations)}, "
              f"đổi giường đơn không lưu trú: {len(plan.rebinds)}")
        print(f"đã ghi {self.output}")


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    GenderZoningJob(Path(sys.argv[1] if len(sys.argv) > 1 else ".env"), OUTPUT).run()
