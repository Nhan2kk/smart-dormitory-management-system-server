"""Export the chosen 21 tables to the ignored seed_current.sql, using additive INSERTs only.

Reads the configured database without modifying it. Requires PostgreSQL pg_dump/psql on PATH,
or the standard PostgreSQL 18 installation on Windows. Never prints credentials or row values.
"""
from __future__ import annotations

import argparse
from collections import Counter
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
from urllib.parse import urlparse

ROOT = Path(__file__).resolve().parents[1]
TABLES = (
    "regulation_categories", "regulation_documents", "chat_ai_configurations",
    "chat_ai_data_sources", "chat_ai_quick_questions", "attachments", "iot_devices",
    "buildings", "floors", "rooms", "beds", "assets", "users", "students",
    "student_emergency_contacts", "employees", "password_reset_requests",
    "role_permissions", "permission_configurations", "user_permissions",
    "user_permission_configurations",
)


def statements(text: str):
    """Split SQL without splitting semicolons inside strings, identifiers or dollar quotes."""
    result: list[str] = []
    i = 0
    quote = None
    dollar = None
    escape_string = False
    while i < len(text):
        if dollar:
            if text.startswith(dollar, i):
                result.append(dollar)
                i += len(dollar)
                dollar = None
            else:
                result.append(text[i])
                i += 1
            continue
        c = text[i]
        if quote:
            result.append(c)
            i += 1
            if c == "\\" and escape_string and i < len(text):
                result.append(text[i])
                i += 1
            elif c == quote:
                if i < len(text) and text[i] == quote:
                    result.append(text[i])
                    i += 1
                else:
                    quote = None
            continue
        if text.startswith("--", i):
            end = text.find("\n", i)
            i = len(text) if end < 0 else end + 1
            result.append("\n")
        elif text.startswith("/*", i):
            end = text.find("*/", i + 2)
            if end < 0:
                raise ValueError("Unterminated SQL comment")
            i = end + 2
            result.append(" ")
        elif c in "'\"":
            quote = c
            escape_string = c == "'" and i > 0 and text[i - 1] in "eE"
            result.append(c)
            i += 1
        elif c == "$" and (match := re.match(r"\$(?:[A-Za-z_][A-Za-z_0-9]*)?\$", text[i:])):
            dollar = match.group()
            result.append(dollar)
            i += len(dollar)
        elif c == ";":
            result.append(c)
            yield "".join(result).strip()
            result = []
            i += 1
        elif c == "\\" and (i == 0 or text[i - 1] == "\n"):
            # pg_dump client directives such as \restrict are not Spring SQL statements.
            end = text.find("\n", i)
            i = len(text) if end < 0 else end + 1
        else:
            result.append(c)
            i += 1
    if quote or dollar:
        raise ValueError("Unterminated SQL literal")
    if "".join(result).strip():
        yield "".join(result).strip()


def configuration() -> dict[str, str]:
    values = {}
    for line in (ROOT / ".env").read_text(encoding="utf-8-sig").splitlines():
        line = line.strip()
        if line and not line.startswith("#") and "=" in line:
            key, value = line.split("=", 1)
            values[key.strip()] = value.strip().strip("\"'")
    return values


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", choices=("configured", "rehearsal"), default="configured")
    parser.add_argument("--port", type=int, default=15483)
    args = parser.parse_args()
    env = os.environ.copy()
    secrets = []
    if args.source == "rehearsal":
        env.update(PGHOST="127.0.0.1", PGPORT=str(args.port), PGDATABASE="mapping_deploy_rehearsal",
                   PGUSER="mapping_test", PGPASSWORD="mapping-test-only", PGSSLMODE="disable")
    else:
        cfg = configuration()
        url = urlparse(cfg["DB_URL"].removeprefix("jdbc:"))
        env.update(PGHOST=url.hostname, PGPORT=str(url.port or 5432), PGDATABASE=url.path.lstrip("/"),
                   PGUSER=cfg["DB_USERNAME"], PGPASSWORD=cfg["DB_PASSWORD"], PGSSLMODE="require")
        secrets = [cfg["DB_URL"], cfg["DB_USERNAME"], cfg["DB_PASSWORD"]]
    env.update(PGCONNECT_TIMEOUT="15", PGCLIENTENCODING="UTF8")

    def run(binary: str, arguments: list[str], stdin=None):
        executable = shutil.which(binary) or str(Path("C:/Program Files/PostgreSQL/18/bin") / (binary + ".exe"))
        result = subprocess.run([executable, *arguments], env=env, input=stdin, encoding="utf-8",
                                text=True, capture_output=True, timeout=60)
        if result.returncode:
            error = result.stderr
            for secret in secrets:
                error = error.replace(secret, "[redacted]")
            raise RuntimeError(binary + " failed: " + error[:1200])
        return result.stdout

    counts_query = " UNION ALL ".join(
        f"SELECT '{table}' AS table_name,count(*) AS rows FROM public.{table}" for table in TABLES)
    counts = json.loads(run("psql", ["-X", "-w", "-v", "ON_ERROR_STOP=1", "-A", "-t", "-f", "-"],
                            "SELECT json_object_agg(table_name,rows) FROM (" + counts_query + ") x;"))
    raw = run("pg_dump", ["--data-only", "--no-owner", "--no-acl", "--column-inserts", "--rows-per-insert=1",
                          "--on-conflict-do-nothing", *["--table=public." + table for table in TABLES]])
    inserts = []
    exported = Counter()
    for statement in statements(raw):
        if not re.match(r"INSERT\s+INTO\b", statement, re.I):
            continue
        match = re.match(r'INSERT\s+INTO\s+public\."?([a-z_]+)"?\s*\(', statement, re.I)
        if not match or match[1] not in TABLES or not re.search(r"ON\s+CONFLICT\s+DO\s+NOTHING\s*;\s*$", statement, re.I):
            raise ValueError("Unexpected INSERT in the selected-table dump")
        exported[match[1]] += 1
        inserts.append(statement)
    if any(exported[table] != counts[table] for table in TABLES):
        raise RuntimeError("Selected data changed during export; retry from a stable snapshot")
    output = ROOT / "src/main/resources/database/seed_current.sql"
    header = ("-- PRIVATE DATA: selected 21-table seed; never commit this file.\n"
              "-- Generated by scripts/Refresh-CurrentSeed.py against the latest entity schema.\n"
              "-- INSERT ON CONFLICT DO NOTHING only: no UPDATE/DELETE/reset of existing data.\n"
              "-- Empty selected tables deliberately have zero inserts.\n"
              "-- Selected tables: " + ", ".join(TABLES) + "\n\n")
    output.write_text(header + "\n\n".join(inserts) + "\n", encoding="utf-8", newline="\n")
    (ROOT / "target").mkdir(exist_ok=True)
    (ROOT / "target/current-seed-counts.json").write_text(json.dumps(counts, indent=2, sort_keys=True), encoding="utf-8")
    print(json.dumps({"selected_tables": len(TABLES), "nonempty_tables": len(exported),
                      "insert_rows": len(inserts), "output": str(output)}, ensure_ascii=False))


if __name__ == "__main__":
    main()
