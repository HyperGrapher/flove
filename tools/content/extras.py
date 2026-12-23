"""Explore's extras: checkin.yaml, date-ideas.yaml, cup.yaml and repair-guide.yaml (docs/design/12-content.md §3.5).

The check-in, the cup and the guide are one document each (`private.seed_explore_content`); every date idea is a row
(`private.seed_date_idea`). Keys never change meaning: answers, votes and cup results are stored by them.
"""
import json
import re
from pathlib import Path

import yaml

import games

DOCS = {"checkin": "checkin.yaml", "cup": "cup.yaml", "repair": "repair-guide.yaml"}
IDEAS_FILE = "date-ideas.yaml"
IDEA_TAGS = ("apart", "together", "free", "at_home", "outside", "planning")
KEY = re.compile(r"^[a-z][a-z0-9_]{1,39}$")
PLACEHOLDER = re.compile(r"\{([^}]*)\}")
WAYS = 7
IDEAS_PER_WAY = 3
QUESTIONS = 6
STEPS = 5


def load(content_dir: Path) -> tuple[dict, list[dict], list[str]]:
    """The three documents by key and the ideas. A missing file is no error: other content builds without it."""
    docs, ideas, errors = {}, [], []
    for key, name in {**DOCS, "ideas": IDEAS_FILE}.items():
        path = content_dir / name
        if not path.exists():
            continue
        try:
            data = yaml.safe_load(path.read_text(encoding="utf-8"))
        except yaml.YAMLError as e:
            errors.append(f"{name}: not valid YAML: {e}")
            continue
        if not isinstance(data, dict):
            errors.append(f"{name}: must be a mapping")
        elif key == "ideas":
            ideas = data.get("ideas") or []
        else:
            docs[key] = data
    return docs, ideas, errors


def _text(where: str, value, limit: int, errors: list[str]) -> None:
    if not isinstance(value, str) or not value.strip():
        errors.append(f"{where}: text is missing")
        return
    if len(value) > limit:
        errors.append(f"{where}: longer than {limit} characters")
    for name in PLACEHOLDER.findall(value):
        if name != "partner":
            errors.append(f"{where}: unknown placeholder {{{name}}}")


def _keys(where: str, rows: list, count: int | None, errors: list[str]) -> None:
    keys = [r.get("key") for r in rows if isinstance(r, dict)]
    if count is not None and len(rows) != count:
        errors.append(f"{where}: {len(rows)} entries, expected {count}")
    for k in keys:
        if not isinstance(k, str) or not KEY.match(k):
            errors.append(f"{where}: bad key {k!r}")
        elif keys.count(k) > 1 and f"{where}: key {k} twice" not in errors:
            errors.append(f"{where}: key {k} twice")


def _known(where: str, manifest: dict, group: str, keys: set, errors: list[str]) -> None:
    for k in sorted(set(manifest.get(group, {})) - keys):
        errors.append(f"{where}: {k} was published and can't go away or be renamed")


def validate(docs: dict, ideas: list[dict], icons: set[str], manifest: dict) -> list[str]:
    errors: list[str] = []
    if "checkin" in docs:
        _checkin(docs["checkin"], errors)
    if "cup" in docs:
        ways = docs["cup"].get("ways") or []
        _keys("cup.yaml", ways, WAYS, errors)
        for w in ways:
            at = f"cup.yaml {w.get('key')}"
            _icon(at, w, icons, errors)
            _text(f"{at} title", (w.get("en") or {}).get("title"), 30, errors)
            _text(f"{at} text", (w.get("en") or {}).get("text"), 60, errors)
            _text(f"{at} from_afar", w.get("from_afar"), 100, errors)
            if len(w.get("ideas") or []) != IDEAS_PER_WAY:
                errors.append(f"{at}: needs {IDEAS_PER_WAY} ideas")
            for i in w.get("ideas") or []:
                _text(f"{at} idea", i, 80, errors)
    if "repair" in docs:
        steps = docs["repair"].get("steps") or []
        _keys("repair-guide.yaml", steps, STEPS, errors)
        for s in steps:
            at = f"repair-guide.yaml {s.get('key')}"
            _icon(at, s, icons, errors)
            for field, limit in (("name", 16), ("title", 40), ("text", 160), ("words", 120)):
                _text(f"{at} {field}", (s.get("en") or {}).get(field), limit, errors)
    published = manifest.get("extras", {})
    for doc, rows in (("checkin", "questions"), ("cup", "ways")):
        if doc in docs and doc in published:
            now = {r.get("key") for r in docs[doc].get(rows) or []}
            for k in sorted(set(published[doc].get("keys", [])) - now):
                errors.append(f"{DOCS[doc]}: {k} was published and can't go away or be renamed")
    _ideas(ideas, icons, manifest, errors)
    return errors


