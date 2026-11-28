"""Hóa đơn điện nước theo phòng: kỳ chốt, người đại diện, quyết toán cuối phòng, thanh toán SePay, biểu giá theo bậc."""
from __future__ import annotations

import json
import random
from dataclasses import dataclass, field
from datetime import date, datetime, timedelta
from decimal import Decimal
from typing import Optional

from domain import UTC, Clock, IdFactory, Room, Staff, Stay, StayMath
from residency import RowFactory, SepayRecorder
from telemetry import RoomSeries, TelemetryBook

DEFAULT_SCHEDULE = ("DEFAULT", 10, 3, 5)  # (id, ngày thanh toán, số ngày nhắc trước, số ngày đóng trễ)
NOVEMBER_SCHEDULE = ("2cf1199a-bdc0-48f2-b676-e347890ac6a2", 15, 3, 5)
NOVEMBER_CLOSE = Clock.vn(date(2026, 11, 5))
SCHEDULE_SWITCH = Clock.vn(date(2026, 11, 4), 23, 0)



@dataclass
class Tariff:
    electricity_id: str
    water_id: str
    tiers: list[tuple[Decimal, Optional[Decimal], Decimal]]
    water_price: Decimal

    def electricity_lines(self, kwh: Decimal) -> tuple[list[dict], Decimal]:
        lines = []
        total = Decimal(0)
        for lower, upper, price in self.tiers:
            span = kwh - lower if upper is None else min(kwh, upper) - lower
            quantity = max(span, Decimal(0))
            amount = quantity * price
            total += amount
            lines.append({"from": float(lower), "to": None if upper is None else float(upper),
                          "quantity": float(quantity), "unitPrice": float(price), "amount": float(amount)})
        return lines, total


class TariffBook:
    """Giá cũ (07/2025 → 31/10/2026, thêm mới vào DB) và giá hiện hành (từ 01/11/2026, đã có trong DB)."""

    CURRENT = Tariff("8646b0cc-8042-4c2d-a31d-c08625475839", "c825b288-c03a-4876-ae48-e89e99738b6b",
                     [(Decimal(0), Decimal(100), Decimal(1901)), (Decimal(100), Decimal(200), Decimal(2289)),
                      (Decimal(200), Decimal(400), Decimal(2894)), (Decimal(400), Decimal(700), Decimal(3456)),
                      (Decimal(700), None, Decimal(3844))], Decimal(12000))
    CURRENT_FROM = date(2026, 11, 1)
    HISTORY_FROM = date(2025, 7, 1)

    def __init__(self, rows: RowFactory, ids: IdFactory, admin: Staff):
        self.history = Tariff(ids.uuid("tariff", "ELECTRICITY", "2025-07"), ids.uuid("tariff", "WATER", "2025-07"),
                              [(Decimal(0), Decimal(100), Decimal(1806)), (Decimal(100), Decimal(200), Decimal(2167)),
                               (Decimal(200), Decimal(400), Decimal(2729)), (Decimal(400), Decimal(700), Decimal(3285)),
                               (Decimal(700), None, Decimal(3640))], Decimal(11000))
        created = Clock.vn(date(2025, 6, 24), 9, 15)
        common = dict(effective_from=self.HISTORY_FROM, effective_to=self.CURRENT_FROM, status="ACTIVE",
                      activated_at=created, activated_by=admin.username, activated_by_user_id=admin.id,
                      created_by=admin.username, created_by_user_id=admin.id, version=1, created_at=created,
                      updated_at=Clock.vn(date(2026, 11, 4), 12, 59))
        rows.tariffs.add(id=self.history.electricity_id, commodity="ELECTRICITY", pricing_mode="PROGRESSIVE", **common)
        rows.tariffs.add(id=self.history.water_id, commodity="WATER", pricing_mode="FLAT_PER_UNIT", **common)
        for ordinal, (lower, upper, price) in enumerate(self.history.tiers):
            rows.tiers.add(id=ids.uuid("tier", "ELECTRICITY", ordinal), tariff_id=self.history.electricity_id,
                           ordinal=ordinal, lower_inclusive=lower, upper_exclusive=upper, unit_price=price)
        rows.tiers.add(id=ids.uuid("tier", "WATER", 0), tariff_id=self.history.water_id, ordinal=0,
                       lower_inclusive=Decimal(0), upper_exclusive=None, unit_price=self.history.water_price)

    def for_period(self, period_to: datetime) -> Tariff:
        month = Clock.vn_date(period_to - timedelta(seconds=1)).replace(day=1)
        return self.CURRENT if month >= self.CURRENT_FROM else self.history


