"""Çevrimdışı YDS Gramer kartları doğrulayıcı ve üretici.

Kaynak: data/grammar_cards.json
Çıktı:  app/src/main/assets/grammar_cards.json

Kontroller:
  * En az 40 alt başlıklı gramer kartı.
  * Her kartta summary, key_patterns (>=3), explanation, key_highlights (>=2),
    intermediate_examples (>=2), yds_examples (>=2), tactics (>=2), common_traps (>=2).
  * Conjunctions ve Prepositions kartlarında her bağlaç/edatın tek tek tanımlandığı
    items listesi (term, function, structure, example_en, example_tr) zorunludur.
  * Örnek cümleler words.json içindeki örnek cümlelerle çakışmamalıdır.
"""
import json
import os
import re

SRC_REL = os.path.join("data", "grammar_cards.json")
OUT_REL = os.path.join("app", "src", "main", "assets", "grammar_cards.json")
_WS = re.compile(r"\s+")
VALID_ROLES = {"subject", "verb", "connector", "object", "complement", "plain"}


def _norm(text):
    return _WS.sub(" ", str(text or "").strip().lower()).strip("\"'“”‘’.,;:!? ")


def _check_segments(tid, en, segments):
    if not isinstance(segments, list) or len(segments) < 2:
        raise ValueError(f"{tid}: orta düzey örnekte en az 2 yapısal cümle ögesi (segments) gereklidir -> {en!r}")
    parts = []
    for seg in segments:
        if not isinstance(seg, dict):
            raise ValueError(f"{tid}: geçersiz segment öğesi")
        txt = str(seg.get("text", "")).strip()
        role = str(seg.get("role", "")).strip()
        label = str(seg.get("label", "")).strip()
        if not txt:
            raise ValueError(f"{tid}: segment text boş olamaz -> {en!r}")
        if role not in VALID_ROLES:
            raise ValueError(f"{tid}: geçersiz öge rolü {role!r} -> {en!r}")
        if role != "plain" and not label:
            raise ValueError(f"{tid}: '{role}' ögesi için Türkçe etiket (label) boş olamaz -> {en!r}")
        parts.append(txt)
    reconstructed = " ".join(parts)
    if _WS.sub(" ", reconstructed) != _WS.sub(" ", en):
        raise ValueError(
            f"{tid}: segments birleşimi örnek cümleyle uyuşmuyor:\n  en: {en!r}\n  got: {reconstructed!r}"
        )


def _check_examples(tid, field, examples, forbidden, require_segments=False):
    if not isinstance(examples, list) or len(examples) < 2:
        raise ValueError(f"{tid}: '{field}' en az 2 özgün örnek cümle içermelidir")
    for ex in examples:
        en = str(ex.get("en", "")).strip()
        tr = str(ex.get("tr", "")).strip()
        if not en or not tr:
            raise ValueError(f"{tid}: '{field}' içinde en/tr boş olamaz")
        if forbidden and (_norm(en) in forbidden or _norm(tr) in forbidden):
            raise ValueError(f"{tid}: '{field}' içindeki örnek cümle words.json ile çakışıyor -> {en!r}")
        if require_segments:
            _check_segments(tid, en, ex.get("segments"))
    return len(examples)


def validate(data, forbidden_sentences=None):
    forbidden = {_norm(s) for s in (forbidden_sentences or ()) if _norm(s)}
    topics = data.get("topics") if isinstance(data, dict) else None
    if not isinstance(topics, list) or len(topics) < 40:
        raise ValueError("grammar_cards.json en az 40 alt başlıklı gramer kartı içermelidir")
    seen_ids = set()
    seen_orders = set()
    total_inter = 0
    total_yds = 0
    total_items = 0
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
        for field in ("title", "subtitle", "category", "summary", "explanation"):
            if not str(t.get(field, "")).strip():
                raise ValueError(f"{tid}: '{field}' alanı boş olamaz")
        patterns = t.get("key_patterns")
        if not isinstance(patterns, list) or len(patterns) < 3:
            raise ValueError(f"{tid}: en az 3 key_patterns öğesi gereklidir")
        for p in patterns:
            if not str(p.get("pattern", "")).strip() or not str(p.get("meaning", "")).strip():
                raise ValueError(f"{tid}: key_patterns pattern ve meaning boş olamaz")
        highlights = t.get("key_highlights")
        if not isinstance(highlights, list) or len(highlights) < 2 or any(not str(x).strip() for x in highlights):
            raise ValueError(f"{tid}: en az 2 önemli vurgu (key_highlights) gereklidir")

        total_inter += _check_examples(
            tid, "intermediate_examples", t.get("intermediate_examples"), forbidden, require_segments=True
        )
        total_yds += _check_examples(tid, "yds_examples", t.get("yds_examples"), forbidden)

        tactics = t.get("tactics")
        if not isinstance(tactics, list) or len(tactics) < 2 or any(not str(x).strip() for x in tactics):
            raise ValueError(f"{tid}: en az 2 boş olmayan taktik gereklidir")
        total_tactics += len(tactics)

        traps = t.get("common_traps")
        if not isinstance(traps, list) or len(traps) < 2 or any(not str(x).strip() for x in traps):
            raise ValueError(f"{tid}: en az 2 ÖSYM tuzağı (common_traps) gereklidir")

        items = t.get("items") or []
        if t["category"] in ("Conjunctions", "Prepositions"):
            if not isinstance(items, list) or len(items) < 5:
                raise ValueError(f"{tid}: Bağlaç/Edat kartlarında en az 5 tekil tanım (items) gereklidir")
        for it in items:
            for k in ("term", "function", "structure", "example_en", "example_tr"):
                if not str(it.get(k, "")).strip():
                    raise ValueError(f"{tid}: tekil bağlaç/edat öğesinde '{k}' boş olamaz")
            if forbidden and (_norm(it["example_en"]) in forbidden or _norm(it["example_tr"]) in forbidden):
                raise ValueError(f"{tid}: tekil öğe örneği words.json ile çakışıyor -> {it['term']!r}")
            total_items += 1
    return len(topics), total_inter, total_yds, total_items, total_tactics


def build(root, forbidden_sentences=None):
    src = os.path.join(root, SRC_REL)
    out = os.path.join(root, OUT_REL)
    with open(src, encoding="utf-8") as f:
        data = json.load(f)
    counts = validate(data, forbidden_sentences=forbidden_sentences)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, separators=(",", ":"))
        f.write("\n")
    return out, counts