def _icon(at: str, row: dict, icons: set[str], errors: list[str]) -> None:
    if row.get("icon") not in icons:
        errors.append(f"{at}: icon {row.get('icon')!r} is not in games/option-icons.txt")


def _checkin(doc: dict, errors: list[str]) -> None:
    questions = doc.get("questions") or []
    _keys("checkin.yaml", questions, QUESTIONS, errors)
    for q in questions:
        at, en = f"checkin.yaml {q.get('key')}", q.get("en") or {}
        if q.get("kind") not in ("hearts", "text"):
            errors.append(f"{at}: kind must be hearts or text")
        if q.get("area") not in games.AREAS:
            errors.append(f"{at}: unknown area {q.get('area')!r}")
        for field in ("self", "reveal") + (("low", "high") if q.get("kind") == "hearts" else ("hint",)):
            _text(f"{at} {field}", en.get(field), 80, errors)
    for field in ("self", "reveal"):
        _text(f"checkin.yaml experiment {field}", ((doc.get("experiment") or {}).get("en") or {}).get(field), 80, errors)


def _ideas(ideas: list[dict], icons: set[str], manifest: dict, errors: list[str]) -> None:
    _keys(IDEAS_FILE, ideas, None, errors)
    titles: dict[str, str] = {}
    for i in ideas:
        at, en, tags = f"{IDEAS_FILE} {i.get('key')}", i.get("en") or {}, i.get("tags") or []
        _icon(at, i, icons, errors)
        _text(f"{at} title", en.get("title"), 48, errors)
        _text(f"{at} text", en.get("text"), 110, errors)
        _text(f"{at} duration", i.get("duration"), 12, errors)
        if set(tags) - set(IDEA_TAGS):
            errors.append(f"{at}: unknown tag {sorted(set(tags) - set(IDEA_TAGS))}")
        if not {"apart", "together"} & set(tags):
            errors.append(f"{at}: needs the tag apart or together")
        if not isinstance(i.get("premium"), bool):
            errors.append(f"{at}: premium must be true or false")
        title = str(en.get("title", "")).strip().lower()
        if title in titles:
            errors.append(f"{at}: same title as {titles[title]}")
        titles[title] = i.get("key")
    _known(IDEAS_FILE, manifest, "date_ideas", {i.get("key") for i in ideas}, errors)


# --- compiling -------------------------------------------------------------------------------------------------------
def changes(manifest: dict, docs: dict, ideas: list[dict]) -> tuple[list[str], list[dict]]:
    old_docs, old_ideas = manifest.get("extras", {}), manifest.get("date_ideas", {})
    changed = [k for k in DOCS if k in docs and old_docs.get(k, {}).get("hash") != games._hash(docs[k])]
    return changed, [i for i in ideas if old_ideas.get(i["key"]) != idea_hash(ideas, i)]


def idea_hash(ideas: list[dict], idea: dict) -> str:
    return games._hash({"sort": ideas.index(idea) + 1, **idea})


def remember(manifest: dict, docs: dict, changed: list[str], ideas: list[dict], new_ideas: list[dict]) -> None:
    for k in changed:
        rows = docs[k].get("questions") or docs[k].get("ways") or docs[k].get("steps") or []
        manifest.setdefault("extras", {})[k] = {"hash": games._hash(docs[k]), "keys": [r["key"] for r in rows]}
    for i in new_ideas:
        manifest.setdefault("date_ideas", {})[i["key"]] = idea_hash(ideas, i)


def body(key: str, doc: dict) -> dict:
    """The document as the app reads it: the English texts next to their key."""
    def flat(row: dict) -> dict:
        return {**{k: v for k, v in row.items() if k != "en"}, **(row.get("en") or {})}

    if key == "checkin":
        return {"questions": [flat(q) for q in doc["questions"]], "experiment": flat(doc["experiment"])}
    rows = "ways" if key == "cup" else "steps"
    return {rows: [flat(r) for r in doc[rows]]}


def compile_sql(docs: dict, changed: list[str], ideas: list[dict], new_ideas: list[dict]) -> str:
    out = [f"select private.seed_explore_content('{k}', {games._sql(json.loads(json.dumps(body(k, docs[k]))))});" for k in changed]
    for i in new_ideas:
        args = [i["key"], ideas.index(i) + 1, i["premium"], i["tags"], i["duration"], i["icon"], i.get("active", True),
                i["en"]["title"], i["en"]["text"]]
        out.append(f"select private.seed_date_idea({', '.join(map(games._sql, args))});")
    return "\n".join(out) + ("\n" if out else "")
