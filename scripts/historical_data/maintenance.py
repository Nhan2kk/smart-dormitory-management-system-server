"""Yêu cầu hỗ trợ/bảo trì do sinh viên đang ở gửi, xử lý theo đúng các bước của SupportMaintenanceRequestService."""
from __future__ import annotations

import random
from datetime import date, datetime, timedelta
from decimal import Decimal

from domain import Clock, IdFactory, Room, Staff, Stay
from residency import RowFactory

ISSUES = [
    ("ELECTRICAL", "ROOM", "Ổ cắm gần bàn học không có điện", "Ổ cắm đôi cạnh bàn học bị mất điện từ tối qua, đã thử cắm thiết bị khác vẫn không được."),
    ("ELECTRICAL", "ROOM", "Bóng đèn phòng bị chập chờn", "Đèn tuýp giữa phòng nhấp nháy liên tục, buổi tối rất khó học bài."),
    ("ELECTRICAL", "COMMON_AREA", "Đèn hành lang tầng bị hỏng", "Hai bóng đèn hành lang gần cầu thang không sáng, đi lại buổi tối không an toàn."),
    ("PLUMBING", "ROOM", "Vòi sen nhà vệ sinh bị rò nước", "Vòi sen rò nước ở khớp nối, nước chảy liên tục kể cả khi đã khóa."),
    ("PLUMBING", "ROOM", "Bồn cầu xả nước yếu", "Bồn cầu xả nước rất yếu, phải xả nhiều lần."),
    ("PLUMBING", "ROOM", "Lavabo bị nghẹt", "Lavabo thoát nước chậm, nước đọng lại trong bồn."),
    ("INTERNET", "ROOM", "Wifi phòng chập chờn", "Wifi trong phòng rớt mạng liên tục vào buổi tối, không học trực tuyến được."),
    ("INTERNET", "COMMON_AREA", "Mất wifi khu tự học", "Khu tự học ở sảnh không bắt được wifi từ sáng nay."),
    ("DOOR_LOCK", "ROOM", "Khóa cửa phòng bị kẹt", "Ổ khóa cửa chính bị kẹt, phải xoay nhiều lần mới mở được."),
    ("DOOR_LOCK", "ROOM", "Bản lề cửa nhà vệ sinh bị lỏng", "Cửa nhà vệ sinh xệ xuống do bản lề lỏng, đóng không kín."),
    ("APPLIANCE", "ROOM", "Quạt trần kêu to", "Quạt trần phát ra tiếng kêu lớn khi bật số cao."),
    ("APPLIANCE", "ROOM", "Điều hòa không mát", "Điều hòa chạy nhưng không mát, có nhỏ nước xuống sàn."),
    ("APPLIANCE", "COMMON_AREA", "Máy nước nóng lạnh tầng không hoạt động", "Cây nước nóng lạnh ở đầu hành lang không ra nước nóng."),
    ("OTHER", "ROOM", "Giường tầng bị lung lay", "Khung giường tầng trên bị lung lay, có tiếng kêu khi trèo lên."),
    ("OTHER", "ROOM", "Rèm cửa sổ bị rơi", "Thanh treo rèm cửa sổ bị bung ốc, rèm rơi xuống."),
]
DONE_NOTES = ["Đã sửa xong, dùng bình thường", "Đã kiểm tra lại, ổn rồi ạ", "Cảm ơn BQL đã hỗ trợ nhanh", None]
REJECT_NOTES = [
    "Thiết bị cá nhân của sinh viên, không thuộc phạm vi BQL sửa chữa",
    "Sự cố đã được xử lý trong yêu cầu khác của cùng phòng",
]


class MaintenanceDesk:
    """Mỗi phòng có người ở, mỗi tháng có xác suất phát sinh một yêu cầu; hầu hết đã xử lý xong."""

    def __init__(self, rows: RowFactory, ids: IdFactory, rng: random.Random, staff: list[Staff]):
        self.rows = rows
        self.ids = ids
        self.rng = rng
        self.staff = staff

    def generate(self, rooms: list[Room], stays: list[Stay], first_month: date, last_day: date) -> int:
        created = 0
        month = first_month
        while month <= last_day:
            next_month = Clock.first_of_next_month(month)
            for room in rooms:
                if self.rng.random() >= 0.11:
                    continue
                moment = Clock.vn(month) + timedelta(days=self.rng.uniform(0, (next_month - month).days - 1),
                                                     hours=self.rng.uniform(7, 15))
                if moment.date() > last_day:
                    continue
                present = [s for s in stays if s.bed.room.id == room.id and s.checkin_at <= moment
                           and (s.vacated_at is None or moment < s.vacated_at - timedelta(days=3))]
                if not present:
                    continue
                self._request(self.rng.choice(present), moment)
                created += 1
            month = next_month
        return created

    def _request(self, stay: Stay, submitted: datetime) -> None:
        student = stay.student
        room = stay.bed.room
        issue_type, location, title, description = self.rng.choice(ISSUES)
        if issue_type == "APPLIANCE" and "Điều hòa" in title and not room.has_ac:
            issue_type, location, title, description = ISSUES[10]
        request_id = self.ids.hex_code("YCBT-", 8, "maintenance", student.code, submitted.isoformat())
        staff = self.rng.choice(self.staff)
        priority = self.rng.choices(["LOW", "MEDIUM", "HIGH"], [2, 6, 2])[0]
        row = dict(id=request_id, student_id=student.id, student_code=student.code, student_name=student.full_name,
                   email=student.email, phone=student.phone, class_name=student.cohort, faculty=student.faculty,
                   building_id=room.building.id, room_id=room.id, issue_location=location, issue_type=issue_type,
                   priority=priority, source="STUDENT_SUBMITTED", title=title, description=description,
                   reopen_count=0, submitted_at=submitted, created_at=submitted)
        received = submitted + timedelta(hours=self.rng.uniform(0.5, 20))
        if self.rng.random() < 0.07:
            row.update(status="REJECTED", processed_by=staff.username, processed_by_user_id=staff.id,
                       processed_note=self.rng.choice(REJECT_NOTES), processed_at=received, updated_at=received)
            self.rows.maintenance.add(**row)
            return
        repaired = received + timedelta(hours=self.rng.uniform(3, 72))
        feedback = repaired + timedelta(hours=self.rng.uniform(1, 40))
        responsibility = self.rng.choice(["DORMITORY", "NONE"])
        cost = Decimal(self.rng.choice([80, 120, 150, 200, 250, 350, 450]) * 1000) if responsibility == "DORMITORY" else None
        row.update(processed_by=staff.username, processed_by_user_id=staff.id, processed_at=received,
                   received_at=received, processed_note="Đã tiếp nhận, kỹ thuật sẽ kiểm tra trong ngày")
        if repaired >= Clock.NOW:
            row.update(status="RECEIVED", updated_at=received)
        elif feedback >= Clock.NOW:
            row.update(status="REPAIRED", repaired_at=repaired, cost_responsibility=responsibility, cost_amount=cost,
                       updated_at=repaired)
        else:
            note = self.rng.choice(DONE_NOTES)
            row.update(status="COMPLETED", repaired_at=repaired, cost_responsibility=responsibility, cost_amount=cost,
                       student_feedback_at=feedback, student_feedback_note=note, completed_at=feedback,
                       completed_by=student.username, updated_at=feedback)
            self.rows.maintenance_feedback.add(id=self.ids.uuid("maintenance-feedback", request_id),
                                               request_id=request_id, result="done", note=note, occurred_at=feedback)
        self.rows.maintenance.add(**row)
