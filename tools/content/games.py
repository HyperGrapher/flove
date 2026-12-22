"""Explore's games: loads and checks content/games/ and compiles changed decks and prompts into calls of
private.seed_game_deck and private.seed_game_prompt. Format and rules: docs/design/12-content.md section 3."""
from __future__ import annotations

import hashlib
import json
import re
from collections import Counter
from pathlib import Path

import yaml

FOLDERS = {
    "know-me": "know_me", "this-or-that": "this_or_that", "most-likely": "most_likely", "deep-talk": "deep_talk",
    "same-page": "same_page", "wish-list": "wish_list", "grow-together": "grow_together",
}
# Only these types are compiled; a type left out is checked and waits for its milestone.
GAME_TYPES_LIVE = set(FOLDERS.values())
KINDS = {
    "know_me": {"choice", "scale"}, "this_or_that": {"choice"}, "most_likely": {"who"}, "deep_talk": {"text"},
    "same_page": {"scale", "rank"}, "wish_list": {"consent"}, "grow_together": {"area_rating", "choice", "rank", "text"},
}
ROUND_SIZE = {"know_me": 8, "this_or_that": 12, "most_likely": 10, "deep_talk": 6, "same_page": 8, "wish_list": 12,
              "grow_together": 8}
AREAS = {"love_map", "fondness", "support", "communication", "conflict_repair", "fun_play", "novelty", "affection", "trust",
         "shared_dreams", "everyday_life", "family_friends", "distance"}
TONES = {"playful", "warm", "reflective", "growth"}
MEASURES = {"preference", "perception", "satisfaction", "wish"}
SENSITIVITIES = {"normal", "sensitive", "consent"}
STAGES = {"new", "long_distance", "living_together", "kids"}
DECK_FIELDS = {"deck", "type", "premium", "sort", "flow", "art", "stage", "active", "en", "prompts"}
PROMPT_FIELDS = {"key", "kind", "depth", "area", "area2", "tone", "measure", "guess_safe", "sensitivity", "stage", "ai",
                 "special", "options", "en", "active", "icon"}
TEXT_FIELDS = {"self", "guess", "hint", "low", "high"}
OPTION_FIELDS = {"key", "en", "icon"}
DECK_RE = re.compile(r"^[a-z0-9-]{1,60}$")
KEY_RE = re.compile(r"^[a-z0-9_]{1,60}$")
PLACEHOLDER_RE = re.compile(r"\{[^{}]*\}")


def load(content_dir: Path) -> tuple[list[dict], set[str], list[str]]:
    """Returns (decks, option icon names, errors). A deck keeps its folder in `_folder` and file in `_file`."""
    decks, errors = [], []
    root = content_dir / "games"
    if not root.exists():
        return [], set(), []
    icon_file = root / "option-icons.txt"
    icons = set()
    if icon_file.exists():
        icons = {line.strip() for line in icon_file.read_text(encoding="utf-8").splitlines()
                 if line.strip() and not line.startswith("#")}
    for path in sorted(root.glob("*/*.yaml")):
        name = f"games/{path.parent.name}/{path.name}"
        doc = yaml.safe_load(path.read_text(encoding="utf-8"))
        if not isinstance(doc, dict):
            errors.append(f"{name}: is empty")
            continue
        decks.append({**doc, "_folder": path.parent.name, "_file": name})
    return decks, icons, errors


def _text(errors: list[str], where: str, field: str, value, limit: int, placeholder: bool = False) -> None:
    if not isinstance(value, str) or not value.strip():
        errors.append(f"{where}: missing en.{field}")
        return
    if len(value) > limit:
        errors.append(f"{where}: en.{field} is {len(value)} characters (max {limit})")
    for found in PLACEHOLDER_RE.findall(value):
        if not placeholder or found != "{partner}":
            errors.append(f"{where}: en.{field} has placeholder {found}; only {{partner}} is allowed, in self, guess and hint")


