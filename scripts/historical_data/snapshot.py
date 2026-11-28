"""Đọc (chỉ đọc) cơ sở vật chất và dữ liệu đang có trong DB để bộ sinh bám theo đúng id thật."""
from __future__ import annotations

import json
import os
import shutil
import subprocess
from dataclasses import dataclass
from decimal import Decimal
from pathlib import Path
from urllib.parse import urlparse

from domain import Asset, Bed, Building, Floor, Room, Staff

SNAPSHOT_SQL = """
SELECT json_build_object(
  'buildings', (SELECT json_agg(json_build_object('id', id, 'name', name, 'base_price', base_room_price))
            FROM buildings),
  'floors', (SELECT json_agg(json_build_object('id', id, 'building_id', building_id, 'name', name)) FROM floors),
  'rooms', (SELECT json_agg(json_build_object('id', id, 'code', code, 'floor_id', floor_id, 'capacity', capacity,
            'price', price, 'status', status)) FROM rooms),
  'beds', (SELECT json_agg(json_build_object('id', id, 'code', code, 'room_id', room_id, 'status', status,
            'student_id', student_id)) FROM beds),
  'assets', (SELECT json_agg(json_build_object('id', id, 'room_id', room_id, 'name', name, 'type', type,
            'status', status)) FROM assets WHERE room_id IS NOT NULL),
  'staff', (SELECT json_agg(json_build_object('id', id, 'username', username, 'role', role)) FROM users
            WHERE role IN ('ADMIN', 'EMPLOYEE') AND deleted_at IS NULL),
  'student_codes', (SELECT json_agg(student_code) FROM students),
  'usernames', (SELECT json_agg(username) FROM users),
  'campaign_codes', (SELECT json_agg(code) FROM registration_campaigns),
  'pending_transfer_beds', (SELECT json_agg(desired_bed_id) FROM room_transfer_requests
            WHERE status NOT IN ('APPROVED', 'REJECTED', 'EXPIRED')),
  'active_accounts', (SELECT json_agg(room_id) FROM room_utility_account
            WHERE representative_id IS NOT NULL OR last_closed_at IS NOT NULL),
  'rooms_with_bills', (SELECT json_agg(DISTINCT room_id) FROM room_utility_bill),
  'schedules', (SELECT json_agg(id) FROM room_utility_schedule)
)
"""


@dataclass
class Facility:
    buildings: dict[str, Building]
    rooms: dict[str, Room]
    beds: dict[str, Bed]
    staff: dict[str, Staff]
    student_codes: set[str]
    usernames: set[str]
    campaign_codes: set[str]
    pending_transfer_beds: set[str]
    active_account_rooms: set[str]
    rooms_with_bills: set[str]
    schedules: set[str]


class SnapshotReader:
    """Chạy một truy vấn JSON qua psql bằng thông tin kết nối trong .env (không in mật khẩu)."""

    def __init__(self, project_root: Path):
        self.project_root = project_root

    def read(self) -> Facility:
        raw = self._query(SNAPSHOT_SQL)
        return self._parse(json.loads(raw))

    def load_cached(self, path: Path) -> Facility:
        return self._parse(json.loads(path.read_text(encoding="utf-8")))

    def save_cache(self, path: Path) -> Facility:
        raw = self._query(SNAPSHOT_SQL)
        path.write_text(raw, encoding="utf-8")
        return self._parse(json.loads(raw))

    def _env(self) -> dict[str, str]:
        values: dict[str, str] = {}
        for line in (self.project_root / ".env").read_text(encoding="utf-8").splitlines():
            line = line.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            key, value = line.split("=", 1)
            values[key.strip()] = value.strip().strip('"').strip("'")
        return values

    def _psql(self) -> str:
        found = shutil.which("psql")
        if found:
            return found
        fallback = Path(r"C:\Program Files\PostgreSQL\18\bin\psql.exe")
        if fallback.exists():
            return str(fallback)
        raise SystemExit("Không tìm thấy psql")

    def _query(self, sql: str) -> str:
        env = self._env()
        url = urlparse(env["DB_URL"].removeprefix("jdbc:"))
        process_env = dict(os.environ, PGPASSWORD=env.get("DB_PASSWORD", ""), PGSSLMODE="require")
        command = [self._psql(), "-h", url.hostname, "-p", str(url.port or 5432), "-U", env.get("DB_USERNAME", "postgres"),
                   "-d", url.path.lstrip("/"), "-At", "-v", "ON_ERROR_STOP=1",
                   "-c", "SET default_transaction_read_only = on", "-c", sql]
        result = subprocess.run(command, env=process_env, capture_output=True, text=True, encoding="utf-8")
        if result.returncode != 0:
            raise SystemExit("Đọc DB thất bại: " + result.stderr.strip())
        return result.stdout.strip().splitlines()[-1]

    @staticmethod
    def _parse(data: dict) -> Facility:
        buildings = {b["id"]: Building(b["id"], b["name"], Decimal(str(b.get("base_price") or 0)).quantize(Decimal("1")))
                     for b in data["buildings"]}
        floors = {f["id"]: Floor(f["id"], f["building_id"], f["name"]) for f in data["floors"]}
        rooms: dict[str, Room] = {}
        for r in data["rooms"]:
            floor = floors[r["floor_id"]]
            rooms[r["id"]] = Room(r["id"], r["code"], floor, buildings[floor.building_id], int(r["capacity"]),
                                  Decimal(str(r["price"] or 0)).quantize(Decimal("1")), r["status"])
        for a in data.get("assets") or []:
            if a["room_id"] in rooms:
                rooms[a["room_id"]].assets.append(Asset(a["id"], a["room_id"], a["name"], a["type"], a["status"]))
        beds = {b["id"]: Bed(b["id"], b["code"], rooms[b["room_id"]], b["status"], b["student_id"])
                for b in data["beds"]}
        staff = {s["username"]: Staff(s["id"], s["username"]) for s in data["staff"]}
        return Facility(
            buildings=buildings,
            rooms=rooms,
            beds=beds,
            staff=staff,
            student_codes=set(data.get("student_codes") or []),
            usernames=set(data.get("usernames") or []),
            campaign_codes=set(data.get("campaign_codes") or []),
            pending_transfer_beds=set(data.get("pending_transfer_beds") or []),
            active_account_rooms=set(data.get("active_accounts") or []),
            rooms_with_bills=set(data.get("rooms_with_bills") or []),
            schedules=set(data.get("schedules") or []),
        )
