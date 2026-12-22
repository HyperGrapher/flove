"""Unit tests for games.py. Run: python3 -m unittest discover -s tools/content"""
import copy
import unittest
from pathlib import Path
from unittest import mock

import build_content as bc
import games
from test_build_content import Env

DECK = """deck: little-things
type: know_me
premium: false
sort: 1
en: { title: "Little Things", description: "Everyday habits" }
prompts:
  - key: lt_saturday
    kind: choice
    depth: 1
    area: love_map
    tone: playful
    measure: preference
    guess_safe: true
    options:
      - { key: bed, icon: bed, en: "Still in bed" }
      - { key: out, en: "Out" }
    en: { self: "Your free Saturday?", guess: "{partner}'s free Saturday?" }
"""


class GamesTest(unittest.TestCase):
    def setUp(self):
        self.env = Env()
        self.addCleanup(self.env.close)
        self.write(DECK)
        (self.env.content / "games" / "option-icons.txt").write_text("# names\nbed\n")

    def write(self, text, folder="know-me", name="little-things"):
        path = self.env.content / "games" / folder
        path.mkdir(parents=True, exist_ok=True)
        (path / f"{name}.yaml").write_text(text, encoding="utf-8")

    def errors(self):
        decks, icons, errors = games.load(self.env.content)
        found, _ = games.validate(decks, icons, bc.read_manifest(self.env.content / bc.MANIFEST_NAME))
        return "\n".join(errors + found)

    def sql(self, name):
        return next(self.env.migrations.glob(f"*_{name}.sql")).read_text()

    def test_a_valid_deck_compiles_to_seed_calls(self):
        self.assertEqual(self.env.run()[0], 0)
        sql = self.sql("content_v1")
        self.assertIn("select private.seed_game_deck('little-things', 'know_me', false, 1, 'standard'", sql)
        self.assertIn('{"key": "bed", "label": "Still in bed", "icon": "bed"}', sql)
        self.assertIn("{partner}''s free Saturday?", sql)
        self.assertEqual(self.env.run(check=True)[0], 0)

    def test_only_changed_prompts_are_compiled_again(self):
        self.env.run()
        self.write(DECK.replace("Your free Saturday?", "Your perfect Saturday?"))
        self.assertEqual(self.env.run(check=True)[0], 1)
        self.assertEqual(self.env.run(timestamp="20260103000000")[0], 0)
        sql = self.sql("content_v2")
        self.assertIn("seed_game_prompt", sql)
        self.assertNotIn("seed_game_deck", sql)
        self.assertNotIn("public.questions", sql)

    def test_types_that_are_not_live_are_checked_but_not_compiled(self):
        self.write(DECK.replace("little-things", "future").replace("know_me", "same_page").replace("lt_", "mf_")
                   .replace("kind: choice", "kind: scale"), "same-page", "future")
        self.assertIn("same_page", str(games.load(self.env.content)[0]))
        self.assertIn("scale has no options", self.errors())
        good = DECK.split("prompts:")[0].replace("little-things", "future").replace("know_me", "same_page") + "prompts: []\n"
        self.write(good, "same-page", "future")
        with mock.patch.object(games, "GAME_TYPES_LIVE", {"know_me"}):
            self.assertEqual(self.env.run()[0], 0)
        self.assertNotIn("future", self.sql("content_v1"))

    def test_only_wishes_and_areas_have_an_icon_of_their_own(self):
        self.write(DECK.replace("kind: choice", "kind: choice\n    icon: bed"))
        self.assertIn("only wishes and check-up areas have an icon", self.errors())

    def test_published_prompts_keep_their_kind_options_and_existence(self):
        self.env.run()
        self.write(DECK.replace("key: out", "key: outside"))
        self.assertIn("option keys changed", self.errors())
        self.write(DECK.split("  - key")[0].replace("prompts:", "prompts: []"))
        self.assertIn("lt_saturday: was published before", self.errors())

    def test_each_rule_reports_its_problem(self):
        cases = {
            "guess_safe: true": ("guess_safe: false", "guess_safe: true"),
            "area: love_map": ("area: money", "area 'money'"),
            "depth: 1": ("depth: 4", "depth 4"),
            "icon: bed": ("icon: sofa", "not in option-icons.txt"),
            "type: know_me": ("type: deep_talk", "does not belong"),
            "Your free Saturday?": ("Your {name}?", "placeholder {name}"),
            '"Still in bed"': (f'"{"x" * 41}"', "max 40"),
            "key: out,": ("key: bed,", "same option key"),
            "kind: choice": ("kind: who", "is not used"),
            "tone: playful": ("tone: playful\n    de: { self: Hallo }", "English only"),
        }
        for old, (new, message) in cases.items():
            with self.subTest(old):
                self.assertIn(old, DECK)
                self.write(DECK.replace(old, new, 1))
                self.assertIn(message, self.errors())

    def test_the_repository_content_is_valid(self):
        root = Path(__file__).resolve().parents[2] / "content"
        decks, icons, errors = games.load(root)
        found, _ = games.validate(decks, icons)
        self.assertEqual(errors + found, [])
        self.assertEqual({d["type"] for d in games.live(decks)}, games.GAME_TYPES_LIVE)
        self.assertEqual(games.shape(decks[0]["prompts"][0]), games.shape(copy.deepcopy(decks[0]["prompts"][0])))


if __name__ == "__main__":
    unittest.main()
