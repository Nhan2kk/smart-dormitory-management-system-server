"""Điều phối mô phỏng 5 đợt đăng ký trong quá khứ theo đúng thứ tự thời gian rồi ghi migration."""
from __future__ import annotations

import random
from datetime import date, datetime, timedelta
from decimal import Decimal
from typing import Optional

from domain import Bed, Campaign, Clock, IdFactory, Registration, ResidencyCodeSequence, Stay, Student
from maintenance import MaintenanceDesk
from people import PeopleFactory
from residency import BedLedger, RegistrationDesk, ResidencyOffice, RowFactory, SepayRecorder
from snapshot import Facility
from sql_writer import MigrationWriter, RawSql, SqlLiteral
from telemetry import ConsumptionProfile, MongoState, TelemetryBook
from utility import NOVEMBER_SCHEDULE, TariffBook, UtilityDesk

STUDENTS_PER_COHORT = 200


class CampaignCatalog:
    """Năm đợt lịch sử: kỳ năm học tách đợt năm 2 (ở từ 01/08) và tân sinh viên (ở từ 15/08), hè 01/06–31/07."""

    def __init__(self, ids: IdFactory, current_pool: set[str]):
        def code(year: int, key: str) -> str:
            return ids.hex_code(f"DK{year % 100:02d}", 8, "campaign", key)

        instructions = ("Sinh viên mang theo CCCD và giấy báo nhập học (tân sinh viên) khi nhận phòng; "
                        "hoàn tất biên bản nhận phòng trên ứng dụng trong 7 ngày kể từ ngày bắt đầu ở.")
        self.instructions = instructions
        self.c1 = Campaign("y25-s2", ids.uuid("campaign", "y25-s2"), code(2025, "y25-s2"),
                           "Đăng ký KTX năm học 2025-2026 dành cho sinh viên năm 2",
                           "Đợt ưu tiên cho sinh viên khóa 2024 (năm 2) đăng ký chỗ ở năm học 2025-2026.",
                           ["2024-2025"], Clock.vn(date(2025, 6, 1), 8), Clock.vn(date(2025, 7, 25), 23, 59),
                           date(2025, 8, 1), date(2026, 5, 31), 45, {"2024-2025": 45},
                           Clock.vn(date(2025, 5, 20), 9, 30))
        self.c2 = Campaign("y25-k25", ids.uuid("campaign", "y25-k25"), code(2025, "y25-k25"),
                           "Đăng ký KTX năm học 2025-2026 dành cho tân sinh viên K2025",
                           "Tân sinh viên khóa 2025 đăng ký ngay khi nhập học; đăng ký trong kỳ chỉ đóng tiền từ ngày đăng ký.",
                           ["2025-2026"], Clock.vn(date(2025, 8, 1), 7), Clock.vn(date(2025, 10, 31), 23, 59),
                           date(2025, 8, 15), date(2026, 5, 31), 70, {"2025-2026": 70},
                           Clock.vn(date(2025, 7, 15), 10, 0))
        self.c3 = Campaign("su26", ids.uuid("campaign", "su26"), code(2026, "su26"), "Đăng ký KTX hè 2026",
                           "Chỗ ở hai tháng hè cho sinh viên năm 1 và năm 2 của năm học 2025-2026.",
                           ["2025-2026", "2024-2025"], Clock.vn(date(2026, 5, 1), 8), Clock.vn(date(2026, 5, 25), 23, 59),
                           date(2026, 6, 1), date(2026, 7, 31), 45, {"2025-2026": 30, "2024-2025": 15},
                           Clock.vn(date(2026, 4, 20), 9, 0))
        self.c4 = Campaign("y26-s2", ids.uuid("campaign", "y26-s2"), code(2026, "y26-s2"),
                           "Đăng ký KTX năm học 2026-2027 dành cho sinh viên năm 2",
                           "Đợt ưu tiên cho sinh viên khóa 2025 (năm 2) đăng ký sớm chỗ ở năm học 2026-2027.",
                           ["2025-2026"], Clock.vn(date(2026, 6, 1), 8), Clock.vn(date(2026, 7, 25), 23, 59),
                           date(2026, 8, 1), date(2027, 5, 31), 40, {"2025-2026": 40},
                           Clock.vn(date(2026, 5, 18), 14, 0), bed_pool=current_pool)
        self.c5 = Campaign("y26-k26", ids.uuid("campaign", "y26-k26"), code(2026, "y26-k26"),
                           "Đăng ký KTX năm học 2026-2027 dành cho tân sinh viên K2026",
                           "Tân sinh viên khóa 2026 đăng ký ngay khi nhập học; đăng ký trong kỳ chỉ đóng tiền từ ngày đăng ký.",
                           ["2026-2027"], Clock.vn(date(2026, 8, 1), 7), Clock.vn(date(2026, 10, 31), 23, 59),
                           date(2026, 8, 15), date(2027, 5, 31), 50, {"2026-2027": 50},
                           Clock.vn(date(2026, 7, 14), 10, 30), bed_pool=current_pool)

    def all(self) -> list[Campaign]:
        return [self.c1, self.c2, self.c3, self.c4, self.c5]


