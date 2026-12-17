"""Unit tests for build_content.py. Run: python3 -m unittest discover -s tools/content"""
import contextlib
import io
import json
import tempfile
import unittest
from pathlib import Path

import build_content as bc

CATEGORIES = """categories:
  - {slug: light-everyday, sort: 1, premium: false, en: {name: Everyday}, de: {name: Alltag}}
  - {slug: deep-talks, sort: 2, premium: true, en: {name: Deep talks}, de: {name: Tiefe Gespräche}}
"""

PACK = """category: light-everyday
premium: false
questions:
  - key: breakfast
    kind: guess
    depth: 1
    en: {prompt: "What would {partner} eat?", options: ["Eggs", "Pancakes"]}
    de: {prompt: "Was würde {partner} essen?", options: ["Eier", "Pfannkuchen"]}
  - key: sunday
    kind: write
    depth: 2
    en: {prompt: "Describe your Sunday."}
    de: {prompt: "Beschreib deinen Sonntag."}
"""


class Env:
    def __init__(self, pack=PACK, categories=CATEGORIES):
        self.tmp = tempfile.TemporaryDirectory()
        root = Path(self.tmp.name)
        self.content = root / "content"
        self.migrations = root / "migrations"
        (self.content / "questions").mkdir(parents=True)
        self.migrations.mkdir()
        (self.migrations / "20260101000000_init.sql").write_text("select 1;")
        (self.content / "questions" / "categories.yaml").write_text(categories, encoding="utf-8")
        self.pack("light-everyday", pack)

    def pack(self, name, text):
        (self.content / "questions" / f"{name}.yaml").write_text(text, encoding="utf-8")

    def run(self, check=False, timestamp="20260102000000"):
        err = io.StringIO()
        with contextlib.redirect_stderr(err), contextlib.redirect_stdout(io.StringIO()):
            code = bc.run(self.content, self.migrations, check, timestamp)
        return code, err.getvalue()

    def errors(self):
        cats, qs, errs = bc.load(self.content)
        return errs + bc.validate(cats, qs, bc.read_manifest(self.content / bc.MANIFEST_NAME))

    def close(self):
        self.tmp.cleanup()


class ValidationTest(unittest.TestCase):
    def setUp(self):
        self.env = Env()
        self.addCleanup(self.env.close)

    def broken(self, old, new):
        self.env.pack("light-everyday", PACK.replace(old, new))
        return "\n".join(self.env.errors())

    def test_valid_content_has_no_errors(self):
        self.assertEqual([], self.env.errors())

    def test_unknown_kind(self):
        self.assertIn("kind must be", self.broken("kind: write", "kind: poll"))

    def test_depth_out_of_range(self):
        self.assertIn("depth must be", self.broken("depth: 2", "depth: 4"))

    def test_missing_german_text(self):
        self.assertIn("missing de.prompt", self.broken('    de: {prompt: "Beschreib deinen Sonntag."}\n', ""))

    def test_options_required_for_guess(self):
        self.assertIn("needs 2 to 4", self.broken('options: ["Eggs", "Pancakes"]', 'options: ["Eggs"]'))

    def test_write_has_no_options(self):
        self.assertIn("has no options", self.broken('{prompt: "Describe your Sunday."}',
                                                    '{prompt: "Describe your Sunday.", options: ["a", "b"]}'))

    def test_option_count_must_match_between_languages(self):
        self.assertIn("different number of options",
                      self.broken('options: ["Eier", "Pfannkuchen"]', 'options: ["Eier", "Pfannkuchen", "Brot"]'))

    def test_placeholders_must_match(self):
        self.assertIn("different placeholders", self.broken("Was würde {partner} essen?", "Was würde sie essen?"))

    def test_only_partner_placeholder(self):
        self.assertIn("only {partner}", self.broken("What would {partner} eat?", "What would {name} eat?"))

    def test_prompt_length_limit(self):
        self.assertIn("characters (max 160)", self.broken("Describe your Sunday.", "x" * 161))

    def test_option_length_limit(self):
        self.assertIn("longer than 40", self.broken('"Eggs"', '"' + "e" * 41 + '"'))

    def test_duplicate_key_across_files(self):
        self.env.pack("extra", PACK.replace("light-everyday", "deep-talks").replace("false", "true"))
        errs = "\n".join(self.env.errors())
        self.assertIn("key also used in", errs)

    def test_pack_premium_must_match_category(self):
        self.assertIn("differs from its category", self.broken("premium: false", "premium: true"))

    def test_unknown_category(self):
        self.assertIn("not in categories.yaml", self.broken("category: light-everyday", "category: nowhere"))

    def test_bad_key(self):
        self.assertIn("bad key", self.broken("key: sunday", "key: Sunday!"))

    def test_inactive_item_skips_text_checks(self):
        pack = PACK.replace('    en: {prompt: "Describe your Sunday."}\n    de: {prompt: "Beschreib deinen Sonntag."}\n',
                            "    active: false\n")
        self.env.pack("light-everyday", pack)
        self.assertEqual([], self.env.errors())

    def test_deleting_a_published_key_is_refused(self):
        self.assertEqual(0, self.env.run()[0])
        self.env.pack("light-everyday", PACK.split("  - key: sunday")[0])
        self.assertIn("set `active: false`", "\n".join(self.env.errors()))


