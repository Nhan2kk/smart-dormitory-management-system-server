"""Sinh dữ liệu lịch sử các đợt đăng ký KTX: migration Postgres + chỉ số điện nước theo giờ cho MongoDB.

Cách dùng (từ thư mục smart-dormitory-management-system-server):
    python scripts/historical_data/main.py
    python scripts/historical_data/main.py --cache-dir <thư mục>   # dùng/lưu ảnh chụp DB để sinh lại y hệt

Kết quả:
  - src/main/resources/database/migrations/2026_11_28_historical_campaign_data.sql (Postgres, tự chạy khi khởi động)
  - <workspace>/tmp/historical-mongo/*.json (lịch sử theo ngày + ghi lại theo giờ cho phòng đang ở; nhập bằng mongoimport)
"""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from residency import RowFactory  # noqa: E402
from simulator import HistorySimulator  # noqa: E402
from snapshot import SnapshotReader  # noqa: E402
from telemetry import ConsumptionProfile, MongoStateReader  # noqa: E402

SERVER_ROOT = Path(__file__).resolve().parents[2]
WORKSPACE_ROOT = SERVER_ROOT.parent
OUTPUT = SERVER_ROOT / "src/main/resources/database/migrations/2026_11_28_historical_campaign_data.sql"
MONGO_OUTPUT = WORKSPACE_ROOT / "tmp/historical-mongo"


class HistoricalDataCommand:
    """Đọc ảnh chụp Postgres + MongoDB (chỉ đọc), chạy mô phỏng, ghi migration và các file nhập MongoDB."""

    def __init__(self, args: argparse.Namespace):
        self.args = args

    def run(self) -> None:
        cache_dir = Path(self.args.cache_dir) if self.args.cache_dir else None
        if cache_dir:
            cache_dir.mkdir(parents=True, exist_ok=True)
        reader = SnapshotReader(SERVER_ROOT)
        pg_cache = cache_dir / "postgres.json" if cache_dir else None
        if pg_cache and pg_cache.exists():
            facility = reader.load_cached(pg_cache)
        elif pg_cache:
            facility = reader.save_cache(pg_cache)
        else:
            facility = reader.read()
        mongo_state = MongoStateReader(WORKSPACE_ROOT / "smart-dormitory-management-system-iot").read(
            cache_dir / "mongo.json" if cache_dir else None)
        simulator = HistorySimulator(facility, ConsumptionProfile(WORKSPACE_ROOT), mongo_state)
        simulator.run()
        output = Path(self.args.output)
        simulator.writer.write(output, RowFactory.INSERT_ORDER)
        mongo_counts = simulator.telemetry.write(Path(self.args.mongo_output))
        summary = simulator.summary()
        summary["mongo"] = mongo_counts
        print(json.dumps(summary, ensure_ascii=False, indent=2))
        print(f"Đã ghi {output} ({output.stat().st_size / 1024:.0f} KB) và {self.args.mongo_output}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--cache-dir", help="thư mục ảnh chụp DB (có thì đọc, chưa có thì tạo)")
    parser.add_argument("--output", default=str(OUTPUT))
    parser.add_argument("--mongo-output", default=str(MONGO_OUTPUT))
    HistoricalDataCommand(parser.parse_args()).run()
