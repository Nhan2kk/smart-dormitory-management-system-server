"""Kiểu dữ liệu, quy tắc tính tháng và tiện ích thời gian dùng chung cho bộ sinh dữ liệu lịch sử."""
from __future__ import annotations

import random
import uuid
from dataclasses import dataclass, field
from datetime import date, datetime, time, timedelta, timezone
from decimal import ROUND_HALF_UP, Decimal
from typing import Optional

VN = timezone(timedelta(hours=7))
UTC = timezone.utc


class Clock:
    """Mốc "hiện tại" cố định của dữ liệu sinh ra và các hàm đổi giờ Việt Nam."""

    NOW = datetime(2026, 11, 27, 22, 0, tzinfo=VN)

    @staticmethod
    def vn(day: date, hour: int = 0, minute: int = 0, second: int = 0) -> datetime:
        return datetime.combine(day, time(hour, minute, second), tzinfo=VN)

    @staticmethod
    def start_of_day(day: date) -> datetime:
        return Clock.vn(day)

    @staticmethod
    def truncate_hour(moment: datetime) -> datetime:
        local = moment.astimezone(VN)
        return local.replace(minute=0, second=0, microsecond=0)

    @staticmethod
    def vn_date(moment: datetime) -> date:
        return moment.astimezone(VN).date()

    @staticmethod
    def utc_date(moment: datetime) -> date:
        return moment.astimezone(UTC).date()

    @staticmethod
    def first_of_next_month(day: date) -> date:
        return date(day.year + (day.month == 12), day.month % 12 + 1, 1)


class StayMath:
    """Quy tắc 15 ngày, chép đúng StayPeriodCalculator phía server."""

    HALF = Decimal("0.5")

    @staticmethod
    def plus_months(day: date, months: int) -> date:
        month_index = day.year * 12 + (day.month - 1) + months
        year, month = divmod(month_index, 12)
        month += 1
        last = (date(year + (month == 12), month % 12 + 1, 1) - timedelta(days=1)).day
        return date(year, month, min(day.day, last))

    @staticmethod
    def months_between(start: date, end: date) -> int:
        total = (end.year * 12 + end.month) - (start.year * 12 + start.month)
        days = end.day - start.day
        if total > 0 and days < 0:
            total -= 1
        elif total < 0 and days > 0:
            total += 1
        return total

    @classmethod
    def months(cls, start: date, end_exclusive: date) -> Decimal:
        if end_exclusive <= start:
            return Decimal("0.0")
        full = cls.months_between(start, end_exclusive)
        leftover = (end_exclusive - cls.plus_months(start, full)).days
        result = Decimal(full)
        if leftover > 0:
            result += cls.HALF if leftover <= 15 else Decimal(1)
        return result.quantize(Decimal("0.1"))

    @classmethod
    def months_inclusive(cls, start: date, end_inclusive: date) -> Decimal:
        return cls.months(start, end_inclusive + timedelta(days=1))

    @classmethod
    def months_to_charge(cls, term_start: date, term_end: date, registered_on: date) -> Decimal:
        if registered_on <= term_start:
            return cls.months_inclusive(term_start, term_end)
        return cls.months_inclusive(registered_on, term_end)

    @classmethod
    def used_months(cls, start: date, end_exclusive: date, total: Decimal) -> Decimal:
        return min(cls.months(start, end_exclusive), total).quantize(Decimal("0.1"))

    @staticmethod
    def money(value: Decimal) -> Decimal:
        return value.quantize(Decimal("1"), rounding=ROUND_HALF_UP)


