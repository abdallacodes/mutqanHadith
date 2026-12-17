#!/usr/bin/env python3
"""Builds the library database from sunnah.com's published hadith table, never from memory.

Source
  sunnah.com publishes its whole hadith table as a MySQL dump: https://sunnah.com/HadithTable.sql.gz
  The download sits behind a browser check, so it is fetched by hand in a browser; this script takes the
  file's path, checks it against the sha256 pinned in tools/data/sunnah/source.json and refuses any other
  file unless told to accept it (`--accept-new-source`, which re-pins). sunnah.com asks apps to keep their
  own copy, never to bundle its API key, and to refresh the copy at least once a month.

  The dump has no book titles. `titles` reads them (and the collections' titles) from the sunnah.com API
  into tools/data/sunnah/titles.json; it needs the key in the environment variable SUNNAH_API_KEY.

What is taken (Arabic only)
  Every row of the table: collection, book, chapter (number and title), the hadith's number and text, its
  grades. In the six books the text is marked up by sunnah.com: [prematn] the chain, [matn] the text,
  [postmatn] the compiler's note after it, and every narrator of the chain as
  [narrator id=".." role="first|chain|sahabi" tooltip="canonical name"]name as written[/narrator].
  Nothing is inferred beyond that markup:
    * sections: the text is kept as its ordered sections (isnad, matn, note); text outside any section is a
      note; a row with no markup at all is one `text` section;
    * chains: the narrators of the isnad sections in the order written (the compiler's teacher first, the
      Companion last). A new chain starts at each isnad section and at each narrator marked `first` after
      the first link (taḥwīl). A row with no isnad section takes its chains from its note or text sections,
      never from the matn (people named inside the story are not narrators of it);
    * the transmission term of a link is the last known term (حدثنا, أخبرنا, عن, أن, سمعت, قال...) written
      between it and the link before it, unvowelled (`term`, empty when none is known); the words written
      there are kept as they are (`gapText`); a narrator joined to the one before by «و», or offered as an
      alternative by «أو», is a co-narrator (`coNarrator`), not a link of his own line;
    * the primary chain of a hadith is the first chain whose last link is marked `sahabi`;
    * a narrator's name is sunnah.com's canonical name (the tooltip); it is a Companion when any chain marks
      it `sahabi`.

Commands (standard library only; run with `python -I tools/import_sunnah.py <command>`)
  titles                    after a build: fetch the titles of its collections and their books from the API into
                            tools/data/sunnah/titles.json (about 17 requests, paced, capped at MAX_REQUESTS)
  build <dump> [--out F]    parse the dump into a SQLite database (default build/sunnah/catalog.sqlite) and
        [--accept-new-source]  write a report next to it (report.md); fails on any broken invariant
  audit [F]                 check an existing database's invariants again

The output database is the app-neutral library; how the app packs it is decided on the app side.
"""
from __future__ import annotations

import argparse
import collections
import gzip
import hashlib
import html
import json
import os
import re
import sqlite3
import sys
import time
import urllib.error
import urllib.request
from dataclasses import dataclass, field
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / "tools" / "data" / "sunnah"
SOURCE = DATA / "source.json"
TITLES = DATA / "titles.json"
DEFAULT_OUT = ROOT / "build" / "sunnah" / "catalog.sqlite"
DUMP_URL = "https://sunnah.com/HadithTable.sql.gz"
API = "https://api.sunnah.com/v1"
SCHEMA_VERSION = 1

# The order of the shelf. A collection the dump has and this list lacks goes last, alphabetically, and is reported.
COLLECTION_ORDER = [
    "bukhari", "muslim", "abudawud", "tirmidhi", "nasai", "ibnmajah",
    "malik", "ahmad", "darimi",
    "riyadussalihin", "mishkat", "bulugh", "adab", "shamail", "forty", "hisn", "virtues",
]

COLUMNS = (
    "collection", "bookNumber", "babID", "englishBabNumber", "arabicBabNumber", "hadithNumber",
    "ourHadithNumber", "arabicURN", "arabicBabName", "arabicText", "arabicgrade1", "englishURN",
    "englishBabName", "englishText", "englishgrade1", "last_updated", "xrefs",
)

# ---------------------------------------------------------------------------------------------- reading the dump

_ESCAPES = {"n": "\n", "r": "\r", "t": "\t", "0": "\0", "Z": "\x1a", "b": "\b"}


