#!/usr/bin/env python3
"""Restore or verify the bundled TiHu 1.0 snapshot using a local MySQL login path."""

import argparse
import hashlib
from pathlib import Path
import re
import subprocess
from uuid import uuid4

BACKEND = Path(__file__).resolve().parents[1]
DUMP = BACKEND.parents[1] / "TiHu 1.0" / "dist" / "tihu-database.sql"
MIGRATIONS = BACKEND / "src/main/resources/db/migration"
TABLES = (
    "user", "role", "user_role", "book", "tag", "book_tag", "rating", "comment",
    "comment_like", "collection", "book_list", "book_list_item", "follow", "message",
)
TABLE_NAME = r"`?([a-z_][a-z_0-9]*)`?"
DUMP_COMMAND = re.compile(
    rf"^(CREATE TABLE(?: IF NOT EXISTS)?|ALTER TABLE|INSERT(?: IGNORE)? INTO) {TABLE_NAME}(?=\s)"
)


def snapshot_sql(names):
    lines = []
    role_defaults = []
    in_table = False
    created = set()
    for line_number, line in enumerate(DUMP.read_text(encoding="utf-8").splitlines(), 1):
        stripped = line.strip()
        if in_table:
            lines.append(line)
            in_table = not stripped.endswith(";")
            continue
        if not stripped or stripped.startswith("--") or stripped in {
            "USE `java_3_14`;", "SET FOREIGN_KEY_CHECKS=0;", "SET FOREIGN_KEY_CHECKS=1;",
        }:
            continue
        match = DUMP_COMMAND.match(stripped)
        if not match or match[2] not in names:
            raise ValueError(f"Unexpected statement at snapshot line {line_number}.")
        statement, table = match.groups()
        if statement.startswith("CREATE TABLE"):
            if table in created:
                raise ValueError(f"Repeated table definition: {table}.")
            created.add(table)
            in_table = not stripped.endswith(";")
        elif not stripped.endswith(";"):
            raise ValueError(f"Incomplete statement at snapshot line {line_number}.")
        rewritten = f"{statement} `{names[table]}`{stripped[match.end():]}"
        if table == "role" and statement == "INSERT IGNORE INTO":
            # The snapshot also contains role rows with their original primary keys.
            role_defaults.append(rewritten)
        else:
            lines.append(rewritten)
    if in_table or created != set(TABLES):
        raise ValueError("Snapshot schema does not match the 14 TiHu 1.0 tables.")
    return "\n".join(lines + role_defaults)


def rewrite_tables(sql, clauses, names):
    pattern = re.compile(rf"(\b(?:{clauses})\s+){TABLE_NAME}(?![a-z_0-9])", re.IGNORECASE)
    return pattern.sub(
        lambda match: f"{match[1]}`{names[match[2]]}`" if match[2] in names else match[0],
        sql,
    )


