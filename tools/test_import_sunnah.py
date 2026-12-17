"""Tests for tools/import_sunnah.py on small hand-made rows (no dump, no network).

Run: python -I tools/test_import_sunnah.py
"""
import gzip
import importlib.util
import json
import sqlite3
import sys
import tempfile
import unittest
from pathlib import Path

_spec = importlib.util.spec_from_file_location("import_sunnah", Path(__file__).resolve().parent / "import_sunnah.py")
imp = importlib.util.module_from_spec(_spec)
sys.modules["import_sunnah"] = imp
_spec.loader.exec_module(imp)


def narrator(nid, role, tooltip, shown):
    return f'[narrator id="{nid}" role="{role}" tooltip="{tooltip}"]{shown}[/narrator]'


def row(urn, text, collection="bukhari", book="1", bab="1.00", number="1", grade="صحيح", chapter="باب"):
    values = dict.fromkeys(imp.COLUMNS, "")
    values.update(collection=collection, bookNumber=book, babID=bab, hadithNumber=number, ourHadithNumber="1",
                  arabicURN=str(urn), arabicText=text, arabicgrade1=grade, arabicBabName=chapter,
                  arabicBabNumber="1", last_updated=None)
    return values


BUKHARI_1 = (
    "[prematn]حَدَّثَنَا " + narrator(4698, "first", "الحميدي عبد الله بن الزبير", "الْحُمَيْدِيُّ")
    + "، قَالَ حَدَّثَنَا " + narrator(3443, "chain", "سفيان بن عيينة الهلالي", "سُفْيَانُ")
    + "، أَنَّهُ سَمِعَ " + narrator(5719, "chain", "علقمة بن وقاص العتواري", "عَلْقَمَةَ")
    + "، يَقُولُ سَمِعْتُ " + narrator(5913, "sahabi", "عمر بن الخطاب العدوي", "عُمَرَ")
    + " يَقُولُ ‏\"‏ [/prematn][matn]إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ ‏\"[/matn]‏‏.‏"
)


class TermTest(unittest.TestCase):
    def test_last_known_term_wins(self):
        self.assertEqual(imp.transmission_term("، قَالَ حَدَّثَنَا "), "حدثنا")
        self.assertEqual(imp.transmission_term("، يَقُولُ سَمِعْتُ "), "سمعت")
        self.assertEqual(imp.transmission_term(" ح وَحَدَّثَنَا "), "حدثنا")
        self.assertEqual(imp.transmission_term("، عَنِ "), "عن")

    def test_unknown_gap_has_no_term(self):
        self.assertIsNone(imp.transmission_term("، سَأَلْتُ "))
        self.assertIsNone(imp.transmission_term(""))


class CleanTest(unittest.TestCase):
    def test_markup_goes_and_words_stay(self):
        text = 'قَالَ ' + narrator(1, "chain", "x", "زُهَيْرٌ") + ' [place]بِمَكَّةَ [/place]<a href="/bukhari/1">رواه</a>‏'
        self.assertEqual(imp.clean(text), "قَالَ زُهَيْرٌ بِمَكَّةَ رواه")

    def test_breaks_become_lines(self):
        self.assertEqual(imp.clean("أ<br>ب<p>ج</p>"), "أ\nب\nج")