class PipelineTest(unittest.TestCase):
    def setUp(self):
        self.env = Env()
        self.addCleanup(self.env.close)

    def migration(self):
        return sorted(self.env.migrations.glob("*_content_v*.sql"))

    def test_check_fails_before_the_first_build(self):
        code, err = self.env.run(check=True)
        self.assertEqual(1, code)
        self.assertIn("changed since the last generated migration", err)

    def test_build_writes_one_migration_and_a_manifest(self):
        self.assertEqual(0, self.env.run()[0])
        self.assertEqual(["20260102000000_content_v1.sql"], [p.name for p in self.migration()])
        manifest = json.loads((self.env.content / bc.MANIFEST_NAME).read_text())
        self.assertEqual(1, manifest["version"])
        self.assertEqual({"breakfast", "sunday"}, set(manifest["questions"]))
        self.assertEqual(0, self.env.run(check=True)[0])

    def test_second_build_without_changes_writes_nothing(self):
        self.env.run()
        self.assertEqual(0, self.env.run(timestamp="20260103000000")[0])
        self.assertEqual(1, len(self.migration()))

    def test_changed_item_only_goes_into_the_next_migration(self):
        self.env.run()
        self.env.pack("light-everyday", PACK.replace("Describe your Sunday.", "Describe your perfect Sunday."))
        self.assertEqual(1, self.env.run(check=True)[0])
        self.assertEqual(0, self.env.run(timestamp="20260103000000")[0])
        second = self.migration()[1].read_text(encoding="utf-8")
        self.assertIn("'sunday'", second)
        self.assertNotIn("'breakfast'", second)
        self.assertIn("content v2", second)

    def test_sql_is_idempotent_upserts_with_escaped_quotes(self):
        self.env.pack("light-everyday", PACK.replace("Describe your Sunday.", "It's Sunday."))
        self.env.run()
        sql = self.migration()[0].read_text(encoding="utf-8")
        self.assertIn("on conflict (key) do update", sql)
        self.assertIn("on conflict (question_id, locale) do update", sql)
        self.assertIn("It''s Sunday.", sql)
        self.assertIn("null::text[]", sql)
        self.assertIn("array['Eggs', 'Pancakes']::text[]", sql)

    def test_output_is_deterministic(self):
        self.env.run()
        first = self.migration()[0].read_text(encoding="utf-8")
        other = Env()
        self.addCleanup(other.close)
        other.run()
        self.assertEqual(first, other.migration_text() if hasattr(other, "migration_text") else
                         next(other.migrations.glob("*_content_v1.sql")).read_text(encoding="utf-8"))

    def test_editing_a_generated_migration_is_caught(self):
        self.env.run()
        path = self.migration()[0]
        path.write_text(path.read_text() + "\n-- hand edit\n")
        code, err = self.env.run(check=True)
        self.assertEqual(1, code)
        self.assertIn("edited after it was generated", err)

    def test_timestamp_is_after_the_latest_migration(self):
        (self.env.migrations / "29990101000000_later.sql").write_text("select 1;")
        self.env.run(timestamp=None)
        names = [p.name for p in self.migration()]
        self.assertTrue(names[0] > "29990101000000")


class RepositoryContentTest(unittest.TestCase):
    """The real content/ folder must be valid and match its committed migrations."""

    def test_repository_content_is_valid(self):
        cats, qs, errs = bc.load(bc.ROOT / "content")
        errs += bc.validate(cats, qs, bc.read_manifest(bc.ROOT / "content" / bc.MANIFEST_NAME))
        self.assertEqual([], errs)

    def test_every_free_depth_and_kind_exists(self):
        _, qs, _ = bc.load(bc.ROOT / "content")
        free = [q for q in qs if not q["_premium"] and q.get("active", True)]
        for kind in bc.KINDS:
            for depth in (1, 2, 3):
                self.assertTrue([q for q in free if q["kind"] == kind and q["depth"] == depth],
                                f"no free {kind} question at depth {depth}")

    def test_targets(self):
        _, qs, _ = bc.load(bc.ROOT / "content")
        active = [q for q in qs if q.get("active", True)]
        self.assertGreaterEqual(len([q for q in active if not q["_premium"]]), 400)
        self.assertGreaterEqual(len([q for q in active if q["_premium"]]), 200)


if __name__ == "__main__":
    unittest.main()