def read_text(path: Path) -> str:
    raw = path.read_bytes()
    if raw[:2] == b"\x1f\x8b":
        raw = gzip.decompress(raw)
    elif raw.lstrip()[:1] == b"<":
        raise SystemExit(f"{path} is an HTML page, not the dump (the browser check was saved instead of the file)")
    return raw.decode("utf-8")


def table_columns(text: str) -> list[str]:
    m = re.search(r"CREATE TABLE `HadithTable` \((.*?)\n\)", text, re.S)
    if not m:
        raise SystemExit("the dump has no CREATE TABLE `HadithTable`")
    return re.findall(r"^\s*`([^`]+)`", m.group(1), re.M)


def parse_values(text: str) -> list[tuple]:
    """Every row tuple of the dump's INSERT statements, as Python values (str or None)."""
    start = text.find("LOCK TABLES `HadithTable` WRITE;")
    if start < 0:
        raise SystemExit("the dump has no data for `HadithTable`")
    end = text.find("UNLOCK TABLES;", start)
    i, n = start, (end if end > 0 else len(text))
    rows: list[tuple] = []
    while True:
        # a row starts at "(" right after "VALUES ", "," or a line break, outside any string
        i = text.find("(", i)
        if i < 0 or i >= n:
            return rows
        before = text[max(start, i - 7):i]
        if not (before.endswith("VALUES ") or before.endswith(",") or before.endswith("\n")):
            i += 1
            continue
        i += 1
        values: list = []
        cur: list[str] = []
        quoted = in_string = False
        while True:
            c = text[i]
            if in_string:
                if c == "\\":
                    nxt = text[i + 1]
                    cur.append(_ESCAPES.get(nxt, nxt))
                    i += 2
                elif c == "'" and text[i + 1] == "'":
                    cur.append("'")
                    i += 2
                elif c == "'":
                    in_string = False
                    i += 1
                else:
                    cur.append(c)
                    i += 1
                continue
            if c == "'":
                in_string = quoted = True
            elif c in ",)":
                token = "".join(cur)
                values.append(token if quoted else (None if token.strip() == "NULL" else token.strip()))
                cur, quoted = [], False
                if c == ")":
                    i += 1
                    break
            else:
                cur.append(c)
            i += 1
        rows.append(tuple(values))


# --------------------------------------------------------------------------------------------- cleaning the text

_NARRATOR = re.compile(r"\[narrator(?P<attrs>[^\]]*)\](?P<name>.*?)\[/narrator\]", re.S)
_ATTR = re.compile(r'([a-z_]+)="([^"]*)"')
_SHORTCODE = re.compile(r"\[/?[a-zA-Z][a-zA-Z0-9_-]*(?:\s+[^\]]*)?\s*/?\]")
_BREAK = re.compile(r"<br\s*/?>|</?p\b[^>]*>", re.I)
_HTML = re.compile(r"<[^>]+>")
_BIDI = re.compile("[\u200e\u200f\u202a-\u202e\u2066-\u2069]")
_TASHKEEL = re.compile("[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]")
_SECTION = re.compile(r"\[(prematn|matn|postmatn|commentary)(?:\s[^\]]*)?\](.*?)\[/\1\]", re.S)
_SECTION_KIND = {"prematn": "isnad", "matn": "matn", "postmatn": "note", "commentary": "note"}
_ARABIC_LETTER = re.compile("[\u0621-\u064a]")


def clean(text: str | None) -> str:
    """Markup removed, the words kept: narrator tags become their names, other shortcodes and HTML go."""
    if not text:
        return ""
    t = _NARRATOR.sub(lambda m: m.group("name"), text)
    t = _SHORTCODE.sub("", t)
    t = _BREAK.sub("\n", t)
    t = _HTML.sub("", t)
    t = html.unescape(t)
    t = _BIDI.sub("", t)
    t = t.replace("\r", "")
    lines = [re.sub(r"[ \t\u00a0]+", " ", line).strip() for line in t.split("\n")]
    t = "\n".join(line for line in lines if line)
    t = re.sub(r" +([.،,:؛!؟])", r"\1", t)
    return t.strip()


def plain(text: str) -> str:
    return _TASHKEEL.sub("", text)


def arabic_words(text: str) -> list[str]:
    return re.findall("[\u0621-\u064a]+", plain(_SHORTCODE.sub(" ", text)))


