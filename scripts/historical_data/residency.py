"""Giường, đăng ký, bàn giao, nhận phòng, hết kỳ, chuyển phòng và trả phòng — theo đúng luồng của server."""
from __future__ import annotations

import json
import random
from dataclasses import dataclass, field
from datetime import date, datetime, timedelta
from decimal import Decimal
from typing import Iterable, Optional

from domain import (VN, Bed, Campaign, Clock, IdFactory, Registration, ResidencyCodeSequence, Room, Staff, Stay,
                    StayMath, Student)
from sql_writer import MigrationWriter

SEPAY_ACCOUNT = "19072004666888"
SEPAY_GATEWAY = "MBBank"


@dataclass
class Reservation:
    start: date
    end: date
    student: Student


class BedLedger:
    """Lịch giữ giường theo ngày [start, end) để không xếp hai người vào một giường cùng lúc."""

    def __init__(self, beds: Iterable[Bed], rng: random.Random):
        self.beds = {bed.id: bed for bed in beds}
        self.by_bed: dict[str, list[Reservation]] = {bed_id: [] for bed_id in self.beds}
        self.rng = rng

    def free(self, bed: Bed, start: date, end: date) -> bool:
        return all(r.end <= start or r.start >= end for r in self.by_bed[bed.id])

    def occupants(self, room: Room, start: date, end: date) -> list[Student]:
        result = []
        for bed in self.beds.values():
            if bed.room.id != room.id:
                continue
            result.extend(r.student for r in self.by_bed[bed.id] if not (r.end <= start or r.start >= end))
        return result

    def suitable(self, bed: Bed, student: Student, start: date, end: date) -> bool:
        """Giường trống cả khoảng và phòng chỉ có người cùng giới tính trong khoảng đó."""
        return self.free(bed, start, end) and all(o.gender == student.gender
                                                  for o in self.occupants(bed.room, start, end))

    def reserve(self, bed: Bed, start: date, end: date, student: Student) -> None:
        if not self.free(bed, start, end):
            raise ValueError(f"Giường {bed.room.code}-{bed.code} đã có người trong {start}..{end}")
        if any(o.gender != student.gender for o in self.occupants(bed.room, start, end)):
            raise ValueError(f"Phòng {bed.room.code} có người khác giới trong {start}..{end}")
        self.by_bed[bed.id].append(Reservation(start, end, student))

    def end_early(self, bed: Bed, student: Student, covering: date, new_end: date) -> None:
        for r in self.by_bed[bed.id]:
            if r.student is student and r.start <= covering < r.end:
                r.end = max(new_end, r.start + timedelta(days=1))
                return
        raise ValueError("Không tìm thấy lịch giữ giường để rút ngắn")

    def pick(self, student: Student, start: date, end: date, pool: Optional[set[str]] = None,
             same_price: Optional[Decimal] = None, exclude_room: Optional[str] = None) -> Optional[Bed]:
        """Giường trống cả khoảng, phòng chỉ có người cùng giới tính; ưu tiên phòng đã có người để xếp kín phòng."""
        candidates: list[tuple[float, Bed]] = []
        for bed in self.beds.values():
            if pool is not None and bed.id not in pool:
                continue
            if exclude_room and bed.room.id == exclude_room:
                continue
            if same_price is not None and bed.room.price != same_price:
                continue
            if not self.free(bed, start, end):
                continue
            others = self.occupants(bed.room, start, end)
            if any(o.gender != student.gender for o in others):
                continue
            weight = 1.0 + 2.5 * len(others) + self.rng.random()
            candidates.append((weight, bed))
        if not candidates:
            return None
        candidates.sort(key=lambda item: -item[0])
        top = candidates[: max(3, len(candidates) // 4)]
        return self.rng.choice(top)[1]


@dataclass
class RowFactory:
    """Bảng và cột của migration; mọi lớp sinh dữ liệu ghi dòng qua đây."""

    writer: MigrationWriter

    def __post_init__(self):
        w = self.writer
        self.users = w.table("users", ["id", "username", "password_hash", "full_name", "email", "phone", "role", "gender",
                                       "birth_date", "address", "is_active", "created_at"])
        self.students = w.table("students", [
            "user_id", "student_code", "status", "dorm_financial_status", "course", "course_period",
            "current_academic_year", "enrollment_date", "class_name", "faculty", "major", "specialization",
            "education_level", "education_system", "ethnicity", "nationality", "region", "religion",
            "policy_category", "place_of_birth", "cccd", "document_type", "document_issue_date",
            "document_expiry_date", "document_issued_by", "account_number", "account_holder", "bank_name",
            "bank_branch", "campus", "university", "contact_address", "building", "floor", "room_number",
            "bed_number", "start_date", "end_date", "updated_at"])
        self.contacts = w.table("student_emergency_contacts", ["id", "student_id", "full_name", "relationship", "phone",
                                                                "address", "created_at", "updated_at"])
        self.tariffs = w.table("utility_tariff_version", [
            "id", "commodity", "pricing_mode", "effective_from", "effective_to", "status", "activated_at",
            "activated_by", "activated_by_user_id", "created_by", "created_by_user_id", "version", "created_at",
            "updated_at"])
        self.tiers = w.table("utility_tariff_tier", ["id", "tariff_id", "ordinal", "lower_inclusive",
                                                     "upper_exclusive", "unit_price"])
        self.campaigns = w.table("registration_campaigns", [
            "id", "code", "name", "registration_start", "registration_end", "stay_start_date", "stay_end_date",
            "stay_months", "check_in_instructions", "total_quota", "scope_type", "description", "created_by",
            "version", "created_at", "updated_at"])
        self.audiences = w.table("registration_campaign_audiences", [
            "id", "campaign_id", "audience_code", "registration_start", "registration_end", "quota", "created_at",
            "updated_at"])
        self.registrations = w.table("registrations", [
            "id", "student_id", "campaign_id", "cohort", "building_id", "floor_id", "bed_id", "total_amount",
            "stay_start_date", "stay_end_date", "total_months", "billed_months", "monthly_price",
            "bed_handover_pending", "bed_handed_over_at", "status", "payment_deadline", "paid_at",
            "processed_note", "processed_by", "processed_at", "created_at", "updated_at"])
        self.transfers = w.table("room_transfer_requests", [
            "id", "student_id", "student_code", "student_name", "email", "phone", "class_name", "faculty",
            "current_building_id", "current_floor_id", "current_bed_id", "desired_building_id", "desired_floor_id",
            "desired_bed_id", "reason", "preferred_inspection_date", "status", "inspection_scheduled_at",
            "inspection_scheduled_by", "inspection_date", "asset_inspection_completed_at", "inspection_completed_by",
            "price_difference_acknowledged", "refund_confirmed", "settlement_required", "settled_at",
            "processed_by", "processed_by_user_id", "processed_note", "processed_at", "submitted_at", "created_at",
            "updated_at"])
        self.transfer_evaluations = w.table("room_transfer_asset_evaluations", [
            "id", "room_transfer_request_id", "asset_id", "status", "issue_type", "note", "cost_amount",
            "cost_responsibility", "created_at", "updated_at"])
        self.checkouts = w.table("room_checkout_requests", [
            "id", "student_id", "student_code", "student_name", "email", "phone", "class_name", "faculty",
            "request_type", "building_id", "floor_id", "bed_id", "expected_checkout_date",
            "preferred_inspection_date", "reason", "student_note", "status", "inspection_scheduled_at",
            "inspection_scheduled_by", "inspection_date", "asset_inspection_completed_at", "inspection_completed_by",
            "rent_refund_amount", "monthly_rent_price", "used_months", "remaining_months", "total_months",
            "refund_payout_amount", "refund_confirmed", "refund_confirmed_by", "refund_confirmed_at",
            "deposit_amount", "deposit_refund_amount", "total_incurred_cost", "total_paid_cost", "outstanding_debt",
            "remaining_debt_after_deposit", "settlement_required", "settled_at", "vacated_at", "processed_by",
            "processed_by_user_id", "processed_note", "processed_at", "submitted_at", "created_at", "updated_at"])
        self.checkout_evaluations = w.table("room_checkout_asset_evaluations", [
            "id", "room_checkout_request_id", "asset_id", "status", "issue_type", "note", "cost_amount",
            "cost_responsibility", "created_at", "updated_at"])
        self.check_ins = w.table("check_in_records", [
            "id", "registration_id", "bed_id", "expected_check_in_date", "actual_check_in_date", "stay_start_date",
            "check_in_type", "room_transfer_request_id", "has_signature", "status", "locked_at", "created_at",
            "updated_at"])
        self.check_in_evaluations = w.table("check_in_asset_evaluations", [
            "id", "check_in_record_id", "asset_id", "status", "issue_type", "note", "created_at", "updated_at"])
        self.residency = w.table("residency_records", [
            "id", "code", "student_id", "student_code", "record_type", "building_id", "floor_id", "bed_id",
            "old_building_id", "old_floor_id", "old_bed_id", "registration_id", "room_transfer_request_id",
            "room_checkout_request_id", "effective_date", "ended_reason", "expected_end_date", "stay_start_date",
            "monthly_price", "created_at"])
        self.maintenance = w.table("support_maintenance_requests", [
            "id", "student_id", "student_code", "student_name", "email", "phone", "class_name", "faculty",
            "building_id", "room_id", "issue_location", "issue_type", "priority", "source", "title", "description",
            "status", "received_at", "repaired_at", "completed_at", "completed_by", "cost_amount",
            "cost_responsibility", "processed_by", "processed_by_user_id", "processed_note", "processed_at",
            "student_feedback_at", "student_feedback_note", "reopen_count", "submitted_at", "created_at",
            "updated_at"])
        self.maintenance_feedback = w.table("support_maintenance_feedback_history", [
            "id", "request_id", "result", "note", "occurred_at"])
        self.utility_bills = w.table("room_utility_bill", [
            "id", "room_id", "room_code", "period_from", "period_to", "issued_at", "due_at", "due_soon_at",
            "grace_ends_at", "due_soon_notified_at", "overdue_notified_at", "representative_id", "member_ids",
            "electricity_kwh", "water_m3", "amount", "pricing_snapshot", "status", "stage", "paid_at", "paid_by",
            "payment_method", "final_settlement", "schedule_id", "version"])
        self.sepay = w.table("sepay_transactions", [
            "id", "gateway", "transaction_date", "account_number", "code", "content", "transfer_type",
            "description", "transfer_amount", "reference_code", "raw_payload", "processing_status", "attempt_id",
            "registration_id", "room_utility_bill_id", "received_at"])
        self.registration_attempts = w.table("registration_payment_attempts", [
            "id", "registration_id", "payment_code", "amount_vnd", "status", "qr_expires_at", "paid_at",
            "sepay_transaction_id", "created_at", "updated_at"])
        self.utility_attempts = w.table("room_utility_payment_attempt", [
            "id", "bill_id", "student_id", "payment_code", "amount_vnd", "status", "expires_at", "paid_at",
            "transaction_id", "created_at"])
        self.handovers = w.table("room_utility_handover", [
            "id", "room_id", "actor_id", "previous_representative_id", "representative_id", "action", "created_at"])

    INSERT_ORDER = [
        "users", "students", "student_emergency_contacts", "utility_tariff_version", "utility_tariff_tier",
        "registration_campaigns", "registration_campaign_audiences", "registrations", "room_transfer_requests",
        "room_transfer_asset_evaluations", "room_checkout_requests", "room_checkout_asset_evaluations",
        "check_in_records", "check_in_asset_evaluations", "residency_records", "support_maintenance_requests",
        "support_maintenance_feedback_history", "room_utility_bill", "sepay_transactions",
        "registration_payment_attempts", "room_utility_payment_attempt", "room_utility_handover",
    ]


class SepayRecorder:
    """Ghi giao dịch chuyển khoản SePay đã khớp (tiền vào) cho đăng ký hoặc hóa đơn điện nước."""

    def __init__(self, rows: RowFactory, ids: IdFactory, rng: random.Random):
        self.rows = rows
        self.ids = ids
        self.rng = rng

    def record(self, amount: int, code: str, moment: datetime, attempt_id: str, registration_id: Optional[str] = None,
               utility_bill_id: Optional[str] = None) -> int:
        tx_id = self.ids.sepay_id()
        prefix = f"{self.rng.randint(10**11, 10**12 - 1)}"
        content = f"{prefix}-{code}-CHUYEN TIEN-{self._token()}"
        when = moment.astimezone(VN).replace(second=0, microsecond=0)
        reference = f"FT{when:%y}{self.rng.randint(10**11, 10**12 - 1)}"
        payload = {
            "gateway": SEPAY_GATEWAY, "transactionDate": when.strftime("%Y-%m-%d %H:%M:%S"),
            "accountNumber": SEPAY_ACCOUNT, "subAccount": None, "code": None, "content": content,
            "transferType": "in", "description": f"BankAPINotify {content}", "transferAmount": amount,
            "referenceCode": reference, "accumulated": self.rng.randint(50_000_000, 400_000_000), "id": tx_id,
        }
        self.rows.sepay.add(
            id=tx_id, gateway=SEPAY_GATEWAY, transaction_date=when, account_number=SEPAY_ACCOUNT, code=code,
            content=content, transfer_type="in", description=f"BankAPINotify {content}", transfer_amount=amount,
            reference_code=reference, raw_payload=json.dumps(payload, ensure_ascii=False),
            processing_status="MATCHED", attempt_id=attempt_id, registration_id=registration_id,
            room_utility_bill_id=utility_bill_id, received_at=moment - timedelta(milliseconds=300))
        return tx_id

    def _token(self) -> str:
        return "".join(self.rng.choice("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789")
                       for _ in range(12))


class RegistrationDesk:
    """Tạo đơn đăng ký + lượt QR + giao dịch SePay theo đúng RegistrationService (giá chốt lúc gửi đơn)."""

    def __init__(self, rows: RowFactory, ids: IdFactory, rng: random.Random, sepay: SepayRecorder):
        self.rows = rows
        self.ids = ids
        self.rng = rng
        self.sepay = sepay
        self.all: list[Registration] = []

    def submit(self, student: Student, campaign: Campaign, bed: Bed, cohort: str, created: datetime,
               outcome: str) -> Registration:
        registered_on = Clock.vn_date(created)
        stay_start = max(campaign.stay_start, registered_on)
        billed = StayMath.months_to_charge(campaign.stay_start, campaign.stay_end, registered_on)
        price = bed.room.price
        registration = Registration(
            id=self.ids.hex_code("REG-", 10, "registration", student.code, campaign.key, created.isoformat()),
            student=student, campaign=campaign, bed=bed, cohort=cohort, created_at=created,
            status="PENDING_PAYMENT", stay_start=stay_start, billed_months=billed, monthly_price=price,
            total_amount=(billed * price).quantize(Decimal("0.01")), payment_deadline=created + timedelta(hours=24))
        amount = int(registration.total_amount)
        attempt_created = created + timedelta(milliseconds=self.rng.randint(400, 2500))
        code = self.ids.payment_code()
        attempt_id = self.ids.uuid("registration-attempt", registration.id)
        if outcome == "APPROVED":
            paid = created + timedelta(minutes=self.rng.choice([self.rng.randint(1, 14), self.rng.randint(15, 600)]))
            paid = min(paid, registration.payment_deadline - timedelta(minutes=5))
            if paid > attempt_created + timedelta(minutes=15):
                # QR đầu tiên hết hạn, sinh viên tạo QR mới rồi mới chuyển khoản.
                self._expired_attempt(registration, attempt_created, amount)
                attempt_created = paid - timedelta(minutes=self.rng.randint(1, 9))
                code = self.ids.payment_code()
                attempt_id = self.ids.uuid("registration-attempt-2", registration.id)
            tx = self.sepay.record(amount, code, paid, attempt_id, registration_id=registration.id)
            self.rows.registration_attempts.add(
                id=attempt_id, registration_id=registration.id, payment_code=code, amount_vnd=amount, status="PAID",
                qr_expires_at=attempt_created + timedelta(minutes=15), paid_at=paid, sepay_transaction_id=tx,
                created_at=attempt_created, updated_at=paid + timedelta(milliseconds=2))
            registration.status = "APPROVED"
            registration.paid_at = paid
            registration.processed_at = paid + timedelta(milliseconds=self.rng.randint(30, 90))
            registration.processed_note = f"SePay {code}"
            registration.payment_code = code
            registration.updated_at = registration.processed_at
        elif outcome == "EXPIRED":
            self._expired_attempt(registration, attempt_created, amount, code)
            registration.status = "EXPIRED"
            registration.updated_at = registration.payment_deadline + timedelta(seconds=self.rng.randint(5, 59))
        else:
            self._expired_attempt(registration, attempt_created, amount, code)
            registration.status = "CANCELLED"
            registration.updated_at = created + timedelta(minutes=self.rng.randint(5, 360))
        self.all.append(registration)
        student.registrations.append(registration)
        return registration

    def _expired_attempt(self, registration: Registration, created: datetime, amount: int,
                         code: Optional[str] = None) -> None:
        expires = created + timedelta(minutes=15)
        self.rows.registration_attempts.add(
            id=self.ids.uuid("registration-attempt-expired", registration.id, created.isoformat()),
            registration_id=registration.id, payment_code=code or self.ids.payment_code(), amount_vnd=amount,
            status="EXPIRED", qr_expires_at=expires, paid_at=None, sepay_transaction_id=None, created_at=created,
            updated_at=expires + timedelta(seconds=self.rng.randint(1, 50)))

    def emit(self) -> None:
        for r in self.all:
            self.rows.registrations.add(
                id=r.id, student_id=r.student.id, campaign_id=r.campaign.id, cohort=r.cohort,
                building_id=r.bed.room.building.id, floor_id=r.bed.room.floor.id, bed_id=r.bed.id,
                total_amount=r.total_amount, stay_start_date=r.stay_start, stay_end_date=r.campaign.stay_end,
                total_months=r.campaign.stay_months, billed_months=r.billed_months, monthly_price=r.monthly_price,
                bed_handover_pending=False, bed_handed_over_at=r.handed_over_at, status=r.status,
                payment_deadline=r.payment_deadline, paid_at=r.paid_at, processed_note=r.processed_note,
                processed_by="sepay" if r.paid_at else None, processed_at=r.processed_at, created_at=r.created_at,
                updated_at=r.updated_at or r.created_at)


@dataclass
class StudentState:
    """Trạng thái cuối cùng của hồ sơ sinh viên (cột vị trí, ngày bắt đầu/kết thúc ở)."""

    start_date: Optional[date] = None
    end_date: Optional[date] = None
    residing: bool = False
    updated_at: Optional[datetime] = None


class ResidencyOffice:
    """Bàn giao giường, biên bản nhận phòng, hồ sơ lưu trú, hết kỳ, chuyển phòng, trả phòng."""

    CHECKOUT_REASONS = [
        "Gia đình chuyển vào thành phố, em về ở cùng gia đình",
        "Em thuê trọ gần nơi thực tập để tiện đi lại",
        "Em bảo lưu học kỳ để đi làm phụ giúp gia đình",
        "Em chuyển sang ở cùng người thân gần trường",
        "Sức khỏe không tốt, em về quê điều trị một thời gian",
        "Em đi thực tập dài hạn tại tỉnh khác",
    ]
    TRANSFER_REASONS = [
        "Em muốn chuyển sang phòng có bạn cùng lớp để tiện học nhóm",
        "Bạn cùng phòng sinh hoạt khác giờ, em khó nghỉ ngơi nên xin chuyển phòng",
        "Em muốn ở tầng thấp hơn vì đang bị đau chân",
        "Em có bạn cùng quê ở phòng khác, mong được ở chung",
        "Phòng hiện tại gần khu giặt phơi ồn, em xin chuyển phòng yên tĩnh hơn",
    ]
    TRANSFER_REJECT_NOTES = [
        "Phòng mong muốn đã đủ người trong kỳ này, đề nghị em đăng ký lại ở kỳ sau",
        "Lý do chưa đủ cơ sở để chuyển phòng giữa kỳ",
    ]

    def __init__(self, rows: RowFactory, ids: IdFactory, rng: random.Random, ledger: BedLedger,
                 codes: ResidencyCodeSequence, staff: list[Staff]):
        self.rows = rows
        self.ids = ids
        self.rng = rng
        self.ledger = ledger
        self.codes = codes
        self.staff = staff
        self.states: dict[str, StudentState] = {}

    # ---------- tiện ích ----------
    def office_time(self, day: date, earliest: int = 8, latest: int = 16) -> datetime:
        return Clock.vn(day, self.rng.randint(earliest, latest), self.rng.randint(0, 59), self.rng.randint(0, 59))

    def employee(self) -> Staff:
        return self.rng.choice(self.staff)

    def state(self, student: Student) -> StudentState:
        return self.states.setdefault(student.id, StudentState())

    def current_stay(self, student: Student) -> Optional[Stay]:
        open_stays = [s for s in student.stays if s.vacated_at is None]
        return open_stays[-1] if open_stays else None

    def _snapshot(self, student: Student) -> dict:
        return dict(student_id=student.id, student_code=student.code, student_name=student.full_name,
                    email=student.email, phone=student.phone, class_name=student.cohort, faculty=student.faculty)

    def _residency(self, student: Student, record_type: str, bed: Bed, registration: Registration,
                   moment: datetime, old_bed: Optional[Bed] = None, transfer_id: Optional[str] = None,
                   checkout_id: Optional[str] = None, reason: Optional[str] = None,
                   monthly_price: Optional[Decimal] = None) -> None:
        self.rows.residency.add(
            id=self.ids.uuid("residency", student.code, record_type, moment.isoformat()),
            code=self.codes.next(moment), student_id=student.id, student_code=student.code, record_type=record_type,
            building_id=bed.room.building.id, floor_id=bed.room.floor.id, bed_id=bed.id,
            old_building_id=old_bed.room.building.id if old_bed else None,
            old_floor_id=old_bed.room.floor.id if old_bed else None, old_bed_id=old_bed.id if old_bed else None,
            registration_id=registration.id, room_transfer_request_id=transfer_id,
            room_checkout_request_id=checkout_id, effective_date=moment, ended_reason=reason,
            expected_end_date=Clock.vn(registration.campaign.stay_end), stay_start_date=registration.stay_start,
            monthly_price=monthly_price if monthly_price is not None else registration.monthly_price,
            created_at=moment)

    def _check_in_record(self, registration: Registration, bed: Bed, created: datetime, expected: date,
                         stay_start: date, actual: datetime, kind: str = "REGISTRATION",
                         transfer_id: Optional[str] = None) -> str:
        record_id = self.ids.uuid("check-in", registration.id, bed.id, kind, created.isoformat())
        self.rows.check_ins.add(
            id=record_id, registration_id=registration.id, bed_id=bed.id, expected_check_in_date=expected,
            actual_check_in_date=actual, stay_start_date=stay_start, check_in_type=kind,
            room_transfer_request_id=transfer_id, has_signature=True, status="COMPLETED", locked_at=actual,
            created_at=created, updated_at=actual)
        for asset in bed.room.assets:
            if asset.status != "ACTIVE":
                continue
            checked = actual - timedelta(minutes=self.rng.randint(3, 25))
            self.rows.check_in_evaluations.add(
                id=self.ids.uuid("check-in-eval", record_id, asset.id), check_in_record_id=record_id,
                asset_id=asset.id, status="OK", issue_type=None, note=None, created_at=checked, updated_at=checked)
        return record_id

    def _asset_inspection(self, table, fk: str, request_id: str, bed: Bed, moment: datetime) -> None:
        for asset in bed.room.assets:
            if asset.status != "ACTIVE":
                continue
            table.add(**{"id": self.ids.uuid("inspection", request_id, asset.id), fk: request_id,
                         "asset_id": asset.id, "status": "OK", "issue_type": None, "note": None,
                         "cost_amount": None, "cost_responsibility": "NONE", "created_at": moment,
                         "updated_at": moment})

    # ---------- bàn giao giường & nhận phòng ----------
    def hand_over(self, registration: Registration, renewal_of: Optional[Stay] = None) -> Stay:
        """Bàn giao giường cho đơn đã duyệt: lúc 00:00 ngày bắt đầu ở (lịch chạy nền) hoặc ngay khi thanh toán."""
        student = registration.student
        start_midnight = Clock.vn(registration.stay_start, 0, 0, self.rng.randint(2, 50))
        handover = max(start_midnight, registration.processed_at + timedelta(milliseconds=200))
        registration.handed_over_at = handover
        registration.updated_at = handover
        state = self.state(student)
        if renewal_of is not None:
            previous = renewal_of.registration
            previous.status = "COMPLETED"
            previous.updated_at = handover
            renewal_of.vacated_at = handover
            stay = Stay(student, registration.bed, registration, handover, handover)
            stay.check_in_record_id = renewal_of.check_in_record_id
        else:
            if handover == start_midnight:
                day = registration.stay_start + timedelta(days=self.rng.choice([0, 0, 0, 1, 1, 2, 3]))
                checkin = Clock.vn(day, self.rng.randint(7, 19), self.rng.randint(0, 59), self.rng.randint(0, 59))
            else:
                checkin = handover + timedelta(hours=self.rng.randint(1, 30), minutes=self.rng.randint(0, 59))
            checkin = min(checkin, Clock.NOW - timedelta(hours=1))
            stay = Stay(student, registration.bed, registration, handover, checkin)
            stay.check_in_record_id = self._check_in_record(
                registration, registration.bed, registration.processed_at + timedelta(milliseconds=15),
                registration.stay_start, registration.stay_start, checkin)
            if not state.residing:
                state.start_date = registration.stay_start
                state.end_date = None
            state.residing = True
        state.updated_at = handover
        student.stays.append(stay)
        self._residency(student, "NEW", registration.bed, registration, handover)
        return stay

    # ---------- hết kỳ ----------
    def close_term(self, term_end: date, stays: list[Stay], next_by_student: dict[str, Registration]) -> list[tuple[Registration, Optional[Stay]]]:
        """Xử lý ngày hết kỳ cho các sinh viên đang ở; trả về các đơn kỳ sau cần bàn giao (kèm chỗ gia hạn cùng giường)."""
        handovers: list[tuple[Registration, Optional[Stay]]] = []
        for stay in stays:
            if stay.vacated_at is not None:
                continue
            student = stay.student
            next_registration = next_by_student.get(student.id)
            if next_registration and next_registration.bed.id == stay.bed.id:
                handovers.append((next_registration, stay))
                continue
            self._term_end_checkout(stay, term_end, continuing=next_registration is not None)
            if next_registration:
                handovers.append((next_registration, None))
        handed = {r.id for r, _ in handovers}
        for registration in next_by_student.values():
            if registration.id not in handed:
                handovers.append((registration, None))
        return handovers

    def _term_end_checkout(self, stay: Stay, term_end: date, continuing: bool) -> None:
        student = stay.student
        registration = stay.registration
        request_id = self.ids.hex_code("YCTP-", 8, "term-end", student.code, term_end.isoformat())
        created = Clock.vn(term_end - timedelta(days=14), 0, 0, self.rng.randint(10, 59))
        scheduled_by = self.employee()
        scheduled = self.office_time(term_end - timedelta(days=self.rng.randint(5, 12)))
        inspection_day = term_end - timedelta(days=1)
        inspected_by = self.employee()
        inspected = self.office_time(inspection_day)
        vacated = Clock.vn(term_end, self.rng.randint(8, 16), self.rng.randint(20, 59), self.rng.randint(0, 59))
        used = StayMath.used_months(registration.stay_start, term_end + timedelta(days=1), registration.billed_months)
        self.rows.checkouts.add(
            id=request_id, **self._snapshot(student), request_type="TERM_END", building_id=stay.bed.room.building.id,
            floor_id=stay.bed.room.floor.id, bed_id=stay.bed.id, expected_checkout_date=term_end,
            preferred_inspection_date=inspection_day, reason="Hết kỳ lưu trú", student_note=None, status="APPROVED",
            inspection_scheduled_at=scheduled, inspection_scheduled_by=scheduled_by.username,
            inspection_date=inspection_day, asset_inspection_completed_at=inspected,
            inspection_completed_by=inspected_by.username, rent_refund_amount=None,
            monthly_rent_price=registration.monthly_price, used_months=used, remaining_months=Decimal("0.0"),
            total_months=registration.billed_months, refund_payout_amount=None, refund_confirmed=False,
            refund_confirmed_by=None, refund_confirmed_at=None, deposit_amount=Decimal(0),
            deposit_refund_amount=Decimal(0), total_incurred_cost=Decimal(0), total_paid_cost=Decimal(0),
            outstanding_debt=Decimal(0), remaining_debt_after_deposit=Decimal(0), settlement_required=False,
            settled_at=vacated, vacated_at=vacated, processed_by=inspected_by.username,
            processed_by_user_id=inspected_by.id, processed_note="Đã kiểm tra tài sản, phòng bàn giao đầy đủ",
            processed_at=inspected, submitted_at=created, created_at=created, updated_at=vacated)
        self._asset_inspection(self.rows.checkout_evaluations, "room_checkout_request_id", request_id, stay.bed,
                               inspected)
        self._release(stay, vacated, term_end, request_id, "Hết kỳ lưu trú", continuing)

    def _release(self, stay: Stay, vacated: datetime, checkout_day: date, request_id: str, reason: str,
                 continuing: bool) -> None:
        student = stay.student
        stay.vacated_at = vacated
        stay.registration.status = "COMPLETED"
        stay.registration.updated_at = vacated
        state = self.state(student)
        state.updated_at = vacated
        if not continuing:
            self._residency(student, "CHECKOUT", stay.bed, stay.registration, vacated, checkout_id=request_id,
                            reason=reason, monthly_price=stay.bed.room.price)
            state.residing = False
            state.end_date = checkout_day

    # ---------- trả phòng giữa kỳ ----------
    def early_checkout(self, stay: Stay, submitted_day: date) -> None:
        student = stay.student
        registration = stay.registration
        request_id = self.ids.hex_code("YCTP-", 8, "early", student.code, submitted_day.isoformat())
        submitted = self.office_time(submitted_day, 7, 22)
        expected = submitted_day + timedelta(days=self.rng.randint(5, 14))
        preferred = expected - timedelta(days=self.rng.randint(1, 3))
        preferred = max(preferred, submitted_day + timedelta(days=1))
        scheduled_by = self.employee()
        scheduled = self.office_time(submitted_day + timedelta(days=1))
        inspected_by = self.employee()
        inspected = self.office_time(preferred)
        approved = inspected + timedelta(hours=self.rng.randint(1, 20))
        vacated = Clock.vn(expected, self.rng.randint(8, 16), self.rng.randint(20, 59), self.rng.randint(0, 59))
        approved = min(approved, vacated - timedelta(minutes=30))
        used = StayMath.used_months(registration.stay_start, expected + timedelta(days=1), registration.billed_months)
        remaining = (registration.billed_months - used).quantize(Decimal("0.1"))
        refund = StayMath.money(registration.monthly_price * remaining)
        refund_value = refund if refund > 0 else None
        self.rows.checkouts.add(
            id=request_id, **self._snapshot(student), request_type="NORMAL", building_id=stay.bed.room.building.id,
            floor_id=stay.bed.room.floor.id, bed_id=stay.bed.id, expected_checkout_date=expected,
            preferred_inspection_date=preferred, reason=self.rng.choice(self.CHECKOUT_REASONS), student_note=None,
            status="APPROVED", inspection_scheduled_at=scheduled, inspection_scheduled_by=scheduled_by.username,
            inspection_date=preferred, asset_inspection_completed_at=inspected,
            inspection_completed_by=inspected_by.username, rent_refund_amount=refund_value,
            monthly_rent_price=registration.monthly_price, used_months=used, remaining_months=remaining,
            total_months=registration.billed_months, refund_payout_amount=refund_value,
            refund_confirmed=refund_value is not None,
            refund_confirmed_by=inspected_by.username if refund_value else None,
            refund_confirmed_at=approved if refund_value else None, deposit_amount=Decimal(0),
            deposit_refund_amount=Decimal(0), total_incurred_cost=Decimal(0), total_paid_cost=Decimal(0),
            outstanding_debt=Decimal(0), remaining_debt_after_deposit=Decimal(0), settlement_required=False,
            settled_at=approved, vacated_at=vacated, processed_by=inspected_by.username,
            processed_by_user_id=inspected_by.id,
            processed_note=("Đã hoàn tiền phòng các tháng còn lại qua tài khoản ngân hàng của sinh viên"
                            if refund_value else "Đã kiểm tra tài sản, đồng ý cho trả phòng"),
            processed_at=approved, submitted_at=submitted, created_at=submitted, updated_at=vacated)
        self._asset_inspection(self.rows.checkout_evaluations, "room_checkout_request_id", request_id, stay.bed,
                               inspected)
        self.ledger.end_early(stay.bed, student, Clock.vn_date(stay.handover_at), expected + timedelta(days=1))
        self._release(stay, vacated, expected, request_id, "Trả phòng trước hạn", continuing=False)

    # ---------- chuyển phòng ----------
    def transfer(self, stay: Stay, submitted_day: date, target: Bed, approve: bool) -> Optional[Stay]:
        student = stay.student
        registration = stay.registration
        request_id = self.ids.hex_code("YCCP-", 8, "transfer", student.code, submitted_day.isoformat())
        submitted = self.office_time(submitted_day, 7, 22)
        preferred = submitted_day + timedelta(days=self.rng.randint(1, 3))
        processor = self.employee()
        base = dict(id=request_id, **self._snapshot(student), current_building_id=stay.bed.room.building.id,
                    current_floor_id=stay.bed.room.floor.id, current_bed_id=stay.bed.id,
                    desired_building_id=target.room.building.id, desired_floor_id=target.room.floor.id,
                    desired_bed_id=target.id, reason=self.rng.choice(self.TRANSFER_REASONS),
                    preferred_inspection_date=preferred, price_difference_acknowledged=False,
                    refund_confirmed=False, settlement_required=False, submitted_at=submitted, created_at=submitted)
        if not approve:
            processed = self.office_time(submitted_day + timedelta(days=1))
            self.rows.transfers.add(**base, status="REJECTED", processed_by=processor.username,
                                    processed_by_user_id=processor.id,
                                    processed_note=self.rng.choice(self.TRANSFER_REJECT_NOTES), processed_at=processed,
                                    updated_at=processed)
            return None
        scheduled = self.office_time(submitted_day + timedelta(days=1), 8, 11)
        inspected = self.office_time(preferred, 8, 11)
        processed = inspected + timedelta(hours=self.rng.randint(1, 4))
        processed = processed.replace(minute=self.rng.randint(20, 59))  # rời phòng sau khi kịp quyết toán điện nước
        self.rows.transfers.add(**base, status="APPROVED", inspection_scheduled_at=scheduled,
                                inspection_scheduled_by=processor.username, inspection_date=preferred,
                                asset_inspection_completed_at=inspected, inspection_completed_by=processor.username,
                                settled_at=processed, processed_by=processor.username,
                                processed_by_user_id=processor.id,
                                processed_note="Đồng ý chuyển phòng, hai phòng cùng mức giá nên không phát sinh chênh lệch",
                                processed_at=processed, updated_at=processed)
        self._asset_inspection(self.rows.transfer_evaluations, "room_transfer_request_id", request_id, stay.bed,
                               inspected)
        moved_on = Clock.vn_date(processed)
        term_end_exclusive = registration.campaign.stay_end + timedelta(days=1)
        self.ledger.end_early(stay.bed, student, Clock.vn_date(stay.handover_at), moved_on + timedelta(days=1))
        self.ledger.reserve(target, moved_on, term_end_exclusive, student)
        stay.vacated_at = processed
        checkin = processed + timedelta(hours=self.rng.randint(1, 5), minutes=self.rng.randint(0, 59))
        new_stay = Stay(student, target, registration, processed, checkin)
        new_stay.check_in_record_id = self._check_in_record(
            registration, target, processed + timedelta(milliseconds=40), moved_on, moved_on, checkin,
            kind="ROOM_TRANSFER", transfer_id=request_id)
        student.stays.append(new_stay)
        self._residency(student, "ROOM_TRANSFER", target, registration, processed, old_bed=stay.bed,
                        transfer_id=request_id, monthly_price=target.room.price)
        self.state(student).updated_at = processed
        return new_stay