def _one_of(errors: list[str], where: str, field: str, value, allowed: set) -> None:
    if value not in allowed:
        errors.append(f"{where}: {field} {value!r} is not one of {', '.join(sorted(map(str, allowed)))}")


def _check_options(errors: list[str], where: str, game: str, kind: str, options, icons: set[str]) -> None:
    low, high = {"this_or_that": (2, 2)}.get(game, (5, 6) if kind == "rank" else (2, 4))
    if not isinstance(options, list) or not low <= len(options) <= high or not all(isinstance(o, dict) for o in options):
        errors.append(f"{where}: needs {low} to {high} options with a key and an en label")
        return
    keys = [o.get("key") for o in options]
    if len(set(keys)) != len(keys):
        errors.append(f"{where}: has the same option key twice")
    for o in options:
        for extra in sorted(set(o) - OPTION_FIELDS):
            errors.append(f"{where}: option {o.get('key')!r} has {extra!r} (games are English only)")
        if not isinstance(o.get("key"), str) or not KEY_RE.match(o["key"]):
            errors.append(f"{where}: bad option key {o.get('key')!r}")
        _text(errors, f"{where}:{o.get('key')}", "label", o.get("en"), 32 if game == "this_or_that" else 40)
        if "icon" in o and o["icon"] not in icons:
            errors.append(f"{where}: option {o.get('key')!r} has the icon {o['icon']!r}, which is not in option-icons.txt")


def _check_prompt(errors: list[str], where: str, game: str, p: dict, icons: set[str]) -> None:
    for extra in sorted(set(p) - PROMPT_FIELDS):
        errors.append(f"{where}: unknown field or locale {extra!r} (games are English only)")
    kind = p.get("kind")
    if kind not in KINDS[game]:
        errors.append(f"{where}: kind {kind!r} is not used in {game}")
        return
    _one_of(errors, where, "depth", p.get("depth"), {1, 2, 3})
    _one_of(errors, where, "area", p.get("area"), AREAS)
    if p.get("area2") is not None:
        _one_of(errors, where, "area2", p["area2"], AREAS)
    _one_of(errors, where, "tone", p.get("tone"), TONES)
    _one_of(errors, where, "measure", p.get("measure"), MEASURES)
    _one_of(errors, where, "sensitivity", p.get("sensitivity", "normal"), SENSITIVITIES)
    for stage in p.get("stage") or []:
        _one_of(errors, where, "stage", stage, STAGES)
    if game == "know_me" and p.get("guess_safe") is not True:
        errors.append(f"{where}: Know Me prompts need `guess_safe: true`")
    if (game == "wish_list") != (p.get("sensitivity", "normal") == "consent"):
        errors.append(f"{where}: `sensitivity: consent` belongs to wish_list, and every wish has it")
    if game == "wish_list" and p.get("ai", True) is not False:
        errors.append(f"{where}: Wish List prompts need `ai: false`")
    if "icon" in p:
        if kind not in ("consent", "area_rating"):
            errors.append(f"{where}: only wishes and check-up areas have an icon of their own")
        elif p["icon"] not in icons:
            errors.append(f"{where}: has the icon {p['icon']!r}, which is not in option-icons.txt")
    if kind in ("choice", "rank"):
        _check_options(errors, where, game, kind, p.get("options"), icons)
    elif p.get("options") is not None:
        errors.append(f"{where}: {kind} has no options")
    en = p.get("en")
    if not isinstance(en, dict):
        errors.append(f"{where}: missing en")
        return
    for extra in sorted(set(en) - TEXT_FIELDS):
        errors.append(f"{where}: unknown text {extra!r}")
    _text(errors, where, "self", en.get("self"), 140, placeholder=True)
    if game == "know_me":
        _text(errors, where, "guess", en.get("guess"), 140, placeholder=True)
    elif "guess" in en:
        errors.append(f"{where}: only Know Me has a guess text")
    if "hint" in en:
        _text(errors, where, "hint", en["hint"], 120, placeholder=True)
    two_ended = game == "same_page" and kind == "scale"
    for end in ("low", "high"):
        if two_ended:
            _text(errors, where, end, en.get(end), 40)
        elif end in en:
            errors.append(f"{where}: only Same Page sliders have {end}")