TERMS = {
    "حدثنا", "حدثني", "حدثه", "حدثهم", "حدثناه", "حدثنيه", "حدث", "حدثتني", "حدثتنا", "حدثته",
    "أخبرنا", "أخبرني", "أخبره", "أخبرهم", "أخبرناه", "أخبرنيه", "أخبر", "أخبرتني", "أخبرتنا", "أخبرته",
    "أنبأنا", "أنبأني", "أنبأه",
    "سمعت", "سمع", "سمعنا", "سمعه", "سمعا", "سمعته",
    "عن", "أن", "أنه", "أنها",
    "قرأت", "قرئ",
    "قال", "قالت", "قالا",
}


def transmission_term(gap: str) -> str | None:
    """The last known transmission term written in the gap before a narrator, unvowelled, without a و/ف prefix."""
    for word in reversed(arabic_words(gap)):
        if word in TERMS:
            return word
        if len(word) > 2 and word[0] in "وف" and word[1:] in TERMS:
            return word[1:]
    return None


# ---------------------------------------------------------------------------------------------------- the model


@dataclass
class Link:
    narrator_id: int
    role: str
    term: str | None
    co_narrator: bool
    shown_name: str
    gap_text: str          # the words written between the previous narrator and this one, vowelled


@dataclass
class Chain:
    section_idx: int
    links: list[Link] = field(default_factory=list)

    @property
    def reaches_companion(self) -> bool:
        return bool(self.links) and self.links[-1].role == "sahabi"


@dataclass
class Hadith:
    id: int
    collection: str
    book_number: str
    bab_id: float
    chapter_number: str | None
    chapter_title: str
    hadith_number: str
    sections: list[tuple[str, str]]
    grades: list[tuple[str | None, str]]
    chains: list[Chain]
    updated_at: str | None
    names: dict[int, str]          # narrator id -> canonical name (tooltip), as this row gives it

    @property
    def primary_chain(self) -> int | None:
        for i, chain in enumerate(self.chains):
            if chain.reaches_companion:
                return i
        return None


def split_sections(raw: str) -> list[tuple[str, str]]:
    """The row's raw text as ordered (kind, raw text) sections; markup inside a section is kept."""
    found = list(_SECTION.finditer(raw))
    if not found:
        return [("text", raw)]
    sections: list[tuple[str, str]] = []
    last = 0
    for m in found:
        outside = raw[last:m.start()]
        if _ARABIC_LETTER.search(clean(outside)):
            sections.append(("note", outside))
        sections.append((_SECTION_KIND[m.group(1)], m.group(2)))
        last = m.end()
    tail = raw[last:]
    if _ARABIC_LETTER.search(clean(tail)):
        sections.append(("note", tail))
    return sections


def _strip_conjunction(name: str) -> str:
    return re.sub("^و[\u064b-\u065f\u0670]*", "", name).strip()


def chains_of(sections: list[tuple[str, str]], names: dict[int, str]) -> list[Chain]:
    kinds = {kind for kind, _ in sections}
    sources = {"isnad"} if "isnad" in kinds else {"note", "text"}
    chains: list[Chain] = []
    for idx, (kind, raw) in enumerate(sections):
        if kind not in sources:
            continue
        current: Chain | None = None
        last = 0
        for m in _NARRATOR.finditer(raw):
            attrs = dict(_ATTR.findall(m.group("attrs")))
            if not attrs.get("id", "").isdigit():
                last = m.end()
                continue
            nid = int(attrs["id"])
            role = attrs.get("role", "chain")
            shown = clean(m.group("name")).strip(" ،,")
            tooltip = attrs.get("tooltip", "").strip()
            if tooltip:
                names.setdefault(nid, tooltip)
            gap = raw[last:m.start()]
            gap_words = arabic_words(gap)
            starts_with_wa = plain(shown)[:1] == "و" and plain(tooltip)[:1] != "و"
            co = current is not None and bool(current.links) and (
                gap_words in (["و"], ["أو"]) or (not gap_words and starts_with_wa)
            )
            if co and starts_with_wa:
                shown = _strip_conjunction(shown)
            if current is None or (role == "first" and current.links and not co):
                current = Chain(section_idx=idx)
                chains.append(current)
            gap_text = clean(gap).strip(" ،,.:")
            current.links.append(Link(nid, role, None if co else transmission_term(gap), co, shown, gap_text))
            last = m.end()
    return chains