@dataclass
class Bill:
    id: str
    room: Room
    period_from: datetime
    period_to: datetime
    issued_at: datetime
    representative: str
    members: list[str]
    final: bool
    schedule: tuple
    kwh: Decimal = Decimal(0)
    water: Decimal = Decimal(0)
    amount: Decimal = Decimal(0)
    snapshot: str = ""
    paid_at: Optional[datetime] = None


@dataclass
class RoomOutcome:
    representative: Optional[str]
    last_closed_at: Optional[datetime]
    bills: list[Bill] = field(default_factory=list)


class UtilityDesk:
    """Chạy lại lịch sử điện nước của từng phòng theo thứ tự thời gian (nhận phòng, chốt kỳ, rời phòng)."""

    def __init__(self, rows: RowFactory, ids: IdFactory, rng: random.Random, sepay: SepayRecorder,
                 tariffs: TariffBook, admin: Staff, telemetry: TelemetryBook):
        self.telemetry = telemetry
        self.rows = rows
        self.ids = ids
        self.rng = rng
        self.sepay = sepay
        self.tariffs = tariffs
        self.admin = admin
        self.bill_transactions: list[tuple[str, int]] = []

    @staticmethod
    def closes() -> list[datetime]:
        result = []
        day = date(2025, 8, 1)
        while day <= date(2026, 11, 1):
            result.append(Clock.vn(day))
            day = Clock.first_of_next_month(day)
        result.append(NOVEMBER_CLOSE)
        return result

    def run_room(self, room: Room, stays: list[Stay]) -> RoomOutcome:
        meter = self.telemetry.build(room, stays)
        events: list[tuple[datetime, int, object]] = []
        for stay in stays:
            events.append((stay.checkin_at, 0, stay))
            if stay.vacated_at is not None and stay.vacated_at <= Clock.NOW:
                events.append((stay.vacated_at, 2, stay))
        for close in self.closes():
            events.append((close, 1, close))
        events.sort(key=lambda e: (e[0], e[1]))
        present: list[Stay] = []
        cursor: Optional[datetime] = None
        rep: Optional[str] = None
        outcome = RoomOutcome(None, None)
        for moment, kind, payload in events:
            if moment > Clock.NOW:
                break
            if kind == 0:
                stay = payload
                if not present:
                    cursor = Clock.truncate_hour(moment)
                    rep = stay.student.id
                    self.rows.handovers.add(id=self.ids.uuid("utility-handover", room.id, moment.isoformat()),
                                            room_id=room.id, actor_id=stay.student.id,
                                            previous_representative_id=None, representative_id=rep,
                                            action="CHECK_IN", created_at=moment)
                present.append(stay)
            elif kind == 1:
                if present and cursor is not None and cursor < moment:
                    schedule = NOVEMBER_SCHEDULE if moment >= SCHEDULE_SWITCH else DEFAULT_SCHEDULE
                    issued = (moment + timedelta(seconds=self.rng.randint(5, 40)) if schedule is NOVEMBER_SCHEDULE
                              else moment + timedelta(hours=self.rng.uniform(8, 11)))
                    outcome.bills.append(self._bill(room, cursor, moment, issued, rep, stays, present, meter,
                                                    final=False, schedule=schedule))
                    cursor = moment
            else:
                stay = payload
                present.remove(stay)
                if any(p.student.id == stay.student.id for p in present):
                    continue  # gia hạn cùng giường: vẫn là người đó
                if present and rep == stay.student.id:
                    successor = min(present, key=lambda p: p.checkin_at)
                    created = max(moment - timedelta(hours=2), successor.checkin_at + timedelta(minutes=1))
                    self.rows.handovers.add(id=self.ids.uuid("utility-handover", room.id, created.isoformat(), "appoint"),
                                            room_id=room.id, actor_id=self.admin.id,
                                            previous_representative_id=rep,
                                            representative_id=successor.student.id, action="APPOINTED",
                                            created_at=created)
                    rep = successor.student.id
                if not present:
                    to = Clock.truncate_hour(moment)
                    if cursor is not None and to > cursor:
                        issued = to + timedelta(minutes=self.rng.uniform(1, 5))
                        outcome.bills.append(self._bill(room, cursor, to, issued, stay.student.id, stays, [stay],
                                                        meter, final=True, schedule=self._schedule_at(to),
                                                        include=[stay]))
                        outcome.last_closed_at = to
                    elif outcome.bills:
                        outcome.bills[-1].final = True
                        outcome.last_closed_at = outcome.bills[-1].period_to
                    cursor = None
                    rep = None
        if present:
            outcome.representative = rep
            outcome.last_closed_at = cursor
        self._settle(room, outcome.bills, stays)
        return outcome

    @staticmethod
    def _schedule_at(moment: datetime) -> tuple:
        return NOVEMBER_SCHEDULE if moment >= SCHEDULE_SWITCH else DEFAULT_SCHEDULE

    def _bill(self, room: Room, start: datetime, end: datetime, issued: datetime, rep: str, stays: list[Stay],
              present: list[Stay], meter: RoomSeries, final: bool, schedule: tuple,
              include: Optional[list[Stay]] = None) -> Bill:
        members = sorted({s.student.id for s in stays if s.handover_at <= end - timedelta(seconds=1)
                          and (s.vacated_at is None or s.vacated_at > end - timedelta(seconds=1))} | {rep})
        bill = Bill(self.ids.uuid("utility-bill", room.id, start.isoformat(), end.isoformat()), room, start, end,
                    issued, rep, members, final, schedule)
        elec_start, water_start = meter.meter_at(start)
        elec_end, water_end = meter.meter_at(end)
        kwh = Decimal(str(round(elec_end - elec_start, 3)))
        water = Decimal(str(round(water_end - water_start, 4)))
        measured_hours = meter.hours_between(start, end)
        tariff = self.tariffs.for_period(end)
        lines, electricity_cost = tariff.electricity_lines(kwh)
        water_cost_raw = water * tariff.water_price
        electricity_cost = StayMath.money(electricity_cost)
        water_cost = StayMath.money(water_cost_raw)
        hours = int((end - start).total_seconds() // 3600)
        snapshot = {
            "telemetry": {
                "roomCode": room.code, "from": self._iso(start), "to": self._iso(end), "expectedHours": hours,
                "electricityHours": measured_hours, "waterHours": measured_hours,
                "complete": measured_hours == hours, "fullCoverage": measured_hours == hours,
                "electricityKwh": float(kwh), "waterM3": float(water), "electricityStartKwh": elec_start,
                "electricityEndKwh": elec_end, "waterStartM3": water_start, "waterEndM3": water_end,
                "electricityMissingHours": hours - measured_hours, "electricityGapKwh": 0.0,
                "electricityMeterResets": 0, "waterMissingHours": hours - measured_hours,
                "deferredToNextPeriod": False, "source": "IOT_HOURLY",
                "electricityReadingIds": [], "waterReadingIds": []},
            "water": {"consumption": float(water), "estimatedCost": int(water_cost), "priceStatus": "CONFIGURED",
                      "tariffVersionId": tariff.water_id,
                      "lines": [{"from": 0.0, "to": None, "quantity": float(water), "unitPrice": float(tariff.water_price),
                                 "amount": float(water_cost_raw)}]},
            "electricity": {"consumption": float(kwh), "estimatedCost": int(electricity_cost),
                            "priceStatus": "CONFIGURED", "tariffVersionId": tariff.electricity_id, "lines": lines},
        }
        bill.kwh, bill.water = kwh, water
        bill.amount = electricity_cost + water_cost
        bill.snapshot = json.dumps(snapshot, ensure_ascii=False)
        return bill

    @staticmethod
    def _iso(moment: datetime) -> str:
        return moment.astimezone(UTC).strftime("%Y-%m-%dT%H:%M:%SZ")

    # ---------- hạn và thanh toán ----------
    @staticmethod
    def _deadline(day: date) -> datetime:
        return Clock.vn(day, 23, 59)

    def _milestones(self, bill: Bill) -> tuple[datetime, datetime, datetime]:
        _, due_day, reminder_days, late_days = bill.schedule
        close_date = Clock.vn_date(bill.period_to)
        due = close_date.replace(day=due_day)
        if due <= close_date:
            due = Clock.first_of_next_month(close_date).replace(day=due_day)
        due_at = self._deadline(due)
        due_soon = Clock.vn(due - timedelta(days=reminder_days), 8, 0)
        grace = self._deadline(due + timedelta(days=late_days))
        return due_at, due_soon, grace

    def _settle(self, room: Room, bills: list[Bill], stays: list[Stay]) -> None:
        departures = sorted(s.vacated_at for s in stays if s.vacated_at is not None and s.vacated_at <= Clock.NOW)
        for bill in bills:
            due_at, due_soon, grace = self._milestones(bill)
            if bill.final:
                paid = bill.issued_at + timedelta(minutes=self.rng.uniform(1, 6))
            else:
                roll = self.rng.random()
                if roll < 0.80:
                    paid = bill.issued_at + (due_soon - bill.issued_at) * self.rng.uniform(0.05, 0.98)
                elif roll < 0.92:
                    paid = due_soon + (due_at - due_soon) * self.rng.uniform(0.05, 0.98)
                elif roll < 0.97:
                    paid = due_at + (grace - due_at) * self.rng.uniform(0.05, 0.95)
                else:
                    paid = grace + timedelta(hours=self.rng.uniform(2, 120))
                upcoming = [d for d in departures if d > bill.issued_at]
                if upcoming and paid > upcoming[0] - timedelta(minutes=30):
                    paid = max(bill.issued_at + timedelta(minutes=10), upcoming[0] - timedelta(hours=self.rng.uniform(0.5, 6)))
                paid = min(paid, Clock.NOW - timedelta(minutes=5))
            bill.paid_at = paid
            due_soon_notified = due_soon + timedelta(seconds=self.rng.randint(2, 30)) if paid > due_soon and not bill.final else None
            overdue_notified = grace + timedelta(seconds=self.rng.randint(2, 30)) if paid > grace and not bill.final else None
            stage = "PAID_LATE" if paid > grace else "PAID"
            version = 1 + (due_soon_notified is not None) + (overdue_notified is not None) + 1
            self.rows.utility_bills.add(
                id=bill.id, room_id=room.id, room_code=room.code, period_from=bill.period_from,
                period_to=bill.period_to, issued_at=bill.issued_at, due_at=due_at, due_soon_at=due_soon,
                grace_ends_at=grace, due_soon_notified_at=due_soon_notified, overdue_notified_at=overdue_notified,
                representative_id=bill.representative, member_ids=",".join(bill.members), electricity_kwh=bill.kwh,
                water_m3=bill.water, amount=bill.amount, pricing_snapshot=bill.snapshot, status="PAID", stage=stage,
                paid_at=paid, paid_by=bill.representative, payment_method="SEPAY", final_settlement=bill.final,
                schedule_id=bill.schedule[0], version=version)
            amount = int(bill.amount)
            attempt_id = self.ids.uuid("utility-attempt", bill.id)
            attempt_created = paid - timedelta(minutes=self.rng.uniform(0.5, 6))
            code = self.ids.payment_code()
            tx = self.sepay.record(amount, code, paid, attempt_id, utility_bill_id=bill.id)
            self.rows.utility_attempts.add(id=attempt_id, bill_id=bill.id, student_id=bill.representative,
                                           payment_code=code, amount_vnd=amount, status="PAID",
                                           expires_at=attempt_created + timedelta(minutes=15), paid_at=paid,
                                           transaction_id=tx, created_at=attempt_created)
            self.bill_transactions.append((bill.id, tx))
