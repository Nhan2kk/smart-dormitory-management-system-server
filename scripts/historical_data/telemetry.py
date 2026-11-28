"""Chỉ số điện nước theo giờ của từng phòng (MongoDB), sinh bằng đúng mô hình tiêu thụ của simulator IoT.

Mô hình lấy từ ``smart-dormitory-management-system-ai/app/modules/anomaly/training/profile.py`` (bản Python của
``RoomConsumptionProfile.java``) nên lịch sử có cùng nhịp với dữ liệu simulator đang sinh và dữ liệu huấn luyện AI.
Hóa đơn tháng trong Postgres được cộng từ chính các giờ này nên hai nơi khớp nhau.
"""
from __future__ import annotations

import importlib.util
import json
import os
import random
import subprocess
import sys
from bisect import bisect_right
from dataclasses import dataclass, field
from datetime import datetime, timedelta
from decimal import Decimal
from pathlib import Path
from typing import Optional

from domain import UTC, VN, Clock, Room, Stay

PROFILE_PATH = Path("smart-dormitory-management-system-ai/app/modules/anomaly/training/profile.py")
ELECTRICITY_CLASS = "fit.se.smartdormitorymanagementsystemiot.models.ElectricityHourlyReading"
WATER_CLASS = "fit.se.smartdormitorymanagementsystemiot.models.WaterHourlyReading"


class ConsumptionProfile:
    """Nạp profile.py của AI service theo đường dẫn file (không kéo theo package app)."""

    def __init__(self, workspace_root: Path):
        path = workspace_root / PROFILE_PATH
        spec = importlib.util.spec_from_file_location("sdms_consumption_profile", path)
        module = importlib.util.module_from_spec(spec)
        sys.modules[spec.name] = module
        spec.loader.exec_module(module)
        self.module = module

    def hour(self, room: Room, occupants: int, interval_end: datetime):
        return self.module.for_hour(room.code, room.code[0], occupants, interval_end)


@dataclass
class MongoState:
    """Bản ghi giờ đang có: giờ đầu/cuối của từng phòng và id tài liệu SIM trong iot_hourly_telemetry."""

    first: dict[str, datetime]
    last: dict[str, datetime]
    telemetry_ids: set[str]


class MongoStateReader:
    """Đọc (chỉ đọc) trạng thái MongoDB qua mongosh bằng MONGODB_URI trong .env của IoT service."""

    SCRIPT = """
const d = db.getSiblingDB('%s');
const out = {first: {}, last: {}, telemetry_ids: []};
d.electricity_hourly_readings.aggregate([{$group: {_id: '$room.roomCode', f: {$min: '$recordedAt'}, l: {$max: '$recordedAt'}}}])
  .forEach(r => { out.first[r._id] = r.f.toISOString(); out.last[r._id] = r.l.toISOString(); });
d.iot_hourly_telemetry.find({deviceId: /^SIM_/}, {_id: 1}).forEach(r => out.telemetry_ids.push(String(r._id)));
print(JSON.stringify(out));
"""

    def __init__(self, iot_root: Path):
        self.iot_root = iot_root

    def _env(self) -> dict[str, str]:
        values = {}
        for line in (self.iot_root / ".env").read_text(encoding="utf-8").splitlines():
            if "=" in line and not line.strip().startswith("#"):
                key, value = line.split("=", 1)
                values[key.strip()] = value.strip()
        return values

    def uri_and_db(self) -> tuple[str, str]:
        env = self._env()
        return env["MONGODB_URI"], env.get("MONGODB_DATABASE", "smart_dormitory")

    def read(self, cache: Optional[Path] = None) -> MongoState:
        if cache and cache.exists():
            raw = cache.read_text(encoding="utf-8")
        else:
            uri, database = self.uri_and_db()
            result = subprocess.run(["mongosh", uri, "--quiet", "--eval", self.SCRIPT % database],
                                    capture_output=True, text=True, encoding="utf-8", env=dict(os.environ))
            if result.returncode != 0:
                raise SystemExit("Đọc MongoDB thất bại: " + result.stderr.strip()[-400:])
            raw = result.stdout.strip().splitlines()[-1]
            if cache:
                cache.write_text(raw, encoding="utf-8")
        data = json.loads(raw)
        parse = lambda value: datetime.fromisoformat(value.replace("Z", "+00:00"))
        return MongoState({k: parse(v) for k, v in data["first"].items()},
                          {k: parse(v) for k, v in data["last"].items()}, set(data["telemetry_ids"]))


