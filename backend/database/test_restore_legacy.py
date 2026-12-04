import importlib.util
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

spec = importlib.util.spec_from_file_location("restore_legacy", Path(__file__).with_name("restore-legacy.py"))
legacy = importlib.util.module_from_spec(spec)
spec.loader.exec_module(legacy)


class LegacyMigrationTest(unittest.TestCase):
    def plan(self, prefix="tihu_check_test_"):
        names = {table: prefix + table for table in legacy.TABLES}
        return legacy.migration_plan(prefix, names)

    def test_current_migrations_replay_in_numeric_order_with_isolated_foreign_keys_and_backfills(self):
        versions = [int(name.split("__")[0][1:]) for name, _ in self.plan()]
        expected = sorted(int(path.name.split("__")[0][1:]) for path in legacy.MIGRATIONS.glob("V*.sql"))
        self.assertEqual(versions, expected[1:])
        sql = "\n".join(statement for _, statement in self.plan())
        self.assertIn("REFERENCES `tihu_check_test_discussion_post`", sql)
        self.assertIn("CONSTRAINT `tihu_check_test_fk_discussion_comment_post`", sql)
        self.assertIn("UPDATE `tihu_check_test_message` SET `read_at`", sql)
        self.assertIn("INSERT IGNORE INTO `tihu_check_test_bottle_pick`", sql)
        self.assertIn("JOIN `tihu_check_test_bottle` b", sql)

    def test_unsupported_migration_cannot_target_existing_tables(self):
        for statement in (
            "DROP TABLE book;",
            "ALTER TABLE book RENAME TO live_table;",
            "CREATE INDEX new_idx ON unknown_table (id);",
            "UPDATE book AS b JOIN live_table AS l SET l.title = b.title;",
            "INSERT INTO book (title) SELECT title FROM live_table;",
        ):
            with self.subTest(statement=statement), tempfile.TemporaryDirectory() as tmp:
                directory = Path(tmp)
                (directory / "V1__base.sql").touch()
                (directory / "V2__change.sql").write_text(statement)
                with patch.object(legacy, "MIGRATIONS", directory), self.assertRaises(ValueError):
                    self.plan()


if __name__ == "__main__":
    unittest.main()
