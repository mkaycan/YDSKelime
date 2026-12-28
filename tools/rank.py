"""Tahmini sıklık sırası (frequency_rank, 1 = en sık).

Ölçülmüş bir YDS sıklık istatistiği YOKTUR; sıra şu ölçütlerle TAHMİN edilir:
  1. Kelime kaç PDF listesinde geçiyor (3 > 2 > 1).
  2. Tek listede geçenlerde: data/frequency_estimate.txt (YDS/akademik kullanım değerlendirmesi).
  3. Eşitlikte: kelimenin ve çekimli hâllerinin PDF metinlerindeki toplam geçiş sayısı (data/pdf_counts.json).
  4. Yine eşitse alfabetik yığılma olmasın diye sabit (her çalıştırmada aynı) karışık sıra.

Kullanım: python tools/rank.py Listeler/*.pdf   -> data/pdf_counts.json üretir (build_words.py okur)
"""
import glob
import hashlib
import json
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from pronounce import spoken  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
COUNTS = os.path.join(ROOT, "data", "pdf_counts.json")
ESTIMATE = os.path.join(ROOT, "data", "frequency_estimate.txt")
TOP = 1000


def load_estimate(path=ESTIMATE):
    lines = [l for l in open(path, encoding="utf-8") if not l.startswith("#")]
    return {w.replace("_", " ").lower() for w in " ".join(lines).split()}


# YDS sınavında çıkma olasılığı yüksek sözcük türlerine göre öncelik ağırlığı
POS_WEIGHT = {
    "conj": 5,
    "prep": 5,
    "phrasal": 4,
    "verb": 4,
    "adj": 4,
    "adv": 3,
    "noun": 1,
}


def synonym_centrality(syns_by_id):
    """Her kelimenin diğer kelimelerin eş anlamlı listelerinde kaç kez geçtiğini hesaplar."""
    refs = {}
    if not syns_by_id:
        return refs
    for syn_str in syns_by_id.values():
        for part in syn_str.split(","):
            k = part.strip().lower()
            if k:
                refs[k] = refs.get(k, 0) + 1
    return refs


def ranks(records, counts, estimate, pos_by_id=None, syns_by_id=None):
    """records: [{sn, word, sources}] -> {sn: sıra}; her kayıt tam bir kez yer alır.

    4 katmanlı YDS öncelik sıralaması:
      0) Birden çok PDF listesinde geçen çekirdek kelimeler (ranks 1..N korunur)
      1) YDS/akademik öncelikli tek liste kelimeleri (data/frequency_estimate.txt + yüksek değerli eş anlamlılar)
      2) Eş anlamlı ağında sık referans alan veya akademik türdeki (bağlaç/edat/fiil/sıfat/zarf/phrasal) kelimeler
      3) Tamamlayıcı / günlük somut isimler (en arkada)
    Her katman içinde: kaynak sayısı, YDS öncelik puanı (PDF sıklığı + eş anlamlı merkeziliği + POS ağırlığı)
    ve deterministik eşitlik bozucu kullanılır.
    """
    refs = synonym_centrality(syns_by_id)
    pos_map = pos_by_id or {}

    def key(r):
        sn = r["sn"]
        w_low = r["word"].strip().lower()
        n = len(set(r.get("sources", [])))
        p_code = pos_map.get(sn, "")
        p_weight = POS_WEIGHT.get(p_code, 1)
        ref_count = refs.get(w_low, 0)
        pdf_cnt = counts.get(str(sn), 0)

        if n > 1:
            tier = 0
        elif w_low in estimate:
            tier = 1
        elif ref_count >= 2 or p_code in ("conj", "prep", "phrasal", "verb", "adj", "adv"):
            tier = 2
        else:
            tier = 3

        yds_score = (pdf_cnt * 3) + (ref_count * 4) + (p_weight * 2)
        return (tier, -n, -yds_score, -pdf_cnt, hashlib.md5(r["word"].encode()).hexdigest())

    return {r["sn"]: i for i, r in enumerate(sorted(records, key=key), 1)}


def forms(word):
    """Metinde aranacak düzenli çekimler (yalnızca son ek; düzensizler sayılmaz)."""
    w = spoken(word).split(" or ")[0].lower()
    head, _, rest = w.partition(" ")
    stem = re.escape(head[:-1]) + "(?:e|es|ed|ing|s)" if head.endswith("e") else (
        re.escape(head[:-1]) + "(?:y|ies|ied|ying)" if head.endswith("y") else re.escape(head) + "(?:s|es|ed|ing)?")
    return re.compile(r"(?<![a-z])" + stem + (r"\s+" + re.escape(rest) if rest else "") + r"(?![a-z])")


def main():
    import logging
    import pdfplumber
    logging.disable(logging.WARNING)
    text = ""
    for path in [p for a in sys.argv[1:] for p in glob.glob(a)]:
        with pdfplumber.open(path) as pdf:
            text += "\n".join((p.extract_text() or "") for p in pdf.pages).lower() + "\n"
    if not text:
        raise SystemExit(__doc__)
    records = json.load(open(os.path.join(ROOT, "data", "merged_words.json"), encoding="utf-8"))
    counts = {str(r["sn"]): len(forms(r["word"]).findall(text)) for r in records}
    json.dump(counts, open(COUNTS, "w", encoding="utf-8"))
    print(len(counts), "kelime sayıldı")


if __name__ == "__main__":
    main()