class HadithTest(unittest.TestCase):
    def test_sections_chain_terms_and_companion(self):
        h = imp.to_hadith(row(100010, BUKHARI_1))
        self.assertEqual([k for k, _ in h.sections], ["isnad", "matn"])
        self.assertTrue(h.sections[1][1].startswith("إِنَّمَا"))
        self.assertEqual(len(h.chains), 1)
        links = h.chains[0].links
        self.assertEqual([l.narrator_id for l in links], [4698, 3443, 5719, 5913])
        self.assertEqual([l.term for l in links], ["حدثنا", "حدثنا", "سمع", "سمعت"])
        self.assertEqual(h.primary_chain, 0)
        self.assertEqual(h.names[5913], "عمر بن الخطاب العدوي")
        self.assertEqual(h.grades, [(None, "صحيح")])

    def test_co_narrator_joined_by_wa_stays_on_the_line(self):
        text = ("[prematn]أَخْبَرَنَا " + narrator(1, "first", "أ", "أَحْمَدُ") + "، أَخْبَرَنَا "
                + narrator(6641, "chain", "الليث بن سعد الفهمي", "لَيْثٌ") + "، "
                + narrator(5033, "chain", "عبد الله بن لهيعة الحضرمي", "وَابْنُ لَهِيعَةَ") + " عَنْ "
                + narrator(9, "sahabi", "ص", "صَحَابِيٍّ") + " قَالَ[/prematn][matn]نص[/matn]")
        links = imp.to_hadith(row(1, text)).chains[0].links
        self.assertEqual([l.co_narrator for l in links], [False, False, True, False])
        self.assertIsNone(links[2].term)
        self.assertEqual(links[2].shown_name, "ابْنُ لَهِيعَةَ")
        self.assertEqual(links[3].term, "عن")

    def test_two_teachers_marked_first_and_joined_by_wa_are_one_chain(self):
        text = ("[prematn]حَدَّثَنَا " + narrator(1, "first", "قتيبة", "قُتَيْبَةُ") + "، "
                + narrator(2, "first", "ابن رمح", "وَابْنُ رُمْحٍ") + " عَنِ "
                + narrator(3, "sahabi", "ص", "صَحَابِيٍّ") + "[/prematn][matn]نص[/matn]")
        h = imp.to_hadith(row(1, text))
        self.assertEqual(len(h.chains), 1)
        self.assertTrue(h.chains[0].links[1].co_narrator)

    def test_tahwil_starts_a_new_chain_and_the_primary_reaches_the_companion(self):
        text = ("[prematn]حَدَّثَنَا " + narrator(1, "first", "أ", "أ") + " عَنْ " + narrator(2, "chain", "ب", "ب")
                + " ح وَحَدَّثَنَا " + narrator(3, "first", "ج", "ج") + " حَدَّثَنَا " + narrator(2, "chain", "ب", "ب")
                + " عَنْ " + narrator(4, "sahabi", "د", "د") + "[/prematn][matn]نص[/matn]")
        h = imp.to_hadith(row(1, text))
        self.assertEqual([[l.narrator_id for l in c.links] for c in h.chains], [[1, 2], [3, 2, 4]])
        self.assertEqual(h.chains[1].links[0].term, "حدثنا")
        self.assertEqual(h.primary_chain, 1)

    def test_people_inside_the_matn_and_note_are_not_narrators(self):
        text = (BUKHARI_1.replace("[/matn]", narrator(77, "chain", "x", "رَجُلٌ") + "[/matn]")
                + "[postmatn]قَالَ أَبُو عِيسَى وَفِي الْبَابِ عَنْ " + narrator(88, "chain", "y", "فُلاَنٍ") + "[/postmatn]")
        h = imp.to_hadith(row(1, text))
        ids = [l.narrator_id for c in h.chains for l in c.links]
        self.assertNotIn(77, ids)
        self.assertNotIn(88, ids)
        self.assertEqual([k for k, _ in h.sections], ["isnad", "matn", "note"])

    def test_row_without_isnad_takes_its_chain_from_the_note(self):
        text = "[postmatn]وَحَدَّثَنَا " + narrator(5, "first", "هـ", "هـ") + " بِهَذَا الإِسْنَادِ مِثْلَهُ[/postmatn]"
        h = imp.to_hadith(row(1, text))
        self.assertEqual([l.narrator_id for l in h.chains[0].links], [5])
        self.assertIsNone(h.primary_chain)

    def test_row_without_markup_is_one_text_section_without_chains(self):
        h = imp.to_hadith(row(1, "عَنْ أَبِي هُرَيْرَةَ قَالَ قَالَ رَسُولُ اللَّهِ", collection="riyadussalihin"))
        self.assertEqual(h.sections, [("text", "عَنْ أَبِي هُرَيْرَةَ قَالَ قَالَ رَسُولُ اللَّهِ")])
        self.assertEqual(h.chains, [])

    def test_graded_by_list(self):
        grades = imp.parse_grades('[{"graded_by": "الألباني", "grade": "صَحِيح", "priority": 50}]')
        self.assertEqual(grades, [("الألباني", "صَحِيح")])
        self.assertEqual(imp.parse_grades(""), [])