def validate(decks: list[dict], icons: set[str], manifest: dict | None = None) -> tuple[list[str], list[str]]:
    """Returns (errors, warnings)."""
    errors: list[str] = []
    warnings: list[str] = []
    deck_files: dict[str, str] = {}
    prompt_files: dict[str, str] = {}
    known = (manifest or {}).get("game_prompts", {})
    for d in decks:
        name = d["_file"]
        game = d.get("type")
        if FOLDERS.get(d["_folder"]) != game or game is None:
            errors.append(f"{name}: type {game!r} does not belong in {d['_folder']}/")
            continue
        for extra in sorted(k for k in set(d) - DECK_FIELDS if not k.startswith("_")):
            errors.append(f"{name}: unknown field or locale {extra!r} (games are English only)")
        key = d.get("deck")
        if not isinstance(key, str) or not DECK_RE.match(key):
            errors.append(f"{name}: bad deck key {key!r}")
        elif key in deck_files:
            errors.append(f"{name}: deck key {key} is also used in {deck_files[key]}")
        deck_files[key] = name
        if not isinstance(d.get("premium"), bool) or not isinstance(d.get("sort"), int):
            errors.append(f"{name}: needs `premium: true|false` and an integer `sort`")
        _one_of(errors, name, "flow", d.get("flow", "standard"), {"standard", "checkup"})
        for stage in d.get("stage") or []:
            _one_of(errors, name, "stage", stage, STAGES)
        en = d.get("en") if isinstance(d.get("en"), dict) else {}
        _text(errors, name, "title", en.get("title"), 40)
        _text(errors, name, "description", en.get("description"), 140)
        prompts = d.get("prompts") or []
        if d.get("flow") == "checkup" and (game != "grow_together" or any(p.get("kind") != "area_rating" for p in prompts)):
            errors.append(f"{name}: checkup decks belong to grow_together and hold only area_rating prompts")
        for p in prompts:
            pkey = p.get("key")
            if not isinstance(pkey, str) or not KEY_RE.match(pkey):
                errors.append(f"{name}: bad key {pkey!r} (a-z, 0-9, _; at most 60)")
                continue
            where = f"{name}:{pkey}"
            if pkey in prompt_files:
                errors.append(f"{where}: key also used in {prompt_files[pkey]}")
            prompt_files[pkey] = name
            _check_prompt(errors, where, game, p, icons)
            if pkey in known and known[pkey]["shape"] != shape(p):
                errors.append(f"{where}: kind or option keys changed after it was published; write a new prompt instead")
        _warn(warnings, name, game, d, [p for p in prompts if p.get("active", True)])
    for pkey in known:
        if pkey not in prompt_files:
            errors.append(f"{pkey}: was published before and is gone; set `active: false` instead of deleting")
    for key in (manifest or {}).get("game_decks", {}):
        if key not in deck_files:
            errors.append(f"deck {key}: was published before and is gone; set `active: false` instead of deleting")
    return errors, warnings


def _warn(warnings: list[str], name: str, game: str, deck: dict, prompts: list[dict]) -> None:
    if deck.get("flow") != "checkup":
        if len(prompts) < 2 * ROUND_SIZE[game]:
            warnings.append(f"{name}: {len(prompts)} prompts is less than two rounds of {ROUND_SIZE[game]}")
        for area, n in sorted(Counter(str(p.get("area")) for p in prompts).items()):
            if n < 2:
                warnings.append(f"{name}: only one prompt about {area}")
    seen: dict[tuple, str] = {}
    for p in prompts:
        options = tuple(sorted(str(o.get("en")) for o in p.get("options") or [] if isinstance(o, dict)))
        if options and options in seen:
            warnings.append(f"{name}: {p.get('key')} and {seen[options]} have the same options")
        if options:
            seen[options] = p.get("key")