def migration_plan(prefix, names):
    # Only these statement shapes are safe to replay in a populated database.
    # Validate the entire plan before executing any of it.
    ident = r"(?:`[a-z_][a-z_0-9]*`|[a-z_][a-z_0-9]*)"
    target = rf"(?P<target>{ident})(?![.a-z_0-9])"
    headers = {
        "create": rf"CREATE\s+TABLE\s+(?:IF\s+NOT\s+EXISTS\s+)?{target}\s*\(",
        "index": rf"CREATE\s+INDEX\s+{ident}\s+ON\s+{target}\s*\(",
        "alter": rf"ALTER\s+TABLE\s+{target}\s+",
        "update": rf"UPDATE\s+{target}\s+SET\s+{ident}\s*=\s*{ident}\s*$",
        "insert": rf"INSERT\s+(?:IGNORE\s+)?INTO\s+{target}\s*\([^()]+\)\s+SELECT\s+",
    }
    versions = {}
    for path in MIGRATIONS.glob("*.sql"):
        version = re.fullmatch(r"V([1-9][0-9]*)__.+\.sql", path.name)
        if not version or int(version[1]) in versions:
            raise ValueError(f"Unsupported or duplicated migration version: {path.name}")
        versions[int(version[1])] = path

    plan = []
    for version, path in sorted(versions.items()):
        if version == 1:
            continue
        contents = path.read_text(encoding="utf-8")
        sql = "\n".join(line for line in contents.splitlines() if not line.lstrip().startswith("--"))
        if any(marker in sql for marker in ("/*", "--", "#", "\\", '"')):
            raise ValueError(f"Unsupported SQL quoting, comment or client command in {path.name}")
        # Mask SQL string literals before recognizing statement and object boundaries.
        literals = []

        def mask(match):
            literals.append(match[0])
            return f"@{len(literals) - 1}@"

        if "@" in sql:
            raise ValueError(f"Unsupported variable or literal placeholder in {path.name}")
        masked = re.sub(r"'(?:''|[^'])*'", mask, sql)
        if "'" in masked or not masked.rstrip().endswith(";"):
            raise ValueError(f"Unterminated SQL in {path.name}")
        statements = []
        for statement in (item.strip() for item in masked.split(";") if item.strip()):
            for kind, pattern in headers.items():
                match = re.match(pattern, statement, re.IGNORECASE)
                if match:
                    break
            else:
                raise ValueError(f"Unsupported migration statement in {path.name}")
            table = match["target"].strip("`")
            if kind == "create":
                if table in names:
                    raise ValueError(f"Repeated table definition in {path.name}: {table}")
                names[table] = prefix + table
            if table not in names:
                raise ValueError(f"Unknown migration table in {path.name}: {table}")
            if kind == "alter":
                clauses = statement[match.end():].split(",")
                if not all(re.match(r"ADD\s+COLUMN\s+", clause.strip(), re.I) for clause in clauses):
                    raise ValueError(f"Unsupported ALTER TABLE clause in {path.name}")
            # Reject secondary targets that the statement-header rewrite cannot isolate.
            if re.search(r"\b(RENAME|EXCHANGE|DIRECTORY|TABLESPACE|OUTFILE|DUMPFILE|UNION)\b",
                         statement, re.I):
                raise ValueError(f"Unsupported secondary target in {path.name}")
            statement = (statement[:match.start("target")] + f"`{names[table]}`"
                         + statement[match.end("target"):])

            def reference(ref):
                clause, name = ref[1], ref[2].strip("`")
                if clause.upper() == "CONSTRAINT":
                    name = prefix + name
                elif name in names:
                    name = names[name]
                else:
                    raise ValueError(f"Unknown table reference in {path.name}: {name}")
                return f"{clause} `{name}`"

            statement = re.sub(rf"\b(FROM|JOIN|REFERENCES|CONSTRAINT)\s+({ident})", reference,
                               statement, flags=re.I)
            statements.append(re.sub(r"@(\d+)@", lambda m: literals[int(m[1])], statement) + ";")
        plan.append((path.name, "\n".join(statements)))
    if 1 not in versions or not plan:
        raise ValueError("Expected the V1 baseline and its subsequent migrations.")
    return plan


def fingerprint_query(query, names):
    # V5 adds columns to two legacy tables. Compare only the original columns,
    # ordered by primary key, including NULLs and embedded covers.
    checks = []
    for table in TABLES:
        name = names[table]
        columns = query(f"SHOW COLUMNS FROM `{name}`;").splitlines()
        column_names = [line.split("\t", 1)[0] for line in columns]
        fields = ", ".join(f"`{column}`" for column in column_names)
        if not fields:
            raise RuntimeError(f"Missing snapshot columns: {table}")
        checks.append(f"SELECT '{table}', SHA2(JSON_ARRAY({fields}), 256) FROM `{name}` ORDER BY id;")
    return "\n".join(checks)