class HistoricalPricing:
    """Giá lịch sử theo tòa: mọi phòng trong tòa chung một giá (giá tòa). Tòa đang để giá test (vd 5.000đ cho đợt
    hiện tại) thì dùng giá thật mặc định.

    Chỉ đổi giá trong bộ nhớ của bộ sinh (ảnh chụp vào đơn đăng ký, hồ sơ lưu trú, trả phòng); không ghi giá vào DB.
    """

    TEST_PRICE_BELOW = Decimal(100_000)
    REAL_DEFAULT_PRICE = Decimal(1_600_000)

    @classmethod
    def apply(cls, facility: Facility) -> list[str]:
        prices = {}
        for building in facility.buildings.values():
            real = building.base_price if building.base_price >= cls.TEST_PRICE_BELOW else cls.REAL_DEFAULT_PRICE
            prices[building.id] = real
        for room in facility.rooms.values():
            room.price = prices[room.building.id]
        return [f"{b.name}: {prices[b.id]:,.0f}đ" for b in sorted(facility.buildings.values(), key=lambda b: b.name)]


class HistorySimulator:
    def __init__(self, facility: Facility, profile: ConsumptionProfile, mongo_state: MongoState,
                 seed: int = 20261128):
        self.profile = profile
        self.mongo_state = mongo_state
        self.repriced_rooms = HistoricalPricing.apply(facility)
        self.facility = facility
        self.rng = random.Random(seed)
        self.ids = IdFactory(self.rng)
        self.admin = facility.staff["admin"]
        employees = [s for name, s in facility.staff.items() if name != "admin"]
        self.employees = employees or [self.admin]
        usable = [b for b in facility.beds.values() if b.status != "MAINTENANCE" and b.room.status != "MAINTENANCE"]
        busy_rooms = {b.room.id for b in facility.beds.values() if b.status in ("OCCUPIED", "RESERVED") or b.student_id}
        busy_rooms |= facility.active_account_rooms | facility.rooms_with_bills
        self.current_pool = {b.id for b in usable if b.room.id not in busy_rooms
                             and b.id not in facility.pending_transfer_beds and b.status == "AVAILABLE"}
        self.usable_beds = usable
        self.catalog = CampaignCatalog(self.ids, self.current_pool)
        self.writer = MigrationWriter(self.catalog.c1.code)
        self.rows = RowFactory(self.writer)
        self.people = PeopleFactory(self.rng, self.ids, set(facility.student_codes), set(facility.usernames))
        self.ledger = BedLedger(usable, self.rng)
        self.sepay = SepayRecorder(self.rows, self.ids, self.rng)
        self.desk = RegistrationDesk(self.rows, self.ids, self.rng, self.sepay)
        self.office = ResidencyOffice(self.rows, self.ids, self.rng, self.ledger, ResidencyCodeSequence(),
                                      self.employees)
        self.students: dict[int, list[Student]] = {}
        self.stays: list[Stay] = []

    # ---------- thời điểm đăng ký ----------
    def _registration_time(self, campaign: Campaign, freshman: bool, latest: Optional[datetime] = None,
                           earliest: Optional[datetime] = None) -> datetime:
        start = max(campaign.registration_start, earliest or campaign.registration_start)
        end = min(campaign.registration_end, latest or campaign.registration_end, Clock.NOW - timedelta(days=2))
        if freshman:
            roll = self.rng.random()
            stay_start = Clock.vn(campaign.stay_start)
            if roll < 0.55:
                lo, hi = start, min(end, stay_start - timedelta(hours=1))
            elif roll < 0.85:
                lo, hi = stay_start, min(end, stay_start + timedelta(days=31))
            else:
                lo, hi = stay_start + timedelta(days=31), end
            if hi <= lo:
                lo, hi = start, end
        else:
            lo, hi = start, end
        fraction = self.rng.random() ** (1.0 if freshman else 1.8)
        moment = lo + (hi - lo) * fraction
        local = moment.replace(hour=self.rng.randint(7, 22), minute=self.rng.randint(0, 59),
                               second=self.rng.randint(0, 59), microsecond=self.rng.randint(0, 999999))
        return min(max(local, start), end)

    # ---------- một đợt đăng ký ----------
    def run_campaign(self, campaign: Campaign, applicants: list[tuple[Student, Optional[Bed], Optional[datetime]]],
                     target: int, freshman: bool, failures_from: list[Student]) -> list[Registration]:
        approved: list[Registration] = []
        chosen: set[str] = set()
        end_exclusive = campaign.stay_end + timedelta(days=1)
        for student, preferred, latest in applicants:
            if len(approved) >= target or student.id in chosen:
                continue
            created = self._registration_time(campaign, freshman, latest)
            stay_start = max(campaign.stay_start, Clock.vn_date(created))
            bed = (preferred if preferred is not None
                   and self.ledger.suitable(preferred, student, stay_start, end_exclusive) else None)
            if bed is None:
                bed = self.ledger.pick(student, stay_start, end_exclusive, campaign.bed_pool)
            if bed is None:
                continue
            roll = self.rng.random()
            if roll < 0.12 and created + timedelta(days=4) < min(campaign.registration_end, Clock.NOW):
                outcome = "EXPIRED" if roll < 0.08 else "CANCELLED"
                self.desk.submit(student, campaign, bed, self._cohort(student, campaign), created, outcome)
                created = created + timedelta(days=self.rng.uniform(1.1, 3.5))
                stay_start = max(campaign.stay_start, Clock.vn_date(created))
                if not self.ledger.suitable(bed, student, stay_start, end_exclusive):
                    continue
            registration = self.desk.submit(student, campaign, bed, self._cohort(student, campaign), created,
                                            "APPROVED")
            self.ledger.reserve(bed, stay_start, end_exclusive, student)
            approved.append(registration)
            chosen.add(student.id)
        failed = [s for s in failures_from if s.id not in chosen][:6]
        for student in failed:
            created = self._registration_time(campaign, freshman)
            stay_start = max(campaign.stay_start, Clock.vn_date(created))
            bed = self.ledger.pick(student, stay_start, end_exclusive, campaign.bed_pool)
            if bed is not None:
                self.desk.submit(student, campaign, bed, self._cohort(student, campaign), created,
                                 self.rng.choice(["EXPIRED", "EXPIRED", "CANCELLED"]))
        return approved

    @staticmethod
    def _cohort(student: Student, campaign: Campaign) -> str:
        return student.cohort if student.cohort in campaign.audiences else "ALL"

    # ---------- sự kiện giữa kỳ ----------
    def term_events(self, term_end: date, window: tuple[date, date], transfers: int, rejected: int, early: int,
                    pool: Optional[set[str]]) -> None:
        active = [s for s in self.stays if s.vacated_at is None and s.registration.campaign.stay_end == term_end]
        self.rng.shuffle(active)
        used: set[str] = set()

        def pick_day(stay: Stay) -> Optional[date]:
            lo = max(window[0], Clock.vn_date(stay.checkin_at) + timedelta(days=14))
            hi = min(window[1], term_end - timedelta(days=25), Clock.vn_date(Clock.NOW) - timedelta(days=16))
            if hi <= lo:
                return None
            return lo + timedelta(days=self.rng.randint(0, (hi - lo).days))

        for stay in active:
            if transfers + rejected <= 0:
                break
            day = pick_day(stay)
            if day is None or stay.student.id in used:
                continue
            target = self.ledger.pick(stay.student, day, term_end + timedelta(days=1), pool,
                                      same_price=stay.bed.room.price, exclude_room=stay.bed.room.id)
            if target is None:
                continue
            approve = transfers > 0
            new_stay = self.office.transfer(stay, day, target, approve)
            if new_stay:
                self.stays.append(new_stay)
                transfers -= 1
            else:
                rejected -= 1
            used.add(stay.student.id)
        for stay in active:
            if early <= 0:
                break
            if stay.student.id in used or stay.vacated_at is not None:
                continue
            day = pick_day(stay)
            if day is None:
                continue
            self.office.early_checkout(stay, day)
            used.add(stay.student.id)
            early -= 1

    def hand_over_all(self, handovers: list[tuple[Registration, Optional[Stay]]]) -> None:
        for registration, renewal_of in sorted(handovers, key=lambda item: item[0].processed_at):
            self.stays.append(self.office.hand_over(registration, renewal_of))

    def residents_at(self, moment: datetime, cohorts: set[str]) -> list[Stay]:
        return [s for s in self.stays if s.handover_at <= moment and (s.vacated_at is None or moment < s.vacated_at)
                and s.student.cohort in cohorts]

    # ---------- toàn bộ lịch sử ----------
    def run(self) -> None:
        c = self.catalog
        for year in (2024, 2025, 2026):
            self.students[year] = self.people.cohort(year, STUDENTS_PER_COHORT - 33)
        k24, k25, k26 = (list(self.students[y]) for y in (2024, 2025, 2026))
        for group in (k24, k25, k26):
            self.rng.shuffle(group)

        # Năm học 2025-2026
        r1 = self.run_campaign(c.c1, [(s, None, None) for s in k24], 40, False, k24[60:])
        r2 = self.run_campaign(c.c2, [(s, None, None) for s in k25], 62, True, k25[90:])
        self.hand_over_all([(r, None) for r in r1 + r2])
        self.term_events(date(2026, 5, 31), (date(2025, 9, 10), date(2026, 4, 20)), 5, 1, 7, None)

        # Hè 2026
        may_first = Clock.vn(date(2026, 5, 1))
        summer_applicants = []
        for stay in self.residents_at(may_first, {"2024-2025", "2025-2026"}):
            if self.rng.random() < 0.38:
                same_bed = self.rng.random() < 0.7
                summer_applicants.append((stay.student, stay.bed if same_bed else None,
                                          Clock.vn(date(2026, 5, 16), 23) if same_bed else None))
        outsiders = [s for s in k24[:80] + k25[:100] if not s.stays]
        summer_applicants += [(s, None, None) for s in outsiders[:6]]
        r3 = self.run_campaign(c.c3, summer_applicants, 36, False, outsiders[6:20])
        handovers = self.office.close_term(date(2026, 5, 31), [s for s in self.stays if s.vacated_at is None],
                                           {r.student.id: r for r in r3})
        self.hand_over_all(handovers)
        self.term_events(date(2026, 7, 31), (date(2026, 6, 10), date(2026, 7, 5)), 0, 0, 1, None)

        # Năm học 2026-2027: năm 2 đăng ký sớm
        july_first = Clock.vn(date(2026, 7, 1))
        summer_k25 = self.residents_at(july_first, {"2025-2026"})
        applicants = []
        for stay in summer_k25:
            if self.rng.random() < 0.8:
                same_bed = stay.bed.id in self.current_pool and self.rng.random() < 0.8
                applicants.append((stay.student, stay.bed if same_bed else None,
                                   Clock.vn(date(2026, 7, 16), 23) if same_bed else None))
        in_summer = {s.student.id for s in summer_k25}
        former = [s for s in k25 if s.stays and s.id not in in_summer]
        applicants += [(s, None, None) for s in former if self.rng.random() < 0.5]
        applicants += [(s, None, None) for s in k25 if not s.stays]
        r4 = self.run_campaign(c.c4, applicants, 36, False, [s for s in k25 if not s.stays][-20:])
        handovers = self.office.close_term(date(2026, 7, 31), [s for s in self.stays if s.vacated_at is None],
                                           {r.student.id: r for r in r4})
        self.hand_over_all(handovers)

        # Tân sinh viên K2026
        r5 = self.run_campaign(c.c5, [(s, None, None) for s in k26], 44, True, k26[100:])
        self.hand_over_all([(r, None) for r in r5])
        self.term_events(date(2027, 5, 31), (date(2026, 9, 15), date(2026, 11, 10)), 2, 1, 3, self.current_pool)

        MaintenanceDesk(self.rows, self.ids, self.rng, self.employees).generate(
            sorted({s.bed.room.id: s.bed.room for s in self.stays}.values(), key=lambda r: r.code), self.stays,
            date(2025, 8, 1), date(2026, 11, 24))
        self._utilities()
        self._emit()

    # ---------- điện nước ----------
    def _utilities(self) -> None:
        tariffs = TariffBook(self.rows, self.ids, self.admin)
        pool_rooms = {self.facility.beds[b].room.id for b in self.current_pool}
        self.telemetry = TelemetryBook(self.profile, self.mongo_state, pool_rooms, self.rng)
        desk = UtilityDesk(self.rows, self.ids, self.rng, self.sepay, tariffs, self.admin, self.telemetry)
        self.room_outcomes = {}
        rooms = {s.bed.room.id: s.bed.room for s in self.stays}
        for room_id, room in sorted(rooms.items(), key=lambda item: item[1].code):
            room_stays = [s for s in self.stays if s.bed.room.id == room_id]
            self.room_outcomes[room_id] = desk.run_room(room, room_stays)
        self.bill_transactions = desk.bill_transactions

    # ---------- ghi dòng ----------
    def _emit(self) -> None:
        c = self.catalog
        approved_by_campaign: dict[str, int] = {}
        for r in self.desk.all:
            if r.status in ("APPROVED", "COMPLETED"):
                approved_by_campaign[r.campaign.id] = approved_by_campaign.get(r.campaign.id, 0) + 1
        for campaign in c.all():
            created = campaign.created_at
            self.rows.campaigns.add(
                id=campaign.id, code=campaign.code, name=campaign.name, registration_start=campaign.registration_start,
                registration_end=campaign.registration_end, stay_start_date=campaign.stay_start,
                stay_end_date=campaign.stay_end, stay_months=campaign.stay_months,
                check_in_instructions=c.instructions,
                total_quota=max(campaign.total_quota, approved_by_campaign.get(campaign.id, 0)),
                scope_type="ALL_BUILDINGS", description=campaign.description, created_by=self.admin.username,
                version=0, created_at=created, updated_at=created)
            for code in campaign.audiences:
                self.rows.audiences.add(
                    id=self.ids.uuid("audience", campaign.key, code), campaign_id=campaign.id, audience_code=code,
                    registration_start=campaign.registration_start, registration_end=campaign.registration_end,
                    quota=campaign.audience_quota[code], created_at=created, updated_at=created)
        self.desk.emit()
        self._emit_students()
        self._emit_current_state()

    def _emit_students(self) -> None:
        for year in (2024, 2025, 2026):
            for student in self.students[year]:
                self.rows.users.add(
                    id=student.id, username=student.username, password_hash=RawSql("seed_password_hash"),
                    full_name=student.full_name, email=student.email, phone=student.phone, role="STUDENT",
                    gender=student.gender, birth_date=student.birth_date, address=student.address, is_active=True,
                    created_at=student.created_at)
                state = self.office.states.get(student.id)
                current = self.office.current_stay(student)
                location = dict(building=None, floor=None, room_number=None, bed_number=None)
                status = "ACTIVE"
                start = end = None
                if state is not None:
                    start, end = state.start_date, state.end_date
                    if current is not None:
                        room = current.bed.room
                        location = dict(building=room.building.name, floor=room.floor.number,
                                        room_number=room.code, bed_number=current.bed.code)
                        end = None
                    else:
                        status = "INACTIVE"
                updated = (state.updated_at if state and state.updated_at else student.created_at)
                self.rows.students.add(user_id=student.id, student_code=student.code, status=status,
                                       dorm_financial_status="CLEARED", **self.people.profile(student), **location,
                                       start_date=start, end_date=end, updated_at=updated)
                for contact in self.people.contacts(student):
                    self.rows.contacts.add(**contact)

    def _emit_current_state(self) -> None:
        w = self.writer
        w.header_lines = [
            "Dữ liệu lịch sử 5 đợt đăng ký KTX (06/2025 → 11/2026), sinh bởi scripts/historical_data/main.py.",
            "Chỉ chèn thêm: không xóa/sửa dữ liệu đang có, ngoại trừ giường trống mà sinh viên của đợt đang diễn ra",
            "đang ở (AVAILABLE → OCCUPIED) và tài khoản điện nước của các phòng đó (chỉ khi còn trống thông tin).",
            "Chạy lại không có tác dụng (đã có mã đợt đánh dấu thì bỏ qua). Mọi lỗi đều được hoàn tác.",
            "Giá lịch sử theo tòa (mọi phòng trong tòa chung giá tòa); tòa đang để giá test dùng 1.600.000đ; giá trong DB giữ nguyên.",
        ]
        current = [s for s in self.stays if s.vacated_at is None]
        bed_ids = sorted({b.id for b in self.usable_beds})
        w.guard(f"(SELECT count(*) FROM beds WHERE id IN ({self._list(bed_ids)})) <> {len(bed_ids)}",
                "cơ sở vật chất (giường) khác với lúc sinh dữ liệu")
        current_beds = sorted(s.bed.id for s in current)
        w.guard(f"EXISTS (SELECT 1 FROM beds WHERE id IN ({self._list(current_beds)}) "
                "AND (status <> 'AVAILABLE' OR student_id IS NOT NULL))",
                "giường của sinh viên đang ở đã có người hoặc không còn trống")
        codes = sorted(s.code for year in self.students.values() for s in year)
        w.guard(f"EXISTS (SELECT 1 FROM users WHERE username IN ({self._list(codes)}))", "trùng tài khoản sinh viên")
        w.guard(f"EXISTS (SELECT 1 FROM students WHERE student_code IN ({self._list(codes)}))", "trùng mã sinh viên")
        w.guard(f"EXISTS (SELECT 1 FROM registration_campaigns WHERE code IN ({self._list([x.code for x in self.catalog.all()])}))",
                "trùng mã đợt đăng ký")
        staff_ids = sorted({self.admin.id} | {e.id for e in self.employees})
        w.guard(f"(SELECT count(*) FROM users WHERE id IN ({self._list(staff_ids)})) <> {len(staff_ids)}",
                "thiếu tài khoản nhân viên")
        w.guard(f"(SELECT count(*) FROM room_utility_schedule WHERE id IN ('DEFAULT', {SqlLiteral.of(NOVEMBER_SCHEDULE[0])})) <> 2",
                "thiếu lịch chốt điện nước")
        billed_rooms = sorted(self.room_outcomes)
        w.guard(f"EXISTS (SELECT 1 FROM room_utility_bill WHERE room_id IN ({self._list(billed_rooms)}) "
                "AND period_from < '2026-11-05T00:00:00+07:00'::timestamptz)", "đã có hóa đơn điện nước cũ trùng kỳ")
        residency_codes = [row["code"] for row in self.rows.residency.rows]
        w.guard(f"EXISTS (SELECT 1 FROM residency_records WHERE code IN ({self._list(residency_codes)}))",
                "trùng mã hồ sơ lưu trú")
        sepay_ids = [row["id"] for row in self.rows.sepay.rows]
        w.guard(f"EXISTS (SELECT 1 FROM sepay_transactions WHERE id BETWEEN {min(sepay_ids)} AND {max(sepay_ids)})",
                "trùng mã giao dịch SePay")
        payment_codes = ([row["payment_code"] for row in self.rows.registration_attempts.rows]
                         + [row["payment_code"] for row in self.rows.utility_attempts.rows])
        w.guard(f"EXISTS (SELECT 1 FROM registration_payment_attempts WHERE payment_code IN ({self._list(payment_codes)}))"
                f" OR EXISTS (SELECT 1 FROM room_utility_payment_attempt WHERE payment_code IN ({self._list(payment_codes)}))",
                "trùng mã thanh toán")

        values = ",\n    ".join(f"({SqlLiteral.of(bill)}, {tx})" for bill, tx in self.bill_transactions)
        w.update(f"UPDATE room_utility_bill b SET sepay_transaction_id = v.tx FROM (VALUES\n    {values}) "
                 "AS v(id, tx) WHERE b.id = v.id")
        for stay in sorted(current, key=lambda s: s.bed.id):
            w.update(f"UPDATE beds SET status = 'OCCUPIED', student_id = {SqlLiteral.of(stay.student.id)}, "
                     f"updated_at = {SqlLiteral.of(stay.handover_at)} WHERE id = {SqlLiteral.of(stay.bed.id)} "
                     "AND status = 'AVAILABLE' AND student_id IS NULL")
        pool_rooms = {self.facility.beds[b].room.id for b in self.current_pool}
        for room_id, outcome in sorted(self.room_outcomes.items()):
            if room_id not in pool_rooms or outcome.last_closed_at is None:
                continue
            w.update(f"UPDATE room_utility_account SET representative_id = {SqlLiteral.of(outcome.representative)}, "
                     f"last_closed_at = {SqlLiteral.of(outcome.last_closed_at)} WHERE room_id = {SqlLiteral.of(room_id)} "
                     "AND representative_id IS NULL AND last_closed_at IS NULL")

    @staticmethod
    def _list(values) -> str:
        return ", ".join(SqlLiteral.of(v) for v in values)

    def summary(self) -> dict:
        regs = self.desk.all
        by_campaign = {}
        for campaign in self.catalog.all():
            mine = [r for r in regs if r.campaign is campaign]
            by_campaign[campaign.name] = {s: sum(1 for r in mine if r.status == s)
                                          for s in ("APPROVED", "COMPLETED", "EXPIRED", "CANCELLED")}
        return {"campaigns": by_campaign, "building_prices": self.repriced_rooms, "current_residents": sum(1 for s in self.stays if s.vacated_at is None),
                "pool_beds": len(self.current_pool), "rows": self.writer.counts()}
