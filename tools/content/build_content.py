#!/usr/bin/env python3
"""Validates content/ and compiles changed items into a forward-only Supabase data migration.

    python3 tools/content/build_content.py            write supabase/migrations/<ts>_content_v<N>.sql for changed items
    python3 tools/content/build_content.py --check    validate; fail if YAML and committed migrations disagree

Format and rules: docs/design/12-content.md. Questions are handled here, Explore's games in games.py.
Uses the standard library plus PyYAML (preinstalled on GitHub runners).
"""
from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import json
import re
import sys
from pathlib import Path

try:
    import yaml
except ImportError:  # pragma: no cover - environment problem, not a content problem
    sys.exit("PyYAML is missing: pip install pyyaml")

sys.path.insert(0, str(Path(__file__).resolve().parent))
import extras
import games  # noqa: E402  (next to this file)

ROOT = Path(__file__).resolve().parents[2]
KINDS = ("guess", "pick_one", "yes_no", "write")
LOCALES = ("en", "de")
KEY_RE = re.compile(r"^[a-z0-9_]{1,60}$")
PLACEHOLDER_RE = re.compile(r"\{[^{}]*\}")
MAX_PROMPT = 160
MAX_OPTION = 40
MANIFEST_NAME = ".manifest.json"


class ContentError(Exception):
    """Collects every problem so one run shows them all."""

    def __init__(self, errors: list[str]):
        super().__init__("\n".join(errors))
        self.errors = errors


# --- loading -----------------------------------------------------------------------------------------------------
def load(content_dir: Path) -> tuple[list[dict], list[dict], list[str]]:
    """Returns (categories, questions, errors). Questions carry their pack file in `_file`."""
    errors: list[str] = []
    categories: list[dict] = []
    questions: list[dict] = []
    cat_file = content_dir / "questions" / "categories.yaml"
    if not cat_file.exists():
        return [], [], [f"{cat_file}: missing"]
    categories = (yaml.safe_load(cat_file.read_text(encoding="utf-8")) or {}).get("categories") or []
    for pack in sorted((content_dir / "questions").glob("*.yaml")):
        if pack.name == "categories.yaml":
            continue
        doc = yaml.safe_load(pack.read_text(encoding="utf-8")) or {}
        for raw in doc.get("questions") or []:
            raw = dict(raw)
            raw["_file"] = pack.name
            raw["_category"] = doc.get("category")
            raw["_premium"] = doc.get("premium")
            questions.append(raw)
        if "category" not in doc or "premium" not in doc:
            errors.append(f"{pack.name}: needs `category` and `premium` at the top")
    return categories, questions, errors


# --- validation --------------------------------------------------------------------------------------------------
def validate(categories: list[dict], questions: list[dict], manifest: dict | None = None) -> list[str]:
    errors: list[str] = []
    slugs: dict[str, dict] = {}
    for c in categories:
        slug = c.get("slug")
        if not isinstance(slug, str) or not re.match(r"^[a-z0-9-]{1,40}$", slug):
            errors.append(f"categories: bad slug {slug!r}")
            continue
        if slug in slugs:
            errors.append(f"categories: duplicate slug {slug}")
        if not isinstance(c.get("sort"), int):
            errors.append(f"categories: {slug} needs an integer `sort`")
        if not isinstance(c.get("premium"), bool):
            errors.append(f"categories: {slug} needs `premium: true|false`")
        for loc in LOCALES:
            if not (c.get(loc) or {}).get("name"):
                errors.append(f"categories: {slug} has no {loc} name")
        slugs[slug] = c

    seen: dict[str, str] = {}
    for q in questions:
        where = f"{q['_file']}"
        key = q.get("key")
        if not isinstance(key, str) or not KEY_RE.match(key):
            errors.append(f"{where}: bad key {key!r} (a-z, 0-9, _; at most 60)")
            continue
        where = f"{q['_file']}:{key}"
        if key in seen:
            errors.append(f"{where}: key also used in {seen[key]}")
        seen[key] = q["_file"]
        cat = q["_category"]
        if cat not in slugs:
            errors.append(f"{where}: category {cat!r} is not in categories.yaml")
        elif slugs[cat].get("premium") != q["_premium"]:
            errors.append(f"{where}: pack `premium` differs from its category in categories.yaml")
        kind = q.get("kind")
        if kind not in KINDS:
            errors.append(f"{where}: kind must be one of {', '.join(KINDS)}")
            continue
        if q.get("depth") not in (1, 2, 3):
            errors.append(f"{where}: depth must be 1, 2 or 3")
        tags = q.get("tags", [])
        if not isinstance(tags, list) or not all(isinstance(t, str) for t in tags):
            errors.append(f"{where}: tags must be a list of strings")
        active = q.get("active", True)
        if not isinstance(active, bool):
            errors.append(f"{where}: active must be true or false")
        if not active:
            continue  # retired items keep their text, nothing more to check
        texts = {}
        for loc in LOCALES:
            t = q.get(loc)
            if not isinstance(t, dict) or not isinstance(t.get("prompt"), str) or not t["prompt"].strip():
                errors.append(f"{where}: missing {loc}.prompt")
                continue
            texts[loc] = t
            if len(t["prompt"]) > MAX_PROMPT:
                errors.append(f"{where}: {loc}.prompt is {len(t['prompt'])} characters (max {MAX_PROMPT})")
            for ph in PLACEHOLDER_RE.findall(t["prompt"]):
                if ph != "{partner}":
                    errors.append(f"{where}: {loc}.prompt has placeholder {ph}; only {{partner}} is allowed")
            opts = t.get("options")
            if kind in ("guess", "pick_one"):
                if not isinstance(opts, list) or not 2 <= len(opts) <= 4:
                    errors.append(f"{where}: {loc}.options needs 2 to 4 entries for {kind}")
                else:
                    for o in opts:
                        if isinstance(o, str) and "{" in o:
                            errors.append(f"{where}: {loc} option {o!r} has a placeholder; only prompts may")
                        if not isinstance(o, str) or not o.strip() or len(o) > MAX_OPTION:
                            errors.append(f"{where}: {loc} option {o!r} is empty or longer than {MAX_OPTION}")
                    if len({str(o) for o in opts}) != len(opts):
                        errors.append(f"{where}: {loc}.options has duplicates")
            elif opts is not None:
                errors.append(f"{where}: {kind} has no options (remove {loc}.options)")
        if len(texts) == 2:
            en, de = texts["en"], texts["de"]
            if sorted(PLACEHOLDER_RE.findall(en["prompt"])) != sorted(PLACEHOLDER_RE.findall(de["prompt"])):
                errors.append(f"{where}: en and de prompts use different placeholders")
            if len(en.get("options") or []) != len(de.get("options") or []):
                errors.append(f"{where}: en and de have a different number of options")

    # Nothing is ever deleted: answers reference the key.
    if manifest:
        for key in manifest.get("questions", {}):
            if key not in seen:
                errors.append(f"{key}: was published before and is gone; set `active: false` instead of deleting")
    return errors


