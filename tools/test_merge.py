"""extract_words.merge testleri:  python tools/test_merge.py"""
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from extract_words import merge, normalize_word  # noqa: E402


def rec(sn, word, turkish="anlam"):
    return {"sn": sn, "word": word, "turkish": turkish, "pronunciation": "", "page": 1}


class MergeTest(unittest.TestCase):
    def test_normalize(self):
        self.assertEqual(normalize_word("  Carry   OUT "), normalize_word("carry out"))
        self.assertNotEqual(normalize_word("fulfil"), normalize_word("fulfill"))

    def test_duplicates_and_ids(self):
        base = [rec(1, "abolish"), rec(2, "adapt", "")]
        rows = [{"word": w, "turkish": t, "pronunciation": "", "pos": "v"} for w, t in
                [("Abolish ", "BAŞKA"), ("adapt", "uyarlamak"), ("zeal", "şevk"), ("ZEAL", "şevk 2")]]
        new, dup, inner = merge(base, rows, "test.pdf")
        self.assertEqual((new, dup, inner), (1, 2, 1))
        self.assertEqual([r["sn"] for r in base], [1, 2, 3])      # eski kimlikler aynı, yeni sona
        self.assertEqual(base[0]["turkish"], "anlam")             # mevcut kayıt korunur
        self.assertEqual(base[1]["turkish"], "uyarlamak")         # eksik alan tamamlanır
        self.assertEqual(base[2]["word"], "zeal")


if __name__ == "__main__":
    unittest.main()