@dataclass
class HourPoint:
    end: datetime
    occupants: int
    usage: object
    elec_start: float
    elec_end: float
    water_start: float
    water_end: float
    rewrite: bool


@dataclass
class RoomSeries:
    """Chuỗi giờ của một phòng; chỉ số công tơ tại một mốc = chỉ số cuối của giờ gần nhất trước mốc đó."""

    room: Room
    initial_elec: float
    initial_water: float
    points: list[HourPoint] = field(default_factory=list)
    _ends: list[datetime] = field(default_factory=list)

    def index(self) -> None:
        self._ends = [p.end for p in self.points]

    def meter_at(self, moment: datetime) -> tuple[float, float]:
        i = bisect_right(self._ends, moment)
        if i == 0:
            return self.initial_elec, self.initial_water
        point = self.points[i - 1]
        return point.elec_end, point.water_end

    def hours_between(self, start: datetime, end: datetime) -> int:
        return bisect_right(self._ends, end) - bisect_right(self._ends, start)


class TelemetryBook:
    """Dựng chuỗi giờ từng phòng từ lịch ở của sinh viên và ghi tài liệu MongoDB tương ứng."""

    def __init__(self, profile: ConsumptionProfile, state: MongoState, rewrite_rooms: set[str], rng: random.Random):
        self.profile = profile
        self.state = state
        self.rewrite_rooms = rewrite_rooms
        self.rng = rng
        self.series: dict[str, RoomSeries] = {}

    def build(self, room: Room, stays: list[Stay]) -> RoomSeries:
        series = RoomSeries(room, round(self.rng.uniform(900, 3200), 3), round(self.rng.uniform(120, 480), 4))
        if not stays:
            self.series[room.id] = series
            return series
        first_existing = self.state.first.get(room.code)
        last_existing = self.state.last.get(room.code)
        rewrite = room.id in self.rewrite_rooms and first_existing is not None
        start = Clock.truncate_hour(min(s.checkin_at for s in stays)) + timedelta(hours=1)
        if rewrite:
            stop = last_existing
        else:
            stop = (first_existing - timedelta(hours=1)) if first_existing else Clock.truncate_hour(Clock.NOW)
            stop = min(stop, Clock.truncate_hour(max(s.vacated_at or Clock.NOW for s in stays)) + timedelta(hours=1))
        intervals = sorted((s.checkin_at, s.vacated_at) for s in stays)
        elec, water = series.initial_elec, series.initial_water
        moment = start.astimezone(UTC)
        stop = stop.astimezone(UTC)
        while moment <= stop:
            begin = moment - timedelta(hours=1)
            occupants = sum(1 for a, b in intervals if a < moment and (b is None or b > begin))
            in_existing = first_existing is not None and moment >= first_existing
            if occupants > 0 or (rewrite and in_existing):
                usage = self.profile.hour(room, occupants, moment)
                new_elec = round(elec + usage.electricity_kwh, 3)
                new_water = round(water + usage.water_m3, 4)
                series.points.append(HourPoint(moment, occupants, usage, elec, new_elec, water, new_water,
                                               rewrite and in_existing))
                elec, water = new_elec, new_water
            moment += timedelta(hours=1)
        series.index()
        self.series[room.id] = series
        return series

    # ---------- tài liệu MongoDB ----------
    @staticmethod
    def _date(moment: datetime) -> dict:
        return {"$date": moment.astimezone(UTC).strftime("%Y-%m-%dT%H:%M:%S.%f")[:-3] + "Z"}

    HOURLY_FROM = Clock.vn(datetime(2026, 6, 1).date())

    def _hourly(self, point: HourPoint) -> bool:
        """Từ hè 2026 lưu theo giờ (biểu đồ chi tiết ngày của sinh viên dùng); trước đó lưu theo ngày cho vừa dung lượng."""
        return point.rewrite or point.end - timedelta(hours=1) >= self.HOURLY_FROM

    def write(self, out_dir: Path) -> dict[str, int]:
        """Lịch sử trước 01/06/2026 lưu theo NGÀY (vừa gói Atlas miễn phí); từ 01/06/2026 lưu theo GIỜ. Các giờ
        simulator đã ghi của phòng đang ở được ghi lại theo giờ (thay thế, không tăng dung lượng)."""
        out_dir.mkdir(parents=True, exist_ok=True)
        counts = {"daily_new": 0, "hourly_new": 0, "hourly_rewrite": 0, "telemetry_updates": 0}
        with open(out_dir / "electricity_hourly_readings.json", "w", encoding="utf-8", newline="\n") as elec_file, \
                open(out_dir / "water_hourly_readings.json", "w", encoding="utf-8", newline="\n") as water_file, \
                open(out_dir / "iot_hourly_telemetry.json", "w", encoding="utf-8", newline="\n") as telemetry_file:
            for series in sorted(self.series.values(), key=lambda s: s.room.code):
                for day_points in self._history_days(series):
                    elec_doc, water_doc = self._daily_documents(series.room, day_points)
                    elec_file.write(json.dumps(elec_doc, ensure_ascii=False) + "\n")
                    water_file.write(json.dumps(water_doc, ensure_ascii=False) + "\n")
                    counts["daily_new"] += 1
                for point in series.points:
                    if not self._hourly(point):
                        continue
                    elec_doc, water_doc = self._documents(series.room, point)
                    elec_file.write(json.dumps(elec_doc, ensure_ascii=False) + "\n")
                    water_file.write(json.dumps(water_doc, ensure_ascii=False) + "\n")
                    counts["hourly_rewrite" if point.rewrite else "hourly_new"] += 1
                    if point.rewrite:
                        hour_key = point.end.astimezone(VN).strftime("%Y%m%d%H")
                        telemetry_id = f"SIM_{series.room.code}_{hour_key}"
                        if telemetry_id in self.state.telemetry_ids:
                            telemetry_file.write(json.dumps(self._telemetry_update(series.room, point, telemetry_id),
                                                            ensure_ascii=False) + "\n")
                            counts["telemetry_updates"] += 1
        return counts

    def _history_days(self, series: RoomSeries) -> list[list[HourPoint]]:
        """Các giờ lịch sử trước 01/06/2026 gom theo ngày Việt Nam của đầu giờ (giờ 23–24 thuộc ngày đó)."""
        days: dict = {}
        for point in series.points:
            if self._hourly(point):
                continue
            day = (point.end - timedelta(hours=1)).astimezone(VN).date()
            days.setdefault(day, []).append(point)
        return [days[d] for d in sorted(days)]

    def _daily_documents(self, room: Room, points: list[HourPoint]) -> tuple[dict, dict]:
        """Một bản ghi/ngày: tổng tiêu thụ của các giờ có người ở, chỉ số đầu/cuối ngày, đặt lúc 23:00 của ngày đó."""
        day = (points[0].end - timedelta(hours=1)).astimezone(VN).date()
        # 23:00 của ngày; ngày giáp ranh với giờ simulator đã ghi thì lấy mốc cuối của phần lịch sử để không trùng/chen.
        recorded = min(Clock.vn(day, 23), points[-1].end).astimezone(UTC)
        hours = len(points)
        kwh = round(sum(p.usage.electricity_kwh for p in points), 3)
        liters = round(sum(p.usage.water_liters for p in points), 1)
        active_seconds = sum(p.usage.water_active_seconds for p in points)
        flows = [p.usage.avg_flow_rate_lpm for p in points if p.usage.water_liters > 0]
        occupants = max(p.occupants for p in points)
        local = recorded.astimezone(VN)
        key = local.strftime("%Y%m%d%H")
        snapshot = {"roomId": "room-" + room.code.lower(), "roomCode": room.code, "buildingCode": room.code[0],
                    "floor": room.floor.number, "occupantsCount": occupants}
        context = {"hourOfDay": local.hour, "dayOfWeek": local.isoweekday(), "isWeekend": local.isoweekday() >= 6}
        created = self._date(Clock.vn(day + timedelta(days=1), 0, 5))
        note = f"Dữ liệu lịch sử tổng hợp theo ngày ({hours} giờ có người ở)"
        elec_doc = {
            "_id": f"elec_{room.code.lower()}_{key}", "deviceId": "SIM_" + room.code, "recordedAt": self._date(recorded),
            "granularity": "DAY", "coveredHours": hours, "room": snapshot,
            "metrics": {"startKwh": points[0].elec_start, "endKwh": points[-1].elec_end, "consumptionKwh": kwh,
                        "peakPowerW": max(p.usage.peak_power_w for p in points),
                        "avgPowerW": round(kwh * 1000 / hours, 1),
                        "minVoltageV": min(p.usage.min_voltage_v for p in points),
                        "avgVoltageV": round(sum(p.usage.avg_voltage_v for p in points) / hours, 1),
                        "maxCurrentA": max(p.usage.max_current_a for p in points)},
            "context": context, "aiLabel": {"status": "NORMAL", "riskScore": 0.0, "note": note},
            "createdAt": created, "_class": ELECTRICITY_CLASS}
        water_doc = {
            "_id": f"water_{room.code.lower()}_{key}", "deviceId": "SIM_" + room.code, "recordedAt": self._date(recorded),
            "granularity": "DAY", "coveredHours": hours, "room": snapshot,
            "metrics": {"startM3": points[0].water_start, "endM3": points[-1].water_end,
                        "consumptionM3": round(points[-1].water_end - points[0].water_start, 4),
                        "consumptionLiters": liters, "activeMinutes": int(round(active_seconds / 60)),
                        "avgFlowRateLpm": round(sum(flows) / len(flows), 2) if flows else 0.0,
                        "peakFlowRateLpm": max((p.usage.peak_flow_rate_lpm for p in points), default=0.0)},
            "context": context, "aiLabel": {"status": "NORMAL", "riskScore": 0.0, "note": note},
            "createdAt": created, "_class": WATER_CLASS}
        return elec_doc, water_doc

    def _documents(self, room: Room, point: HourPoint) -> tuple[dict, dict]:
        u = point.usage
        local = point.end.astimezone(VN)
        key = local.strftime("%Y%m%d%H")
        snapshot = {"roomId": "room-" + room.code.lower(), "roomCode": room.code, "buildingCode": room.code[0],
                    "floor": room.floor.number, "occupantsCount": point.occupants}
        context = {"hourOfDay": local.hour, "dayOfWeek": local.isoweekday(), "isWeekend": local.isoweekday() >= 6}
        created = self._date(point.end + timedelta(seconds=12))
        elec_doc = {
            "_id": f"elec_{room.code.lower()}_{key}", "deviceId": "SIM_" + room.code, "recordedAt": self._date(point.end),
            "room": snapshot,
            "metrics": {"startKwh": point.elec_start, "endKwh": point.elec_end, "consumptionKwh": u.electricity_kwh,
                        "peakPowerW": u.peak_power_w, "avgPowerW": u.avg_power_w, "minVoltageV": u.min_voltage_v,
                        "avgVoltageV": u.avg_voltage_v, "maxCurrentA": u.max_current_a},
            "context": context,
            "aiLabel": {"status": "NORMAL", "riskScore": 0.0,
                        "note": "Tiêu thụ bình thường" if point.occupants else "Phòng trống - điện chờ mức thấp"},
            "createdAt": created, "_class": ELECTRICITY_CLASS}
        water_note = ("Lưu lượng nước sinh hoạt bình thường" if u.water_liters > 0
                      else "Không dùng nước trong giờ này" if point.occupants else "Phòng trống - Không phát sinh dùng nước")
        water_doc = {
            "_id": f"water_{room.code.lower()}_{key}", "deviceId": "SIM_" + room.code, "recordedAt": self._date(point.end),
            "room": snapshot,
            "metrics": {"startM3": point.water_start, "endM3": point.water_end, "consumptionM3": u.water_m3,
                        "consumptionLiters": u.water_liters, "activeMinutes": int(round(u.water_active_minutes)),
                        "avgFlowRateLpm": u.avg_flow_rate_lpm, "peakFlowRateLpm": u.peak_flow_rate_lpm},
            "context": context,
            "aiLabel": {"status": "NORMAL", "riskScore": 0.0, "note": water_note},
            "createdAt": created, "_class": WATER_CLASS}
        return elec_doc, water_doc

    def _telemetry_update(self, room: Room, point: HourPoint, telemetry_id: str) -> dict:
        u = point.usage
        return {
            "_id": telemetry_id, "occupantsCount": point.occupants, "activeSeconds": u.water_active_seconds,
            "electricity": {"startKwh": point.elec_start, "endKwh": point.elec_end, "consumptionKwh": u.electricity_kwh,
                            "peakPowerW": u.peak_power_w, "avgPowerW": u.avg_power_w, "minVoltageV": u.min_voltage_v,
                            "avgVoltageV": u.avg_voltage_v, "maxCurrentA": u.max_current_a},
            "water": {"startM3": point.water_start, "endM3": point.water_end, "consumptionM3": u.water_m3,
                      "consumptionLiters": u.water_liters, "activeMinutes": u.water_active_minutes,
                      "activeSeconds": u.water_active_seconds, "avgFlowRateLpm": u.avg_flow_rate_lpm,
                      "peakFlowRateLpm": u.peak_flow_rate_lpm},
            "updatedAt": self._date(Clock.NOW)}