def verify(query, names, plan):
    fingerprint = fingerprint_query(query, names)
    before = hashlib.sha256(query(fingerprint).encode()).digest()
    statements = (BACKEND / "database/check-legacy.sql").read_text(encoding="utf-8").split(";")
    print("Association checks (relation and count):")
    for audit in statements[2:4]:
        print(query(rewrite_tables(audit, "FROM|JOIN", names) + ";").strip())

    for filename, sql in plan:
        try:
            query(sql)
        except RuntimeError as error:
            raise RuntimeError(f"{filename}: {error}") from error
    if hashlib.sha256(query(fingerprint).encode()).digest() != before:
        raise RuntimeError("Migration changed the original snapshot data.")
    collections, messages = names["collection"], names["message"]
    invalid = query(f"""
        SELECT COUNT(*) FROM `{collections}`
        WHERE NOT (status <=> 'WANT') OR NOT (update_time <=> create_time);
        SELECT COUNT(*) FROM `{messages}` WHERE NOT (read_at <=> create_time);
    """).splitlines()
    if invalid != ["0", "0"]:
        raise RuntimeError("Legacy reading status or message backfill failed.")

    books = names["book"]
    links = names["book_tag"]
    tags = names["tag"]
    result = query(f"""
        SELECT COUNT(*), COUNT(CASE WHEN is_deleted = 0 THEN 1 END),
               COUNT(CASE WHEN cover LIKE 'data:image/%' THEN 1 END)
        FROM `{books}`;
        SELECT COUNT(*)
        FROM `{books}` b
        WHERE b.is_deleted = 0 AND (
            SELECT COUNT(DISTINCT t.id)
            FROM `{links}` bt JOIN `{tags}` t ON t.id = bt.tag_id
            WHERE bt.book_id = b.id
        ) >= 2;
    """).strip().splitlines()
    if not all(int(value) > 0 for line in result for value in line.split("\t")):
        raise RuntimeError("Expected legacy catalog data and tagged books were missing.")
    print("Books (total, active, embedded covers):", result[0])
    print("Active books with multiple tags:", result[1])
    collection = names["collection"]
    favorite_totals = query(f"""
        SELECT COUNT(*), COUNT(CASE WHEN EXISTS (
            SELECT 1 FROM `{books}` b WHERE b.id = c.book_id AND b.is_deleted = 0
        ) THEN 1 END)
        FROM `{collection}` c;
    """).strip().split("\t")
    if not 0 < int(favorite_totals[1]) <= int(favorite_totals[0]):
        raise RuntimeError("Unexpected favorites count.")
    print("Favorites (total, visible before pagination):", "\t".join(favorite_totals))
    print(f"{len(plan)} migrations passed through {plan[-1][0]}. Original rows of all 14 tables matched.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--database", required=True, help="Existing local MySQL database")
    parser.add_argument("--login-path", default="tihu-dev")
    parser.add_argument("--mysql", default="/usr/local/mysql/bin/mysql")
    parser.add_argument("--restore", action="store_true", help="Publish the snapshot to an empty database")
    args = parser.parse_args()

    command = [
        args.mysql, "--no-defaults", f"--login-path={args.login_path}", "--protocol=tcp",
        "--host=127.0.0.1", "--port=3306", "--connect-timeout=3",
        f"--database={args.database}", "--batch", "--binary-mode", "--skip-column-names",
    ]

    def query(sql):
        result = subprocess.run(command, input=sql, capture_output=True, text=True, encoding="utf-8")
        if result.returncode:
            # An import error may quote a row, so do not print MySQL's raw error text.
            code = re.search(r"ERROR \d+(?: \([A-Z0-9]+\))?(?: at line \d+)?", result.stderr)
            raise RuntimeError(code[0] if code else "MySQL command failed.")
        return result.stdout

    if args.restore and query("SHOW FULL TABLES;").strip():
        parser.error("--restore requires an empty database.")
    prefix = f"tihu_check_{uuid4().hex[:12]}_"
    names = {table: prefix + table for table in TABLES}
    plan = [] if args.restore else migration_plan(prefix, names)
    if set(names.values()).intersection(query("SHOW FULL TABLES;").split()):
        raise RuntimeError("Staging table name already in use.")
    sql = snapshot_sql({table: names[table] for table in TABLES})
    try:
        query(sql)
        if args.restore:
            moves = ", ".join(f"`{names[table]}` TO `{table}`" for table in TABLES)
            query(f"RENAME TABLE {moves};")
            print("Restored 14 tables. Start TiHu with TIHU_BASELINE_EXISTING_SCHEMA=true for the first migration.")
        else:
            verify(query, names, plan)
    finally:
        targets = ", ".join(f"`{name}`" for name in names.values())
        query(f"SET FOREIGN_KEY_CHECKS=0; DROP TABLE IF EXISTS {targets};")


if __name__ == "__main__":
    try:
        main()
    except (OSError, RuntimeError, ValueError) as error:
        raise SystemExit(f"Legacy database check failed: {error}") from None