class DumpTest(unittest.TestCase):
    def test_values_with_escapes_and_nulls(self):
        text = ("LOCK TABLES `HadithTable` WRITE;\nINSERT INTO `HadithTable` VALUES \n"
                "('a','it\\'s',NULL,1.00),\n('b','x\\ny',NULL,2.00);\nUNLOCK TABLES;")
        self.assertEqual(imp.parse_values(text), [("a", "it's", None, "1.00"), ("b", "x\ny", None, "2.00")])

    def test_book_order(self):
        self.assertEqual(sorted(["35b", "10", "introduction", "35", "2"], key=imp.book_key),
                         ["introduction", "2", "10", "35", "35b"])


class LibraryTest(unittest.TestCase):
    def test_written_library_is_sound(self):
        rows = [
            row(30, BUKHARI_1, book="2", bab="2.00", number="3"),
            row(10, BUKHARI_1, book="1", bab="1.00", number="1"),
            row(20, BUKHARI_1, book="1", bab="2.00", number="2"),
            row(40, "نص بلا إسناد", collection="hisn", grade=""),
        ]
        hadiths = [imp.to_hadith(r) for r in rows]
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp) / "catalog.sqlite"
            written = imp.write_library(hadiths, out, {"sha256": "x"}, {"bukhari": {"title": "صحيح البخاري", "books": {"1": "كتاب"}}})
            self.assertEqual(imp.audit(out), [])
            db = sqlite3.connect(out)
            self.assertEqual(db.execute("SELECT id, position, numberInBook FROM hadith WHERE collectionId='bukhari' ORDER BY position").fetchall(),
                             [(10, 1, 1), (20, 2, 2), (30, 3, 1)])
            self.assertEqual(db.execute("SELECT id, position FROM collection ORDER BY position").fetchall(), [("bukhari", 1), ("hisn", 2)])
            self.assertEqual(db.execute("SELECT name, isCompanion, hadithCount FROM narrator WHERE id=5913").fetchone(),
                             ("عمر بن الخطاب العدوي", 1, 3))
            db.close()
            self.assertIn("bukhari/2", written["missing_titles"])
            self.assertIn("hisn", written["missing_titles"])


class SearchFormTest(unittest.TestCase):
    def test_same_words_as_the_app(self):
        vectors = json.loads((imp.ROOT / "app" / "src" / "test" / "resources" / "arabic_search_vectors.json")
                             .read_text(encoding="utf-8"))["vectors"]
        for v in vectors:
            self.assertEqual(imp.normalize(v["text"]), v["normalized"], v["text"])
            self.assertEqual(imp.search_tokens(v["text"]), v["tokens"], v["text"])


class PackTest(unittest.TestCase):
    def test_packed_file_is_rooms_and_searchable(self):
        schema = imp.latest_room_schema()
        spec = json.loads(schema.read_text(encoding="utf-8"))["database"]
        hadiths = [imp.to_hadith(row(10, BUKHARI_1)), imp.to_hadith(row(20, "نص بلا إسناد", collection="hisn"))]
        with tempfile.TemporaryDirectory() as tmp:
            built, packed = Path(tmp) / "catalog.sqlite", Path(tmp) / "library.db"
            imp.write_library(hadiths, built, {"sha256": "x"}, {})
            result = imp.pack(built, packed, schema)
            self.assertEqual(result["counts"]["hadith"], 2)
            db = sqlite3.connect(packed)
            self.assertEqual(db.execute("PRAGMA user_version").fetchone()[0], spec["version"])
            self.assertEqual(db.execute("SELECT identity_hash FROM room_master_table").fetchone()[0], spec["identityHash"])
            match = lambda q: [r[0] for r in db.execute("SELECT docid FROM hadith_search WHERE hadith_search MATCH ?", (q,))]
            self.assertEqual(match("الاعمال"), [10])
            self.assertEqual(match("بالني*"), [10])
            self.assertEqual(match("اسناد"), [20])
            self.assertEqual(match("الحميدي انما"), [10])
            db.close()


if __name__ == "__main__":
    unittest.main()
