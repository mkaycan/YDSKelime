"""Okunuş, sıklık sırası ve satır altı çeviri testleri:  python tools/test_content.py"""
import json
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_words  # noqa: E402
import grammar_cards  # noqa: E402
import grammar_quizzes  # noqa: E402
import interlinear  # noqa: E402
import pos  # noqa: E402
import pronounce  # noqa: E402
import rank  # noqa: E402
import synonyms  # noqa: E402
import usage  # noqa: E402
import yds_exam  # noqa: E402

ROOT = pronounce.ROOT if hasattr(pronounce, "ROOT") else os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
load = lambda *p: json.load(open(os.path.join(ROOT, *p), encoding="utf-8"))  # noqa: E731


class ContentTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.words = load("app", "src", "main", "assets", "words.json")
        cls.raw = load("data", "merged_words.json")

    def test_filled_pronunciations_are_untouched_and_blanks_are_filled(self):
        by_id = {w["id"]: w["pronunciation_tr"] for w in self.words}
        filled = [r for r in self.raw if r["pronunciation"]]
        self.assertEqual(len(filled), 1124)
        for r in filled:
            self.assertEqual(by_id[r["sn"]], r["pronunciation"])
        self.assertTrue(all(p.strip() for p in by_id.values()))

    def test_same_word_always_gets_the_same_reading(self):
        lex = pronounce.load(ROOT)
        for w in ("alleviate", "carry out", "thorough"):
            self.assertEqual(pronounce.pronounce(0, w, *lex), pronounce.pronounce(0, w, *lex))

    def test_rank_keeps_every_word_once(self):
        self.assertEqual(len(self.words), len(self.raw))
        self.assertEqual(sorted(w["frequency_rank"] for w in self.words), list(range(1, len(self.raw) + 1)))

    def test_words_in_several_lists_are_all_in_the_first_thousand(self):
        order = {w["id"]: w["frequency_rank"] for w in self.words}
        multi = [order[r["sn"]] for r in self.raw if len(set(r["sources"])) > 1]
        self.assertEqual(sorted(multi), list(range(1, len(multi) + 1)))
        self.assertLessEqual(len(multi), rank.TOP)

    def test_estimate_only_names_words_of_the_pool(self):
        self.assertEqual(rank.load_estimate() - {r["word"].lower() for r in self.raw}, set())

    def test_yds_priority_ranking_puts_academic_core_ahead_of_everyday_nouns(self):
        by_word = {w["word"].lower(): w["frequency_rank"] for w in self.words}
        self.assertGreaterEqual(len(self.words), 3100)
        # Çekirdek akademik YDS kelimeleri ve yeni yüksek değerli eş anlamlılar günlük somut isimlerden önde gelmeli
        for high_yds in ("decline", "evidence", "change", "cause", "continue", "since"):
            self.assertIn(high_yds, by_word)
            self.assertLess(by_word[high_yds], by_word["airport"], f"{high_yds} airport'tan önde olmalı")
            self.assertLess(by_word[high_yds], by_word["album"], f"{high_yds} album'den önde olmalı")

    def test_segments_cover_the_sentence_in_order(self):
        for w in self.words:
            self.assertEqual("".join(a for a, _ in w["example_glosses"]).replace(" ", ""),
                             w["example_en"].replace(" ", ""), w["id"])
            self.assertTrue(all(b for _, b in w["example_glosses"]), w["id"])

    def test_corrections_are_applied_and_nothing_waits_for_review(self):
        by_id = {w["id"]: w for w in self.words}
        for sn, (turkish, why) in build_words.load_fixes().items():
            self.assertEqual(by_id[sn]["turkish"], build_words.format_turkish_meanings(turkish))
            self.assertTrue(why)
        self.assertEqual([w["id"] for w in self.words if w["needs_review"]], [])

    def test_turkish_meanings_have_no_numbered_prefixes(self):
        import re
        pat = re.compile(r"(?:^|\s)\d+\s*[-.)]\s*")
        bad = [(w["id"], w["turkish"]) for w in self.words if pat.search(w["turkish"])]
        self.assertEqual(bad, [])
        self.assertEqual(build_words.format_turkish_meanings("1- hızlanmak 2- ivme kazanmak"), "hızlanmak, ivme kazanmak")
        self.assertEqual(build_words.format_turkish_meanings("1) Erişim, Giriş 2) Yol"), "Erişim, Giriş, Yol")

    def test_there_is_becomes_one_column(self):
        for text, gloss in (("There is", "var"), ("There is no", "yok"), ("There were", "vardı"), ("There was no", "yoktu")):
            out, _ = interlinear.segments(0, text + " proof.", {"proof": "kanıt"}, "Kanıt.", {}, {})
            self.assertEqual(out, [[text, gloss], ["proof.", "kanıt"]])

    def test_sense_is_chosen_from_the_fluent_translation(self):
        out, missing = interlinear.segments(0, "The bank failed in 1929.", {"bank": "kıyı, banka", "failed": "batmak", "in": "-de"},
                                            "Banka 1929'da battı.", {}, {})
        self.assertEqual(out, [["The", "(belirli)"], ["bank", "banka"], ["failed", "batmak"], ["in", "-de"], ["1929.", "1929"]])
        self.assertEqual(missing, [])

    def test_every_word_has_valid_part_of_speech_and_all_types_exist(self):
        valid = set(pos.VALID)
        seen = set()
        for w in self.words:
            code = w.get("part_of_speech")
            self.assertIn(code, valid, f"id={w['id']} word={w['word']} pos={code}")
            seen.add(code)
        self.assertEqual(seen, valid)
        overrides = pos.load_overrides(ROOT)
        by_id = {w["id"]: w["part_of_speech"] for w in self.words}
        for sn, code in overrides.items():
            self.assertEqual(by_id[sn], code)

    def test_prep_conj_usage_coverage_and_existing_grammar_preserved(self):
        usages = usage.load(ROOT)
        pos_by_id = {w["id"]: w["part_of_speech"] for w in self.words}
        usage.validate(usages, pos_by_id)
        for w in self.words:
            self.assertTrue(w["grammar_note"].strip(), f"mevcut grammar_note boş: id={w['id']}")
            if w["id"] in usages:
                self.assertEqual(w["usage_function"], usages[w["id"]][0])
                self.assertEqual(w["usage_reason"], usages[w["id"]][1])
                self.assertTrue(w["usage_function"].strip())
                self.assertTrue(w["usage_reason"].strip())
            else:
                self.assertNotIn(w["part_of_speech"], ("prep", "conj"))
                self.assertEqual(w["usage_function"], "")
                self.assertEqual(w["usage_reason"], "")

    def test_usage_parser_strictly_rejects_malformed_lines(self):
        for bad in (
            ["301|eksik ayraç"],
            ["301|fazla|ayraç|hatası"],
            ["301||gerekçe var"],
            ["301|işlev var|   "],
            ["abc|işlev|gerekçe"],
            ["301|işlev1|gerekçe1", "301|işlev2|gerekçe2"],
        ):
            with self.assertRaises(ValueError):
                usage.parse_lines(bad)

    def test_yds_exam_bank_is_valid_independent_and_synced_with_asset(self):
        valid_ids = {w["id"] for w in self.words}
        forbidden = [s for w in self.words for s in (w["example_en"], w["example_tr"]) if s]
        gram = load("app", "src", "main", "assets", "grammar_cards.json")
        valid_gids = {t["id"] for t in gram["topics"]}
        src = load("data", "yds_exam_bank.json")
        asset = load("app", "src", "main", "assets", "yds_exam.json")
        self.assertEqual(src, asset)
        cl_n, pc_n, cp_n, cpq_n, tr_n, rs_n, pg_n, pq_n = yds_exam.validate(asset, valid_ids, forbidden, valid_gids)
        self.assertGreaterEqual(cl_n, 30)
        self.assertGreaterEqual(pc_n, 20)
        self.assertGreaterEqual(cp_n, 6)
        self.assertGreaterEqual(cpq_n, 30)
        self.assertGreaterEqual(tr_n, 25)
        self.assertGreaterEqual(rs_n, 20)
        self.assertGreaterEqual(pg_n, 10)
        self.assertGreaterEqual(pq_n, 30)

    def test_grammar_quizzes_are_valid_and_synced_with_asset(self):
        gram = load("app", "src", "main", "assets", "grammar_cards.json")
        valid_gids = {t["id"] for t in gram["topics"]}
        cats = {t["category"] for t in gram["topics"]}
        forbidden = [s for w in self.words for s in (w["example_en"], w["example_tr"]) if s]
        src = load("data", "grammar_quizzes.json")
        asset = load("app", "src", "main", "assets", "grammar_quizzes.json")
        self.assertEqual(src, asset)
        gq_n, gqc_n = grammar_quizzes.validate(asset, valid_gids, cats, forbidden)
        self.assertGreaterEqual(gq_n, 300)
        self.assertEqual(gqc_n, len(cats))
        types_seen = {q["question_type"] for q in asset["questions"]}
        self.assertEqual(types_seen, {"FILL_BLANK", "SENTENCE_COMPLETION", "TRANSLATION", "PARAGRAPH_CLOZE"})

        bad = json.loads(json.dumps(src))
        bad["questions"][0]["prompt"] = self.words[0]["example_en"]
        with self.assertRaises(ValueError):
            grammar_quizzes.validate(bad, valid_gids, cats, forbidden)

        bad_type = json.loads(json.dumps(src))
        bad_type["questions"][0]["question_type"] = "INVALID_TYPE"
        with self.assertRaises(ValueError):
            grammar_quizzes.validate(bad_type, valid_gids, cats, forbidden)

    def test_yds_exam_validator_rejects_malformed_and_overlapping_items(self):
        valid_ids = {w["id"] for w in self.words}
        forbidden = [s for w in self.words for s in (w["example_en"], w["example_tr"]) if s]
        base = load("data", "yds_exam_bank.json")

        # 4 seçenek (5 olmalı)
        bad_opts = json.loads(json.dumps(base))
        bad_opts["prep_conj"][0]["options"] = bad_opts["prep_conj"][0]["options"][:4]
        with self.assertRaises(ValueError):
            yds_exam.validate(bad_opts, valid_ids, forbidden)

        # Yinelenen şık
        dup_opt = json.loads(json.dumps(base))
        dup_opt["restatement"][0]["options"][1] = dup_opt["restatement"][0]["options"][0]
        with self.assertRaises(ValueError):
            yds_exam.validate(dup_opt, valid_ids, forbidden)

        # Geçersiz correct_index
        bad_idx = json.loads(json.dumps(base))
        bad_idx["restatement"][0]["correct_index"] = 5
        with self.assertRaises(ValueError):
            yds_exam.validate(bad_idx, valid_ids, forbidden)

        # Havuzda olmayan word_id
        bad_wid = json.loads(json.dumps(base))
        bad_wid["cloze"][0]["word_ids"] = [999999]
        with self.assertRaises(ValueError):
            yds_exam.validate(bad_wid, valid_ids, forbidden)

        # Boş açıklama
        bad_exp = json.loads(json.dumps(base))
        bad_exp["passages"][0]["questions"][0]["explanation"] = "  "
        with self.assertRaises(ValueError):
            yds_exam.validate(bad_exp, valid_ids, forbidden)

        # Quiz/kart örnek cümlesiyle çakışan deneme cümlesi reddedilmeli
        overlap = json.loads(json.dumps(base))
        sample_en = self.words[0]["example_en"]
        overlap["restatement"][0]["prompt"] = sample_en
        with self.assertRaises(ValueError):
            yds_exam.validate(overlap, valid_ids, forbidden)

        # Boşluk doldurma tamamlandığında kart cümlesine dönüşüyorsa yine reddedilmeli
        overlap_cloze = json.loads(json.dumps(base))
        w0 = self.words[0]
        overlap_cloze["cloze"][0]["prompt"] = w0["example_en"].replace(w0["answer_form"], "_____", 1)
        overlap_cloze["cloze"][0]["options"][0] = w0["answer_form"]
        overlap_cloze["cloze"][0]["correct_index"] = 0
        with self.assertRaises(ValueError):
            yds_exam.validate(overlap_cloze, valid_ids, forbidden)

    def test_synonyms_are_valid_and_synced_with_asset(self):
        syns = synonyms.load(ROOT)
        words_by_id = {w["id"]: w["word"] for w in self.words}
        synonyms.validate(syns, words_by_id)
        self.assertGreaterEqual(len(syns), 2400)
        for w in self.words:
            self.assertEqual(w.get("synonyms", ""), syns.get(w["id"], ""))

    def test_synonyms_parser_rejects_malformed_lines(self):
        for bad in (
            ["100"],
            ["100|a|b"],
            ["100|   "],
            ["abc|syn1"],
            ["100|syn1", "100|syn2"],
        ):
            with self.assertRaises(ValueError):
                synonyms.parse_lines(bad)

    def test_grammar_cards_are_valid_and_synced_with_asset(self):
        forbidden = [s for w in self.words for s in (w["example_en"], w["example_tr"]) if s]
        src = load("data", "grammar_cards.json")
        asset = load("app", "src", "main", "assets", "grammar_cards.json")
        self.assertEqual(src, asset)
        gt_n, gi_n, gy_n, git_n, gtc_n = grammar_cards.validate(asset, forbidden)
        self.assertEqual(gt_n, 42)
        self.assertGreaterEqual(gi_n, 84)
        self.assertGreaterEqual(gy_n, 84)
        self.assertGreaterEqual(git_n, 70)
        self.assertGreaterEqual(gtc_n, 84)

        # Bozuk / çakışan gramer kartı ve hatalı cümle ögesi katı şekilde reddedilmeli
        bad = json.loads(json.dumps(src))
        bad["topics"][0]["intermediate_examples"][0]["en"] = self.words[0]["example_en"]
        with self.assertRaises(ValueError):
            grammar_cards.validate(bad, forbidden)

        bad_seg = json.loads(json.dumps(src))
        bad_seg["topics"][0]["intermediate_examples"][0]["segments"][0]["text"] = "Mismatched"
        with self.assertRaises(ValueError):
            grammar_cards.validate(bad_seg, forbidden)
        cats = {t["category"] for t in asset["topics"]}
        self.assertGreaterEqual(len(cats), 12)
        tense_ids = {t["id"] for t in asset["topics"] if t["category"] == "Tenses"}
        self.assertGreaterEqual(len(tense_ids), 6)
        self.assertIn("tenses_simple_present", tense_ids)
        self.assertIn("tenses_present_perfect", tense_ids)


if __name__ == "__main__":
    unittest.main()
