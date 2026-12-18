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


class FortyLinkTest(unittest.TestCase):
    """The chain each of the Forty borrows from the six books (D-035)."""

    FORTY_1 = ('عَنْ أَمِيرِ الْمُؤْمِنِينَ أَبِي حَفْصٍ عُمَرَ بْنِ الْخَطَّابِ رَضِيَ اللهُ عَنْهُ قَالَ: سَمِعْتُ رَسُولَ اللَّهِ '
               'صلى الله عليه وسلم يَقُولُ: " إنَّمَا الْأَعْمَالُ بِالنِّيَّاتِ". <a href="/bukhari/1/1">[رَوَاهُ الْبُخَارِيُّ]</a>')

    def forty(self, text, number="1", english=""):
        r = row(1500010, text, collection="forty", number=number)
        r["englishText"] = english
        return r

    def test_his_wording_is_the_prophets_words_without_the_takhrij(self):
        self.assertEqual(["انما", "الاعمال", "بالنيات"], imp.nawawi_wording(self.FORTY_1))

    def test_score_is_his_words_found_in_order(self):
        self.assertEqual(1.0, imp.wording_score(["انما", "الاعمال"], ["قال", "انما", "الاعمال", "بالنيات"]))
        self.assertEqual(0.5, imp.wording_score(["انما", "الاعمال"], ["الاعمال"]))
        self.assertEqual(0.0, imp.wording_score([], ["الاعمال"]))

    def test_the_companion_he_names(self):
        umar = imp.companion_opening(self.FORTY_1)
        self.assertTrue(imp.same_companion("عمر بن الخطاب العدوي", umar))
        self.assertFalse(imp.same_companion("عبد الله بن عمر العدوي", umar))
        ibn_umar = imp.companion_opening("عَنْ أَبِي عَبْدِ الرَّحْمَنِ عَبْدِ اللَّهِ بْنِ عُمَرَ بْنِ الْخَطَّابِ رَضِيَ اللَّهُ عَنْهُمَا قَالَ")
        self.assertTrue(imp.same_companion("عبد الله بن عمر العدوي", ibn_umar))
        self.assertFalse(imp.same_companion("عمر بن الخطاب العدوي", ibn_umar))  # «بن عمر» is his father
        self.assertTrue(imp.same_companion("عبد الله بن العباس القرشي", imp.companion_opening("عَنْ ابْنِ عَبَّاسٍ رَضِيَ اللهُ عَنْهُمَا")))
        self.assertTrue(imp.same_companion("أبو هريرة الدوسي", imp.companion_opening("عَنْ أَبِي هُرَيْرَةَ رَضِيَ اللهُ عَنْهُ")))
        self.assertTrue(imp.same_companion("نواس بن سمعان الكلابي", imp.companion_opening("عَنْ النَّوَّاسِ بْنِ سَمْعَانَ رَضِيَ اللهُ عَنْهُ")))
        self.assertFalse(imp.same_companion("عبد الله بن العباس القرشي",
                                            imp.companion_opening("عَنْ أَبِي سَعِيدٍ سَعْدِ بْنِ مَالِكِ بْنِ سِنَانٍ الْخُدْرِيِّ رَضِيَ اللهُ عَنْهُ")))

    def test_a_link_is_resolved_by_book_and_number_in_it_and_one_that_resolves_to_nothing_stops(self):
        bukhari = row(10, BUKHARI_1)
        tier, found = imp.forty_candidates(self.forty(self.FORTY_1), {("bukhari", "1", "1"): bukhari}, {})
        self.assertEqual(("link", [bukhari]), (tier, found))
        with self.assertRaises(SystemExit):
            imp.forty_candidates(self.forty(self.FORTY_1), {}, {})

    def test_without_a_link_his_numbered_takhrij_is_read(self):
        text = 'عَنْ أَبِي هُرَيْرَةَ قَالَ: "مِنْ حُسْنِ إسْلَامِ الْمَرْءِ". رَوَاهُ التِّرْمِذِيُّ [رقم: 2318]، ابن ماجه [رقم:3976].'
        t, i = row(20, "x", collection="tirmidhi", number="2318"), row(21, "y", collection="ibnmajah", number="3976")
        tier, found = imp.forty_candidates(self.forty(text), {}, {("tirmidhi", "2318"): t, ("ibnmajah", "3976"): i})
        self.assertEqual("takhrij", tier)
        self.assertEqual([20, 21], [int(r["arabicURN"]) for r in found])
        _, see = imp.forty_candidates(self.forty("قَالَ: \"لَا ضَرَرَ\". رَوَاهُ ابْنُ مَاجَهْ [راجع رقم:2341]"), {},
                                      {("ibnmajah", "2341"): t})
        self.assertTrue(see[0]["_see"])

    def test_the_narration_whose_wording_he_quotes_is_taken(self):
        entries = imp.link_forty([self.forty(self.FORTY_1), row(10, BUKHARI_1)])
        self.assertEqual(1, len(entries))
        e = entries[0]
        self.assertEqual(("auto", 10, "bukhari 1", "link"), (e["status"], e["source"], e["ref"], e["tier"]))
        self.assertTrue(e["candidates"][0]["sameCompanion"])

    def test_another_companion_or_other_words_are_not_taken(self):
        other = self.FORTY_1.replace("أَبِي حَفْصٍ عُمَرَ بْنِ الْخَطَّابِ", "أَبِي ذَرٍّ")
        self.assertEqual("review", imp.link_forty([self.forty(other), row(10, BUKHARI_1)])[0]["status"])
        words = self.FORTY_1.replace("إنَّمَا الْأَعْمَالُ بِالنِّيَّاتِ", "الدِّينُ النَّصِيحَةُ لِلَّهِ وَلِرَسُولِهِ")
        e = imp.link_forty([self.forty(words), row(10, BUKHARI_1)])[0]
        self.assertEqual(("none", None), (e["status"], e["source"]))

    def test_a_taken_link_gives_the_forty_hadith_its_sources_chain(self):
        entries = [{"forty": 1, "source": 10, "status": "auto", "accepted": None},
                   {"forty": 2, "source": 20, "status": "review", "accepted": None},
                   {"forty": 3, "source": 30, "status": "review", "accepted": True},
                   {"forty": 4, "source": None, "status": "none", "accepted": None}]
        self.assertEqual([(1, 10), (3, 30)], imp.borrowed_links(entries))
        forty, source = imp.to_hadith(self.forty(self.FORTY_1)), imp.to_hadith(row(10, BUKHARI_1))
        self.assertEqual(1, imp.borrow_chains([forty, source], [(forty.id, 10)]))
        self.assertEqual(10, forty.chain_from)
        self.assertEqual([l.narrator_id for l in source.chains[0].links], [l.narrator_id for l in forty.chains[0].links])
        self.assertEqual(0, forty.primary_chain)
        self.assertEqual("عمر بن الخطاب العدوي", forty.names[5913])
        with self.assertRaises(SystemExit):  # it has a chain now
            imp.borrow_chains([forty, source], [(forty.id, 10)])
        with self.assertRaises(SystemExit):
            imp.borrow_chains([source], [(99, 10)])
        self.assertEqual(0, imp.borrow_chains([source], [(99, 10)], partial=True))

    def test_the_owners_decision_stays_while_the_same_narration_is_proposed(self):
        old = [{"forty": 1, "source": 10, "accepted": True}, {"forty": 2, "source": 20, "accepted": False}]
        new = [{"forty": 1, "source": 10, "accepted": None}, {"forty": 2, "source": 21, "accepted": None}]
        self.assertEqual([True, None], [e["accepted"] for e in imp.keep_decisions(new, old)])


if __name__ == "__main__":
    unittest.main()