def parse_grades(raw: str | None) -> list[tuple[str | None, str]]:
    raw = (raw or "").strip()
    if not raw:
        return []
    if raw.startswith("["):
        try:
            items = json.loads(raw)
        except ValueError:
            items = None
        if isinstance(items, list):
            out = []
            for item in items:
                grade = clean(str(item.get("grade", "")))
                if grade:
                    out.append((clean(str(item.get("graded_by", ""))) or None, grade))
            return out
    return [(None, clean(raw))]


def to_hadith(row: dict) -> Hadith:
    raw = row["arabicText"] or ""
    names: dict[int, str] = {}
    raw_sections = split_sections(raw)
    chains = chains_of(raw_sections, names)
    # a section can open with the full stop that closed the one before it (` ‏.‏ قال أبو عيسى`)
    sections = [(kind, re.sub(r"^[\s.،,:]+", "", clean(text))) for kind, text in raw_sections]
    sections = [(kind, text) for kind, text in sections if text]
    return Hadith(
        id=int(row["arabicURN"]),
        collection=row["collection"],
        book_number=row["bookNumber"],
        bab_id=float(row["babID"]),
        chapter_number=(row["arabicBabNumber"] or "").strip() or None,
        chapter_title=clean(row["arabicBabName"]),
        hadith_number=(row["hadithNumber"] or "").strip(),
        sections=sections,
        grades=parse_grades(row["arabicgrade1"]),
        chains=chains,
        updated_at=row["last_updated"],
        names=names,
    )


def book_key(number: str) -> tuple:
    if number == "introduction":
        return (-1, "")
    m = re.fullmatch(r"(\d+)([a-z]*)", number)
    return (int(m.group(1)), m.group(2)) if m else (10 ** 9, number)


def collection_key(name: str) -> tuple:
    return (COLLECTION_ORDER.index(name), "") if name in COLLECTION_ORDER else (len(COLLECTION_ORDER), name)


# -------------------------------------------------------------------------------------------- writing the library

SCHEMA = """
CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT NOT NULL);
CREATE TABLE collection(id TEXT PRIMARY KEY, position INTEGER NOT NULL, title TEXT,
  hasChains INTEGER NOT NULL, hadithCount INTEGER NOT NULL);
CREATE TABLE book(id INTEGER PRIMARY KEY, collectionId TEXT NOT NULL, bookNumber TEXT NOT NULL,
  position INTEGER NOT NULL, title TEXT, hadithCount INTEGER NOT NULL, UNIQUE(collectionId, bookNumber));
CREATE TABLE chapter(id INTEGER PRIMARY KEY, bookId INTEGER NOT NULL, babId REAL NOT NULL,
  position INTEGER NOT NULL, number TEXT, title TEXT NOT NULL, UNIQUE(bookId, babId));
CREATE TABLE hadith(id INTEGER PRIMARY KEY, collectionId TEXT NOT NULL, bookId INTEGER NOT NULL,
  chapterId INTEGER NOT NULL, position INTEGER NOT NULL, numberInBook INTEGER NOT NULL,
  hadithNumber TEXT NOT NULL, primaryChain INTEGER, sourceUpdatedAt TEXT);
CREATE INDEX hadith_book ON hadith(bookId, numberInBook);
CREATE INDEX hadith_chapter ON hadith(chapterId);
CREATE UNIQUE INDEX hadith_order ON hadith(collectionId, position);
CREATE TABLE hadith_section(hadithId INTEGER NOT NULL, idx INTEGER NOT NULL, kind TEXT NOT NULL,
  text TEXT NOT NULL, PRIMARY KEY(hadithId, idx));
CREATE TABLE grade(hadithId INTEGER NOT NULL, idx INTEGER NOT NULL, gradedBy TEXT, grade TEXT NOT NULL,
  PRIMARY KEY(hadithId, idx));
CREATE TABLE narrator(id INTEGER PRIMARY KEY, name TEXT NOT NULL, isCompanion INTEGER NOT NULL,
  hadithCount INTEGER NOT NULL);
CREATE TABLE chain(hadithId INTEGER NOT NULL, chainIndex INTEGER NOT NULL, sectionIdx INTEGER NOT NULL,
  reachesCompanion INTEGER NOT NULL, PRIMARY KEY(hadithId, chainIndex));
CREATE TABLE chain_link(hadithId INTEGER NOT NULL, chainIndex INTEGER NOT NULL, orderIndex INTEGER NOT NULL,
  narratorId INTEGER NOT NULL, role TEXT NOT NULL, term TEXT, coNarrator INTEGER NOT NULL,
  shownName TEXT NOT NULL, gapText TEXT NOT NULL, PRIMARY KEY(hadithId, chainIndex, orderIndex));
CREATE INDEX chain_link_narrator ON chain_link(narratorId);
"""


