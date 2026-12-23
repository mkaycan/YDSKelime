"""Çevrimdışı YDS Gramer özet kartları ve sınav taktikleri doğrulayıcı/üretici.

Kaynak: data/grammar_cards.json
Çıktı:  app/src/main/assets/grammar_cards.json
"""
import json
import os

SRC_REL = os.path.join("data", "grammar_cards.json")
OUT_REL = os.path.join("app", "src", "main", "assets", "grammar_cards.json")


def validate(data):
    topics = data.get("topics") if isinstance(data, dict) else None
    if not isinstance(topics, list) or len(topics) < 35:
        raise ValueError("grammar_cards.json en az 35 alt başlıklı gramer kartı içermelidir")
    seen_ids = set()
    seen_orders = set()
    total_examples = 0
    total_tactics = 0
    for t in topics:
        tid = str(t.get("id", "")).strip()
        if not tid or tid in seen_ids:
            raise ValueError(f"Geçersiz veya yinelenen gramer konu kimliği: {tid!r}")
        seen_ids.add(tid)
        order = t.get("order")
        if not isinstance(order, int) or order <= 0 or order in seen_orders:
            raise ValueError(f"{tid}: geçersiz veya yinelenen sıra numarası: {order!r}")
        seen_orders.add(order)
        for field in ("title", "subtitle", "category", "summary"):
            if not str(t.get(field, "")).strip():
                raise ValueError(f"{tid}: '{field}' alanı boş olamaz")
        patterns = t.get("key_patterns")
        if not isinstance(patterns, list) or len(patterns) < 3:
            raise ValueError(f"{tid}: en az 3 key_patterns öğesi gereklidir")
        for p in patterns:
            if not str(p.get("pattern", "")).strip() or not str(p.get("meaning", "")).strip():
                raise ValueError(f"{tid}: key_patterns pattern ve meaning boş olamaz")
        examples = t.get("examples")
        if not isinstance(examples, list) or len(examples) < 2:
            raise ValueError(f"{tid}: en az 2 YDS örnek cümlesi gereklidir")
        for ex in examples:
            if not str(ex.get("en", "")).strip() or not str(ex.get("tr", "")).strip():
                raise ValueError(f"{tid}: örnek cümle en ve tr alanları boş olamaz")
            total_examples += 1
        tactics = t.get("tactics")
        if not isinstance(tactics, list) or len(tactics) < 2 or any(not str(x).strip() for x in tactics):
            raise ValueError(f"{tid}: en az 2 boş olmayan YDS taktiği gereklidir")
        total_tactics += len(tactics)
        traps = t.get("common_traps")
        if not isinstance(traps, list) or len(traps) < 2 or any(not str(x).strip() for x in traps):
            raise ValueError(f"{tid}: en az 2 sık tuzak maddesi gereklidir")
        sources = t.get("sources")
        if not isinstance(sources, list) or not sources or any(not str(x).strip() for x in sources):
            raise ValueError(f"{tid}: en az 1 doğrulanabilir kaynak referansı gereklidir")
    return len(topics), total_examples, total_tactics


def build(root):
    src = os.path.join(root, SRC_REL)
    out = os.path.join(root, OUT_REL)
    with open(src, encoding="utf-8") as f:
        data = json.load(f)
    counts = validate(data)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, separators=(",", ":"))
        f.write("\n")
    return out, counts
