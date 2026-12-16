"""Kelime sözcük türü (part_of_speech) sınıflandırması.

Öncelik sırası:
  1. data/pos_overrides.txt (elle doğrulanmış kayıtlar)
  2. PDF kaynaklı pos alanı (merged_words.json: n, v, adj, adv, conj, phr)
  3. Türkçe karşılık ve İngilizce yazım kuralları (etiketsiz kalan kayıtlar için)

Geçerli kodlar: noun, verb, adj, adv, prep, conj, phrasal.
"""
import os
import re

VALID = ("noun", "verb", "adj", "adv", "prep", "conj", "phrasal")
PDF_MAP = {
    "n": "noun",
    "v": "verb",
    "adj": "adj",
    "adv": "adv",
    "conj": "conj",
    "phr": "phrasal",
}


def load_overrides(root):
    """data/pos_overrides.txt -> {sn: kod}"""
    path = os.path.join(root, "data", "pos_overrides.txt")
    out = {}
    with open(path, encoding="utf-8") as f:
        for ln, line in enumerate(f, 1):
            s = line.strip()
            if not s or s.startswith("#"):
                continue
            sn_s, code = s.split("|")
            code = code.strip()
            if code not in VALID:
                raise ValueError(f"{path}:{ln} geçersiz tür kodu: {code}")
            out[int(sn_s)] = code
    return out


def _is_tr_verb(turkish):
    t = re.sub(r"\([^)]*\)", " ", turkish.lower())
    t = re.sub(r"\d\)", ",", t)
    parts = [p.strip() for p in re.split(r"[,;=]", t) if p.strip()]
    if not parts:
        return False
    verb_parts = sum(1 for p in parts if p.endswith("mak") or p.endswith("mek"))
    return verb_parts > 0 and verb_parts >= len(parts) / 2


def classify(sn, word, turkish, pdf_pos, overrides):
    if sn in overrides:
        return overrides[sn]
    mapped = PDF_MAP.get((pdf_pos or "").strip().lower())
    if mapped:
        return mapped
    wl = word.strip().lower()
    if " " in wl and _is_tr_verb(turkish):
        return "phrasal"
    if _is_tr_verb(turkish):
        return "verb"
    if wl.endswith("ly") and len(wl) > 4:
        return "adv"
    return "noun"