# --- hashing and compiling ---------------------------------------------------------------------------------------
def item_hash(q: dict) -> str:
    body = {
        "category": q["_category"], "premium": q["_premium"], "kind": q["kind"], "depth": q["depth"],
        "active": q.get("active", True), "tags": q.get("tags", []), "en": q.get("en"), "de": q.get("de"),
    }
    return hashlib.sha256(json.dumps(body, sort_keys=True, ensure_ascii=False).encode()).hexdigest()[:16]


def category_hash(c: dict) -> str:
    return hashlib.sha256(f"{c['slug']}:{c['sort']}".encode()).hexdigest()[:16]


def sql_text(value: str) -> str:
    return "'" + value.replace("'", "''") + "'"


def sql_array(values: list[str] | None) -> str:
    if values is None:
        return "null::text[]"
    return "array[" + ", ".join(sql_text(v) for v in values) + "]::text[]"


def compile_sql(version: int, categories: list[dict], questions: list[dict]) -> str:
    out = [f"-- Generated by tools/content/build_content.py (content v{version}). Do not edit; change content/ instead."]
    if categories:
        rows = ", ".join(f"({sql_text(c['slug'])}, {c['sort']})" for c in categories)
        out.append(
            f"insert into public.question_categories (slug, sort) values {rows}\n"
            "on conflict (slug) do update set sort = excluded.sort;"
        )
    for q in questions:
        tags = "array[" + ", ".join(sql_text(t) for t in q.get("tags", [])) + "]::text[]"
        active = "true" if q.get("active", True) else "false"
        premium = "true" if q["_premium"] else "false"
        out.append(
            "with q as (insert into public.questions (key, category, depth, kind, premium, active, tags) values "
            f"({sql_text(q['key'])}, {sql_text(q['_category'])}, {q['depth']}, {sql_text(q['kind'])}, {premium}, "
            f"{active}, {tags})\n"
            "  on conflict (key) do update set category = excluded.category, depth = excluded.depth, "
            "kind = excluded.kind,\n    premium = excluded.premium, active = excluded.active, tags = excluded.tags\n"
            "  returning id)"
        )
        values = []
        for loc in LOCALES:
            t = q.get(loc)
            if t:
                values.append(f"({sql_text(loc)}, {sql_text(t['prompt'])}, {sql_array(t.get('options'))})")
        out.append(
            "insert into public.question_texts (question_id, locale, prompt, options)\n"
            "select q.id, v.locale, v.prompt, v.options from q, (values " + ", ".join(values) + ")\n"
            "  as v(locale, prompt, options)\n"
            "on conflict (question_id, locale) do update set prompt = excluded.prompt, options = excluded.options;"
        )
    return "\n".join(out) + "\n"