def load_titles() -> dict:
    if TITLES.exists():
        return json.loads(TITLES.read_text(encoding="utf-8")).get("collections", {})
    return {}


def write_library(hadiths: list[Hadith], out: Path, source: dict, titles: dict) -> dict:
    """Writes the database and returns the numbers the report needs."""
    out.parent.mkdir(parents=True, exist_ok=True)
    tmp = out.with_suffix(".tmp")
    if tmp.exists():
        tmp.unlink()
    db = sqlite3.connect(tmp)
    db.executescript(SCHEMA)

    by_collection: dict[str, list[Hadith]] = collections.defaultdict(list)
    for h in hadiths:
        by_collection[h.collection].append(h)

    names: dict[int, str] = {}
    first_shown: dict[int, str] = {}
    companions: set[int] = set()
    counts: collections.Counter = collections.Counter()
    for h in hadiths:
        for nid, name in h.names.items():
            names.setdefault(nid, name)
        seen = set()
        for chain in h.chains:
            for link in chain.links:
                first_shown.setdefault(link.narrator_id, link.shown_name)
                if link.role == "sahabi":
                    companions.add(link.narrator_id)
                seen.add(link.narrator_id)
        counts.update(seen)

    book_id = chapter_id = 0
    missing_titles: list[str] = []
    for c_pos, name in enumerate(sorted(by_collection, key=collection_key), start=1):
        rows = by_collection[name]
        c_titles = titles.get(name, {})
        if not c_titles.get("title"):
            missing_titles.append(name)
        has_chains = any(h.chains for h in rows)
        db.execute("INSERT INTO collection VALUES(?,?,?,?,?)", (name, c_pos, c_titles.get("title"), int(has_chains), len(rows)))
        books: dict[str, list[Hadith]] = collections.defaultdict(list)
        for h in rows:
            books[h.book_number].append(h)
        position = 0
        for b_pos, number in enumerate(sorted(books, key=book_key), start=1):
            book_id += 1
            in_book = sorted(books[number], key=lambda h: h.id)
            b_title = c_titles.get("books", {}).get(number)
            if not b_title:
                missing_titles.append(f"{name}/{number}")
            db.execute("INSERT INTO book VALUES(?,?,?,?,?,?)", (book_id, name, number, b_pos, b_title, len(in_book)))
            chapters: dict[float, int] = {}
            for bab in sorted({h.bab_id for h in in_book}):
                chapter_id += 1
                chapters[bab] = chapter_id
                first = next(h for h in in_book if h.bab_id == bab)
                db.execute("INSERT INTO chapter VALUES(?,?,?,?,?,?)",
                           (chapter_id, book_id, bab, len(chapters), first.chapter_number, first.chapter_title))
            for n, h in enumerate(in_book, start=1):
                position += 1
                db.execute("INSERT INTO hadith VALUES(?,?,?,?,?,?,?,?,?)",
                           (h.id, name, book_id, chapters[h.bab_id], position, n, h.hadith_number, h.primary_chain, h.updated_at))
                db.executemany("INSERT INTO hadith_section VALUES(?,?,?,?)",
                               [(h.id, i, kind, text) for i, (kind, text) in enumerate(h.sections)])
                db.executemany("INSERT INTO grade VALUES(?,?,?,?)",
                               [(h.id, i, by, grade) for i, (by, grade) in enumerate(h.grades)])
                for ci, chain in enumerate(h.chains):
                    db.execute("INSERT INTO chain VALUES(?,?,?,?)", (h.id, ci, chain.section_idx, int(chain.reaches_companion)))
                    db.executemany("INSERT INTO chain_link VALUES(?,?,?,?,?,?,?,?,?)", [
                        (h.id, ci, oi, l.narrator_id, l.role, l.term, int(l.co_narrator), l.shown_name, l.gap_text)
                        for oi, l in enumerate(chain.links)
                    ])

    nameless = sorted(nid for nid in counts if nid not in names)
    db.executemany("INSERT INTO narrator VALUES(?,?,?,?)", [
        (nid, names.get(nid) or first_shown[nid], int(nid in companions), counts[nid]) for nid in sorted(counts)
    ])
    meta = {
        "schemaVersion": str(SCHEMA_VERSION),
        "generatedBy": "tools/import_sunnah.py",
        "source": DUMP_URL,
        "sourceSha256": source["sha256"],
        "sourceMaxUpdatedAt": source.get("maxUpdatedAt", ""),
        "attribution": "sunnah.com",
    }
    db.executemany("INSERT INTO meta VALUES(?,?)", sorted(meta.items()))
    db.commit()
    db.execute("VACUUM")
    db.close()
    os.replace(tmp, out)
    return {"missing_titles": missing_titles, "nameless": nameless}