# --- hashing and compiling -------------------------------------------------------------------------------------------
def shape(p: dict) -> str:
    """What an answer means: the kind and the option keys. It never changes once published."""
    return ":".join([str(p.get("kind"))] + sorted(str(o.get("key")) for o in p.get("options") or [] if isinstance(o, dict)))


def body(p: dict) -> dict:
    out = {k: p["en"][k] for k in ("self", "guess", "hint", "low", "high") if k in p["en"]}
    if "icon" in p:
        out["icon"] = p["icon"]
    if p.get("options"):
        out["options"] = [{"key": o["key"], "label": o["en"], **({"icon": o["icon"]} if "icon" in o else {})}
                          for o in p["options"]]
    return out


def _hash(value) -> str:
    return hashlib.sha256(json.dumps(value, sort_keys=True, ensure_ascii=False).encode()).hexdigest()[:16]


def deck_hash(d: dict) -> str:
    return _hash({k: v for k, v in d.items() if k != "prompts" and not k.startswith("_")})


def prompt_hash(deck: dict, p: dict) -> str:
    return _hash({"deck": deck["deck"], "sort": deck["prompts"].index(p) + 1, **p})


def live(decks: list[dict]) -> list[dict]:
    return [d for d in decks if d["type"] in GAME_TYPES_LIVE]


def changes(manifest: dict, decks: list[dict]) -> tuple[list[dict], list[tuple[dict, dict]]]:
    old_decks, old_prompts = manifest.get("game_decks", {}), manifest.get("game_prompts", {})
    changed = [d for d in live(decks) if old_decks.get(d["deck"]) != deck_hash(d)]
    prompts = [(d, p) for d in live(decks) for p in d["prompts"]
               if old_prompts.get(p["key"], {}).get("hash") != prompt_hash(d, p)]
    return changed, prompts


def remember(manifest: dict, decks: list[dict], prompts: list[tuple[dict, dict]]) -> None:
    for d in decks:
        manifest.setdefault("game_decks", {})[d["deck"]] = deck_hash(d)
    for d, p in prompts:
        manifest.setdefault("game_prompts", {})[p["key"]] = {"hash": prompt_hash(d, p), "shape": shape(p)}


def _sql(value) -> str:
    if value is None:
        return "null"
    if isinstance(value, bool):
        return "true" if value else "false"
    if isinstance(value, int):
        return str(value)
    if isinstance(value, list):
        return "array[" + ", ".join(_sql(v) for v in value) + "]::text[]"
    if isinstance(value, dict):
        return _sql(json.dumps(value, ensure_ascii=False)) + "::jsonb"
    return "'" + str(value).replace("'", "''") + "'"


def compile_sql(decks: list[dict], prompts: list[tuple[dict, dict]]) -> str:
    out = []
    for d in decks:
        args = [d["deck"], d["type"], d["premium"], d["sort"], d.get("flow", "standard"), d.get("art"), d.get("stage") or [],
                d.get("active", True), d["en"]["title"], d["en"]["description"], deck_hash(d)]
        out.append(f"select private.seed_game_deck({', '.join(map(_sql, args))});")
    for d, p in prompts:
        args = [d["deck"], p["key"], d["prompts"].index(p) + 1, p["kind"], p["depth"], p["area"], p.get("area2"), p["tone"],
                p["measure"], p.get("sensitivity", "normal"), p.get("guess_safe", False), p.get("stage") or [],
                p.get("ai", True), p.get("special"), p.get("active", True), body(p), prompt_hash(d, p)]
        out.append(f"select private.seed_game_prompt({', '.join(map(_sql, args))});")
    return "\n".join(out) + ("\n" if out else "")