def file_hash(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()[:16]


# --- manifest and migrations ---------------------------------------------------------------------------------------
def read_manifest(path: Path) -> dict:
    if path.exists():
        return json.loads(path.read_text(encoding="utf-8"))
    return {"version": 0, "categories": {}, "questions": {}, "migrations": {}}


def changes(manifest: dict, categories: list[dict], questions: list[dict]) -> tuple[list[dict], list[dict]]:
    cats = [c for c in categories if manifest["categories"].get(c["slug"]) != category_hash(c)]
    qs = [q for q in questions if manifest["questions"].get(q["key"]) != item_hash(q)]
    return cats, qs


def next_timestamp(migrations_dir: Path, now: dt.datetime, explicit: str | None) -> str:
    if explicit:
        return explicit
    latest = max((p.name[:14] for p in migrations_dir.glob("*.sql")), default="0")
    stamp = now.strftime("%Y%m%d%H%M%S")
    return stamp if stamp > latest else str(int(latest) + 1)


def run(content_dir: Path, migrations_dir: Path, check: bool, timestamp: str | None = None,
        now: dt.datetime | None = None) -> int:
    manifest_path = content_dir / MANIFEST_NAME
    manifest = read_manifest(manifest_path)
    categories, questions, errors = load(content_dir)
    errors += validate(categories, questions, manifest)
    decks, icons, game_errors = games.load(content_dir)
    found, warnings = games.validate(decks, icons, manifest)
    errors += game_errors + found
    docs, ideas, extra_errors = extras.load(content_dir)
    errors += extra_errors + extras.validate(docs, ideas, icons, manifest)
    if errors:
        print("Content is invalid:", file=sys.stderr)
        for e in errors:
            print(f"  - {e}", file=sys.stderr)
        return 1
    for w in warnings:
        print(f"warning: {w}", file=sys.stderr)
    cats, qs = changes(manifest, categories, questions)
    new_decks, new_prompts = games.changes(manifest, decks)
    new_docs, new_ideas = extras.changes(manifest, docs, ideas)

    if check:
        problems = []
        if cats or qs or new_decks or new_prompts or new_docs or new_ideas:
            problems.append(
                f"{len(qs)} question(s), {len(cats)} categor(y/ies), {len(new_prompts)} game prompt(s), "
                f"{len(new_decks)} deck(s), {len(new_docs)} extra(s) and {len(new_ideas)} date idea(s) changed since the last generated migration; "
                "run `python3 tools/content/build_content.py` and commit the new migration and manifest"
            )
        for name, digest in manifest["migrations"].items():
            path = migrations_dir / name
            if not path.exists():
                problems.append(f"{name}: listed in the manifest but missing")
            elif file_hash(path) != digest:
                problems.append(f"{name}: edited after it was generated (migrations are forward-only)")
        if problems:
            print("Content and migrations disagree:", file=sys.stderr)
            for p in problems:
                print(f"  - {p}", file=sys.stderr)
            return 1
        print(f"Content OK: {len(questions)} questions in {len(categories)} categories, "
              f"{sum(len(d['prompts']) for d in decks)} game prompts in {len(decks)} decks, "
              f"{len(ideas)} date ideas, "
              f"{len(manifest['migrations'])} content migration(s).")
        return 0

    if not (cats or qs or new_decks or new_prompts or new_docs or new_ideas):
        print("Content is up to date; nothing to generate.")
        return 0
    version = manifest["version"] + 1
    name = f"{next_timestamp(migrations_dir, now or dt.datetime.now(dt.timezone.utc), timestamp)}_content_v{version}.sql"
    path = migrations_dir / name
    path.write_text(compile_sql(version, cats, qs) + games.compile_sql(new_decks, new_prompts)
                    + extras.compile_sql(docs, new_docs, ideas, new_ideas), encoding="utf-8")
    manifest["version"] = version
    for c in cats:
        manifest["categories"][c["slug"]] = category_hash(c)
    for q in qs:
        manifest["questions"][q["key"]] = item_hash(q)
    games.remember(manifest, new_decks, new_prompts)
    extras.remember(manifest, docs, new_docs, ideas, new_ideas)
    manifest["migrations"][name] = file_hash(path)
    manifest_path.write_text(json.dumps(manifest, indent=1, sort_keys=True) + "\n", encoding="utf-8")
    print(f"Wrote {name}: {len(qs)} question(s), {len(cats)} categor(y/ies), "
          f"{len(new_prompts)} game prompt(s), {len(new_decks)} deck(s), "
          f"{len(new_docs)} extra(s), {len(new_ideas)} date idea(s).")
    return 0


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--check", action="store_true", help="validate and compare, write nothing")
    parser.add_argument("--content-dir", type=Path, default=ROOT / "content")
    parser.add_argument("--migrations-dir", type=Path, default=ROOT / "supabase" / "migrations")
    parser.add_argument("--timestamp", help="migration timestamp (tests only)")
    args = parser.parse_args(argv)
    return run(args.content_dir, args.migrations_dir, args.check, args.timestamp)


if __name__ == "__main__":
    sys.exit(main())