class IdFactory:
    """Sinh id tất định (chạy lại bộ sinh ra cùng kết quả) theo đúng khuôn id của server."""

    NAMESPACE = uuid.UUID("6f1c2b0e-8d1a-4c55-9a1e-2f2c0d4b7a11")
    ALNUM = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    def __init__(self, rng: random.Random):
        self.rng = rng
        self.used: set[str] = set()
        self.sepay_seq = 61_000_000

    def uuid(self, *parts: object) -> str:
        return str(uuid.uuid5(self.NAMESPACE, "|".join(str(p) for p in parts)))

    def hex_code(self, prefix: str, length: int, *parts: object) -> str:
        base = uuid.uuid5(self.NAMESPACE, "|".join(str(p) for p in parts)).hex.upper()
        candidate = prefix + base[:length]
        salt = 0
        while candidate in self.used:
            salt += 1
            base = uuid.uuid5(self.NAMESPACE, "|".join(str(p) for p in parts) + f"#{salt}").hex.upper()
            candidate = prefix + base[:length]
        self.used.add(candidate)
        return candidate

    def payment_code(self) -> str:
        while True:
            candidate = "KTX" + "".join(self.rng.choice(self.ALNUM) for _ in range(8))
            if candidate not in self.used:
                self.used.add(candidate)
                return candidate

    def sepay_id(self) -> int:
        self.sepay_seq += self.rng.randint(1, 37)
        return self.sepay_seq


class ResidencyCodeSequence:
    """Mã hồ sơ lưu trú RSDyyyyMMddNNN theo ngày UTC; bắt đầu từ 201 để không trùng mã đang có."""

    def __init__(self, start: int = 201):
        self.start = start
        self.counters: dict[date, int] = {}

    def next(self, moment: datetime) -> str:
        day = Clock.utc_date(moment)
        value = self.counters.get(day, self.start)
        self.counters[day] = value + 1
        return f"RSD{day:%Y%m%d}{value:03d}"


@dataclass
class Building:
    id: str
    name: str
    base_price: Decimal = Decimal(0)


@dataclass
class Floor:
    id: str
    building_id: str
    name: str

    @property
    def number(self) -> Optional[int]:
        digits = "".join(ch for ch in self.name if ch.isdigit())
        return int(digits) if digits else None


@dataclass
class Asset:
    id: str
    room_id: str
    name: str
    type: str
    status: str


@dataclass
class Room:
    id: str
    code: str
    floor: Floor
    building: Building
    capacity: int
    price: Decimal
    status: str
    assets: list[Asset] = field(default_factory=list)

    @property
    def has_ac(self) -> bool:
        return any(a.type == "AC" and a.status == "ACTIVE" for a in self.assets)


@dataclass
class Bed:
    id: str
    code: str
    room: Room
    status: str
    student_id: Optional[str]


@dataclass
class Staff:
    id: str
    username: str


@dataclass
class Student:
    id: str
    code: str
    username: str
    full_name: str
    gender: str
    cohort: str
    entry_year: int
    email: str
    phone: str
    birth_date: date
    address: str
    hometown: str
    faculty: str
    major: str
    specialization: str
    class_name: str
    created_at: datetime
    enrollment_date: date
    stays: list["Stay"] = field(default_factory=list)
    registrations: list["Registration"] = field(default_factory=list)

    def stay_at(self, moment: datetime) -> Optional["Stay"]:
        for stay in self.stays:
            if stay.handover_at <= moment and (stay.vacated_at is None or moment < stay.vacated_at):
                return stay
        return None


@dataclass
class Campaign:
    key: str
    id: str
    code: str
    name: str
    description: str
    audiences: list[str]
    registration_start: datetime
    registration_end: datetime
    stay_start: date
    stay_end: date
    total_quota: int
    audience_quota: dict[str, int]
    created_at: datetime
    bed_pool: Optional[set[str]] = None

    @property
    def stay_months(self) -> Decimal:
        return StayMath.months_inclusive(self.stay_start, self.stay_end)


@dataclass
class Registration:
    id: str
    student: Student
    campaign: Campaign
    bed: Bed
    cohort: str
    created_at: datetime
    status: str
    stay_start: date
    billed_months: Decimal
    monthly_price: Decimal
    total_amount: Decimal
    payment_deadline: datetime
    paid_at: Optional[datetime] = None
    processed_at: Optional[datetime] = None
    processed_note: Optional[str] = None
    handed_over_at: Optional[datetime] = None
    updated_at: Optional[datetime] = None
    payment_code: Optional[str] = None


@dataclass
class Stay:
    """Một lần sinh viên chiếm một giường: từ lúc bàn giao giường tới lúc trả giường."""

    student: Student
    bed: Bed
    registration: Registration
    handover_at: datetime
    checkin_at: datetime
    vacated_at: Optional[datetime] = None
    check_in_record_id: Optional[str] = None
