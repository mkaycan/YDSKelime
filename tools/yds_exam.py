"""Çevrimdışı 5 şıklı YDS deneme sınavı soru bankası doğrulayıcı ve üretici.

Kaynak: data/yds_exam_bank.json
Çıktı:  app/src/main/assets/yds_exam.json
"""
import json
import os

SRC_REL = os.path.join("data", "yds_exam_bank.json")
OUT_REL = os.path.join("app", "src", "main", "assets", "yds_exam.json")


def _check_item(item, valid_word_ids, seen_ids, label, require_words=True):
    item_id = item.get("id", "").strip()
    if not item_id or item_id in seen_ids:
        raise ValueError(f"{label}: geçersiz veya yinelenen soru kimliği: {item_id!r}")
    seen_ids.add(item_id)

    prompt = item.get("prompt", "").strip()
    if not prompt:
        raise ValueError(f"{label} ({item_id}): soru metni boş olamaz")

    options = item.get("options")
    if not isinstance(options, list) or len(options) != 5:
        raise ValueError(f"{label} ({item_id}): tam 5 şık (A-E) gereklidir")
    cleaned = [str(o).strip() for o in options]
    if any(not o for o in cleaned) or len({o.lower() for o in cleaned}) != 5:
        raise ValueError(f"{label} ({item_id}): 5 şık boş olmamalı ve birbirinden farklı olmalı")

    ci = item.get("correct_index")
    if not isinstance(ci, int) or ci < 0 or ci >= 5:
        raise ValueError(f"{label} ({item_id}): geçersiz correct_index: {ci!r}")

    exp = item.get("explanation", "").strip()
    if not exp:
        raise ValueError(f"{label} ({item_id}): Türkçe açıklama boş olamaz")

    if require_words:
        wids = item.get("word_ids")
        if not isinstance(wids, list) or not wids:
            raise ValueError(f"{label} ({item_id}): en az bir geçerli word_id gereklidir")
        bad = [w for w in wids if w not in valid_word_ids]
        if bad:
            raise ValueError(f"{label} ({item_id}): havuzda olmayan word_ids: {bad}")


def validate(data, valid_word_ids):
    seen_ids = set()
    prep_conj = data.get("prep_conj")
    restatement = data.get("restatement")
    passages = data.get("passages")
    if not isinstance(prep_conj, list) or len(prep_conj) < 10:
        raise ValueError("prep_conj en az 10 soru içermelidir")
    if not isinstance(restatement, list) or len(restatement) < 15:
        raise ValueError("restatement en az 15 soru içermelidir")
    if not isinstance(passages, list) or len(passages) < 5:
        raise ValueError("passages en az 5 paragraf içermelidir")

    for it in prep_conj:
        _check_item(it, valid_word_ids, seen_ids, "prep_conj")
    for it in restatement:
        _check_item(it, valid_word_ids, seen_ids, "restatement")

    seen_passages = set()
    total_pq = 0
    for pg in passages:
        pid = pg.get("id", "").strip()
        if not pid or pid in seen_passages:
            raise ValueError(f"passages: geçersiz veya yinelenen paragraf kimliği: {pid!r}")
        seen_passages.add(pid)
        if not pg.get("title", "").strip() or not pg.get("text", "").strip():
            raise ValueError(f"passages ({pid}): başlık ve metin boş olamaz")
        wids = pg.get("word_ids")
        if not isinstance(wids, list) or not wids or any(w not in valid_word_ids for w in wids):
            raise ValueError(f"passages ({pid}): geçersiz word_ids: {wids!r}")
        qs = pg.get("questions")
        if not isinstance(qs, list) or len(qs) < 3:
            raise ValueError(f"passages ({pid}): en az 3 anlama sorusu gereklidir")
        for q in qs:
            _check_item(q, valid_word_ids, seen_ids, f"passage:{pid}", require_words=False)
            total_pq += 1
    return len(prep_conj), len(restatement), len(passages), total_pq


def build(root, valid_word_ids):
    src = os.path.join(root, SRC_REL)
    out = os.path.join(root, OUT_REL)
    with open(src, encoding="utf-8") as f:
        data = json.load(f)
    counts = validate(data, valid_word_ids)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, separators=(",", ":"))
        f.write("\n")
    return out, counts