# ------------------------------------------------------------------------------------------------- the audit


def audit(path: Path) -> list[str]:
    """Broken invariants of a built library; empty when it is sound."""
    db = sqlite3.connect(path)
    q = lambda sql: db.execute(sql).fetchall()
    problems: list[str] = []
    checks = {
        "hadith without a section": "SELECT id FROM hadith h WHERE NOT EXISTS (SELECT 1 FROM hadith_section s WHERE s.hadithId=h.id) LIMIT 5",
        "hadith in a missing book": "SELECT id FROM hadith WHERE bookId NOT IN (SELECT id FROM book) LIMIT 5",
        "hadith in a missing chapter": "SELECT id FROM hadith WHERE chapterId NOT IN (SELECT id FROM chapter) LIMIT 5",
        "chapter of another book": "SELECT h.id FROM hadith h JOIN chapter c ON c.id=h.chapterId WHERE c.bookId<>h.bookId LIMIT 5",
        "empty section": "SELECT hadithId FROM hadith_section WHERE trim(text)='' LIMIT 5",
        "markup left in a section": "SELECT hadithId FROM hadith_section WHERE text GLOB '*[[]narrator*' OR text GLOB '*[[]matn]*' OR text GLOB '*[[]prematn]*' OR text GLOB '*<a *' LIMIT 5",
        "link to a missing narrator": "SELECT hadithId FROM chain_link WHERE narratorId NOT IN (SELECT id FROM narrator) LIMIT 5",
        "link of a missing chain": "SELECT l.hadithId FROM chain_link l LEFT JOIN chain c ON c.hadithId=l.hadithId AND c.chainIndex=l.chainIndex WHERE c.hadithId IS NULL LIMIT 5",
        "chain without links": "SELECT c.hadithId FROM chain c WHERE NOT EXISTS (SELECT 1 FROM chain_link l WHERE l.hadithId=c.hadithId AND l.chainIndex=c.chainIndex) LIMIT 5",
        "primary chain that does not reach the Companion": "SELECT h.id FROM hadith h JOIN chain c ON c.hadithId=h.id AND c.chainIndex=h.primaryChain WHERE c.reachesCompanion=0 LIMIT 5",
        "co-narrator opening a chain": "SELECT hadithId FROM chain_link WHERE orderIndex=0 AND coNarrator=1 LIMIT 5",
        "narrator with an empty name": "SELECT id FROM narrator WHERE trim(name)='' LIMIT 5",
    }
    for label, sql in checks.items():
        rows = q(sql)
        if rows:
            problems.append(f"{label}: e.g. {[r[0] for r in rows]}")
    for (cid,) in q("SELECT id FROM collection"):
        positions = [p for (p,) in q(f"SELECT position FROM hadith WHERE collectionId='{cid}' ORDER BY position")]
        if positions != list(range(1, len(positions) + 1)):
            problems.append(f"{cid}: hadith positions are not 1..{len(positions)}")
    for (bid,) in q("SELECT id FROM book"):
        numbers = [n for (n,) in q(f"SELECT numberInBook FROM hadith WHERE bookId={bid} ORDER BY numberInBook")]
        if numbers != list(range(1, len(numbers) + 1)):
            problems.append(f"book {bid}: numbers in book are not 1..{len(numbers)}")
    db.close()
    return problems


# ------------------------------------------------------------------------------------------------- the report


