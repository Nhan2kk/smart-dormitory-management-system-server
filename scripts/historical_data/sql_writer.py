"""Gom các dòng dữ liệu theo bảng rồi xuất một migration idempotent (một khối DO, chạy trọn hoặc không chạy)."""
from __future__ import annotations

from dataclasses import dataclass
from datetime import date, datetime
from decimal import Decimal
from pathlib import Path
from typing import Any, Iterable


@dataclass(frozen=True)
class RawSql:
    """Giá trị chèn nguyên văn (biến PL/pgSQL, biểu thức)."""

    text: str


class SqlLiteral:
    """Đổi giá trị Python sang literal SQL PostgreSQL."""

    @staticmethod
    def of(value: Any) -> str:
        if value is None:
            return "NULL"
        if isinstance(value, RawSql):
            return value.text
        if isinstance(value, bool):
            return "true" if value else "false"
        if isinstance(value, (int, Decimal)):
            return str(value)
        if isinstance(value, float):
            return repr(value)
        if isinstance(value, datetime):
            return "'" + value.isoformat() + "'::timestamptz"
        if isinstance(value, date):
            return "'" + value.isoformat() + "'::date"
        return "'" + str(value).replace("'", "''") + "'"


class TableRows:
    """Các dòng của một bảng, giữ thứ tự chèn và danh sách cột cố định."""

    def __init__(self, table: str, columns: list[str]):
        self.table = table
        self.columns = columns
        self.rows: list[dict[str, Any]] = []

    def add(self, **values: Any) -> dict[str, Any]:
        unknown = set(values) - set(self.columns)
        if unknown:
            raise ValueError(f"{self.table}: cột không khai báo {sorted(unknown)}")
        self.rows.append(values)
        return values

    def statements(self, batch: int = 150) -> Iterable[str]:
        cols = ", ".join(self.columns)
        for start in range(0, len(self.rows), batch):
            chunk = self.rows[start:start + batch]
            values = ",\n    ".join(
                "(" + ", ".join(SqlLiteral.of(row.get(col)) for col in self.columns) + ")" for row in chunk)
            yield f"  INSERT INTO {self.table} ({cols}) VALUES\n    {values};"


class MigrationWriter:
    """Tạo nội dung file migration: kiểm tra điều kiện trước, chèn theo thứ tự khóa ngoại, cập nhật trạng thái hiện tại."""

    def __init__(self, marker_code: str):
        self.marker_code = marker_code
        self.tables: dict[str, TableRows] = {}
        self.order: list[str] = []
        self.updates: list[str] = []
        self.guards: list[tuple[str, str]] = []
        self.header_lines: list[str] = []

    def table(self, name: str, columns: list[str]) -> TableRows:
        if name not in self.tables:
            self.tables[name] = TableRows(name, columns)
            self.order.append(name)
        return self.tables[name]

    def guard(self, condition_sql: str, message: str) -> None:
        """Nếu điều kiện đúng thì bỏ qua toàn bộ migration (ghi NOTICE, không lỗi để server vẫn khởi động)."""
        self.guards.append((condition_sql, message))

    def update(self, statement: str) -> None:
        self.updates.append("  " + statement.strip().rstrip(";") + ";")

    def render(self, insert_order: list[str]) -> str:
        missing = [t for t in self.order if t not in insert_order]
        if missing:
            raise ValueError(f"Thiếu thứ tự chèn cho bảng: {missing}")
        out: list[str] = []
        out.append("-- @statement-separator: EOF")
        out.extend("-- " + line if line else "--" for line in self.header_lines)
        out.append("DO $historical_seed$")
        out.append("DECLARE")
        out.append("  seed_password_hash varchar(100);")
        out.append("BEGIN")
        out.append(f"  IF EXISTS (SELECT 1 FROM registration_campaigns WHERE code = {SqlLiteral.of(self.marker_code)}) THEN")
        out.append("    RAISE NOTICE 'Dữ liệu lịch sử đã có, bỏ qua';")
        out.append("    RETURN;")
        out.append("  END IF;")
        for condition, message in self.guards:
            out.append(f"  IF {condition} THEN")
            out.append(f"    RAISE NOTICE {SqlLiteral.of('Bỏ qua dữ liệu lịch sử: ' + message)};")
            out.append("    RETURN;")
            out.append("  END IF;")
        out.append("  BEGIN")
        out.append("  SELECT password_hash INTO seed_password_hash FROM users WHERE role = 'STUDENT' AND password_hash IS NOT NULL")
        out.append("    ORDER BY created_at LIMIT 1;")
        out.append("  IF seed_password_hash IS NULL THEN")
        out.append("    RAISE NOTICE 'Bỏ qua dữ liệu lịch sử: chưa có tài khoản sinh viên mẫu để lấy mật khẩu';")
        out.append("    RETURN;")
        out.append("  END IF;")
        for name in insert_order:
            rows = self.tables.get(name)
            if not rows or not rows.rows:
                continue
            out.append(f"  -- {name}: {len(rows.rows)} dòng")
            out.extend(rows.statements())
        if self.updates:
            out.append("  -- Trạng thái hiện tại của giường và tài khoản điện nước phòng")
            out.extend(self.updates)
        out.append("  RAISE NOTICE 'Đã chèn dữ liệu lịch sử các đợt đăng ký';")
        out.append("  EXCEPTION WHEN OTHERS THEN")
        out.append("    -- Lỗi bất kỳ: hoàn tác toàn bộ phần chèn, chỉ cảnh báo để server vẫn khởi động.")
        out.append("    RAISE WARNING 'Không chèn được dữ liệu lịch sử: % (%)', SQLERRM, SQLSTATE;")
        out.append("  END;")
        out.append("END")
        out.append("$historical_seed$;")
        return "\n".join(out) + "\n"

    def write(self, path: Path, insert_order: list[str]) -> None:
        path.write_text(self.render(insert_order), encoding="utf-8", newline="\n")

    def counts(self) -> dict[str, int]:
        return {name: len(self.tables[name].rows) for name in self.order}
