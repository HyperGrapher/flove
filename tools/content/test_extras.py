"""Unit tests for extras.py. Run: python3 -m unittest discover -s tools/content"""
import copy
import shutil
import unittest
from pathlib import Path

import build_content as bc
import extras
import games
from test_build_content import Env

CONTENT = Path(__file__).resolve().parents[2] / "content"


class ExtrasTest(unittest.TestCase):
    def setUp(self):
        self.docs, self.ideas, errors = extras.load(CONTENT)
        self.assertEqual([], errors)
        _, self.icons, _ = games.load(CONTENT)

    def errors(self, docs=None, ideas=None, manifest=None):
        return "\n".join(extras.validate(docs or self.docs, ideas or self.ideas, self.icons, manifest or {}))

    def test_the_real_content_is_valid(self):
        self.assertEqual("", self.errors())
        self.assertEqual(120, len(self.ideas))

    def test_ideas_work_apart_and_most_are_free_to_us(self):
        self.assertGreaterEqual(sum("apart" in i["tags"] for i in self.ideas), 50)
        self.assertEqual(40, sum(i["premium"] for i in self.ideas))

    def test_bad_ideas_are_named(self):
        ideas = copy.deepcopy(self.ideas[:3])
        ideas[0]["tags"] = ["free", "cheap"]
        ideas[1]["icon"] = "nope"
        ideas[2]["en"]["title"] = ideas[1]["en"]["title"].upper()
        found = self.errors(ideas=ideas)
        for text in ("unknown tag ['cheap']", "needs the tag apart or together", "icon 'nope'", "same title as"):
            self.assertIn(text, found)

    def test_a_published_key_stays(self):
        manifest = {"date_ideas": {"gone": "x"}, "extras": {"cup": {"hash": "x", "keys": ["old_way"]}}}
        found = self.errors(manifest=manifest)
        self.assertIn("date-ideas.yaml: gone was published", found)
        self.assertIn("cup.yaml: old_way was published", found)

    def test_documents_have_their_size_and_placeholders(self):
        docs = copy.deepcopy(self.docs)
        docs["cup"]["ways"].pop()
        docs["checkin"]["questions"][0]["kind"] = "slider"
        docs["repair"]["steps"][0]["en"]["words"] = "Hi {name}"
        found = self.errors(docs=docs)
        self.assertIn("cup.yaml: 6 entries, expected 7", found)
        self.assertIn("kind must be hearts or text", found)
        self.assertIn("unknown placeholder {name}", found)

    def test_builds_once_and_only_what_changed(self):
        env = Env()
        self.addCleanup(env.close)
        for name in (*extras.DOCS.values(), extras.IDEAS_FILE):
            shutil.copy(CONTENT / name, env.content / name)
        (env.content / "games").mkdir(exist_ok=True)
        shutil.copy(CONTENT / "games" / "option-icons.txt", env.content / "games" / "option-icons.txt")
        self.assertEqual(0, bc.run(env.content, env.migrations, False))
        first = next(env.migrations.glob("*_content_v1.sql")).read_text()
        self.assertEqual(120, first.count("private.seed_date_idea("))
        self.assertEqual(3, first.count("private.seed_explore_content("))
        self.assertEqual(0, bc.run(env.content, env.migrations, True))
        path = env.content / extras.IDEAS_FILE
        path.write_text(path.read_text().replace("Movie night in sync", "Film night in sync"))
        self.assertEqual(0, bc.run(env.content, env.migrations, False))
        second = next(env.migrations.glob("*_content_v2.sql")).read_text()
        self.assertEqual(1, second.count("select private.seed_"))


if __name__ == "__main__":
    unittest.main()