def report(hadiths: list[Hadith], out: Path, written: dict, source: dict) -> str:
    lines = [
        "# sunnah.com import report", "",
        f"Source `{DUMP_URL}`, sha256 `{source['sha256']}`, rows {source['rows']}, last change {source.get('maxUpdatedAt')}.",
        f"Database `{out.relative_to(ROOT) if out.is_relative_to(ROOT) else out}`, {out.stat().st_size / 1e6:.1f} MB.", "",
        "| collection | hadiths | split isnad/matn | with chains | primary chain reaches the Companion | links | links without a term |",
        "|---|---:|---:|---:|---:|---:|---:|",
    ]
    by_collection: dict[str, list[Hadith]] = collections.defaultdict(list)
    for h in hadiths:
        by_collection[h.collection].append(h)
    gaps: collections.Counter = collections.Counter()
    for name in sorted(by_collection, key=collection_key):
        rows = by_collection[name]
        split = sum(1 for h in rows if any(k == "isnad" for k, _ in h.sections))
        with_chains = sum(1 for h in rows if h.chains)
        primary = sum(1 for h in rows if h.primary_chain is not None)
        links = [l for h in rows for c in h.chains for l in c.links]
        no_term = [l for l in links if l.term is None and not l.co_narrator]
        lines.append(f"| {name} | {len(rows)} | {split} | {with_chains} | {primary} | {len(links)} | {len(no_term)} |")
    terms: collections.Counter = collections.Counter(
        l.term for h in hadiths for c in h.chains for l in c.links if l.term
    )
    co = sum(1 for h in hadiths for c in h.chains for l in c.links if l.co_narrator)
    tahwil = sum(1 for h in hadiths if len(h.chains) > 1)
    lines += [
        "",
        f"Narrators: {len({l.narrator_id for h in hadiths for c in h.chains for l in c.links})}; "
        f"co-narrators (joined by «و»): {co}; hadiths with more than one chain: {tahwil}.",
        "", "Transmission terms: " + ", ".join(f"{t} {n}" for t, n in terms.most_common()), "",
    ]
    if written["missing_titles"]:
        shown = ", ".join(written["missing_titles"][:20])
        more = len(written["missing_titles"]) - 20
        lines.append(f"Missing titles ({len(written['missing_titles'])}): {shown}{f' and {more} more' if more > 0 else ''}."
                     " Run `titles` (needs SUNNAH_API_KEY), then build again.")
    if written["nameless"]:
        lines.append(f"Narrators without a canonical name (shown name used): {len(written['nameless'])}.")
    return "\n".join(lines) + "\n"


# ------------------------------------------------------------------------------------------------- the commands


def sha256_of(path: Path) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            h.update(block)
    return h.hexdigest()


def load_hadiths(dump: Path) -> tuple[list[Hadith], int, str]:
    text = read_text(dump)
    columns = table_columns(text)
    if tuple(columns) != COLUMNS:
        raise SystemExit(f"the dump's columns changed: {columns}")
    rows = parse_values(text)
    bad = [r for r in rows if len(r) != len(COLUMNS)]
    if bad:
        raise SystemExit(f"{len(bad)} rows do not have {len(COLUMNS)} values")
    dicts = [dict(zip(COLUMNS, r)) for r in rows]
    ids = collections.Counter(int(r["arabicURN"]) for r in dicts)
    dup = [i for i, n in ids.items() if n > 1]
    if dup:
        raise SystemExit(f"duplicate arabicURN: {dup[:5]}")
    max_updated = max((r["last_updated"] or "") for r in dicts)
    return [to_hadith(r) for r in dicts], len(dicts), max_updated


def cmd_build(args: argparse.Namespace) -> int:
    dump = Path(args.dump)
    digest = sha256_of(dump)
    pinned = json.loads(SOURCE.read_text(encoding="utf-8")) if SOURCE.exists() else None
    if pinned and pinned["sha256"] != digest and not args.accept_new_source:
        print(f"{dump} is not the pinned dump (sha256 {digest}, pinned {pinned['sha256']}).\n"
              "If it is a newer download, build again with --accept-new-source to pin it.", file=sys.stderr)
        return 1
    if not pinned and not args.accept_new_source:
        print("No dump is pinned yet; build with --accept-new-source to pin this one.", file=sys.stderr)
        return 1
    hadiths, rows, max_updated = load_hadiths(dump)
    source = {"url": DUMP_URL, "sha256": digest, "rows": rows, "maxUpdatedAt": max_updated,
              "note": "Downloaded by hand in a browser (the URL sits behind a browser check). Refresh monthly."}
    if source != pinned:
        DATA.mkdir(parents=True, exist_ok=True)
        SOURCE.write_text(json.dumps(source, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    out = Path(args.out)
    written = write_library(hadiths, out, source, load_titles())
    problems = audit(out)
    text = report(hadiths, out, written, source)
    if problems:
        text += "\n## Broken invariants\n" + "\n".join(f"- {p}" for p in problems) + "\n"
    out.with_name("report.md").write_text(text, encoding="utf-8")
    sys.stdout.reconfigure(encoding="utf-8")
    print(text)
    return 1 if problems else 0


def cmd_audit(args: argparse.Namespace) -> int:
    problems = audit(Path(args.db))
    for p in problems:
        print(p)
    print("sound" if not problems else f"{len(problems)} broken invariant(s)")
    return 1 if problems else 0


MAX_REQUESTS = 40          # the whole titles run needs about 17; never more than this
_requests_made = 0


def api_get(path: str, key: str) -> dict:
    """One GET, paced to 2 a second (the key allows 5), at most MAX_REQUESTS a run, retrying only on HTTP 429."""
    global _requests_made
    request = urllib.request.Request(f"{API}{path}", headers={"X-API-Key": key, "User-Agent": "library-import/1"})
    for attempt in range(3):
        if _requests_made >= MAX_REQUESTS:
            raise SystemExit(f"stopped: {MAX_REQUESTS} requests made, the most this command may make")
        _requests_made += 1
        try:
            with urllib.request.urlopen(request, timeout=30) as response:
                return json.loads(response.read().decode("utf-8"))
        except urllib.error.HTTPError as e:
            if e.code in (401, 403):
                raise SystemExit(f"GET {path}: HTTP {e.code}, the key was refused (check SUNNAH_API_KEY)")
            if e.code == 429 and attempt < 2:
                time.sleep(5 * (attempt + 1))
                continue
            raise SystemExit(f"GET {path}: HTTP {e.code}")
        finally:
            time.sleep(0.5)
    raise SystemExit(f"GET {path}: still refused after retries")


def api_pages(path: str, key: str) -> list[dict]:
    items: list[dict] = []
    page = 1
    while True:
        body = api_get(f"{path}?limit=100&page={page}", key)
        data = body.get("data", [])
        items += data
        if not data or not body.get("next") or len(data) < 100:
            return items
        page += 1


def arabic(entries: list[dict], field_name: str) -> str | None:
    for entry in entries or []:
        if entry.get("lang") == "ar" and (entry.get(field_name) or "").strip():
            return clean(entry[field_name])
    return None


def cmd_titles(args: argparse.Namespace) -> int:
    key = os.environ.get("SUNNAH_API_KEY", "").strip()
    if not key:
        print("Set the environment variable SUNNAH_API_KEY to the sunnah.com API key first.", file=sys.stderr)
        return 1
    if not DEFAULT_OUT.exists():
        print(f"Build the library first ({DEFAULT_OUT.relative_to(ROOT)}): titles are fetched only for its collections.",
              file=sys.stderr)
        return 1
    db = sqlite3.connect(DEFAULT_OUT)
    wanted = [c for (c,) in db.execute("SELECT id FROM collection ORDER BY position")]
    db.close()
    listed = {c["name"]: c for c in api_pages("/collections", key)}
    result: dict = {}
    for name in wanted:
        if name not in listed:
            print(f"  {name}: not listed by the API, left without titles")
            continue
        books = {b["bookNumber"]: arabic(b.get("book"), "name") for b in api_pages(f"/collections/{name}/books", key)}
        result[name] = {"title": arabic(listed[name].get("collection"), "title"), "books": books}
    DATA.mkdir(parents=True, exist_ok=True)
    TITLES.write_text(json.dumps({"source": f"{API}/collections", "collections": result},
                                 ensure_ascii=False, indent=1, sort_keys=True) + "\n", encoding="utf-8")
    print(f"{len(result)} collections, {sum(len(c['books']) for c in result.values())} books, "
          f"{_requests_made} requests -> {TITLES.relative_to(ROOT)}")
    return 0


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    sub = parser.add_subparsers(dest="command", required=True)
    sub.add_parser("titles", help="fetch collection and book titles from the API")
    b = sub.add_parser("build", help="build the library database from the dump")
    b.add_argument("dump", help="path to HadithTable.sql.gz")
    b.add_argument("--out", default=str(DEFAULT_OUT))
    b.add_argument("--accept-new-source", action="store_true", help="pin this dump when it differs from the pinned one")
    a = sub.add_parser("audit", help="check a built database")
    a.add_argument("db", nargs="?", default=str(DEFAULT_OUT))
    args = parser.parse_args(argv)
    return {"titles": cmd_titles, "build": cmd_build, "audit": cmd_audit}[args.command](args)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
