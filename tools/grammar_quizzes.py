"""Çevrimdışı 5 şıklı YDS Gramer ana başlık quiz bankası doğrulayıcı ve üretici.

Kaynak: data/grammar_quizzes.json
Çıktı:  app/src/main/assets/grammar_quizzes.json
"""
import json
import os
import re

SRC_REL = os.path.join("data", "grammar_quizzes.json")
OUT_REL = os.path.join("app", "src", "main", "assets", "grammar_quizzes.json")
_WS = re.compile(r"\s+")
VALID_TYPES = {"FILL_BLANK", "SENTENCE_COMPLETION", "TRANSLATION", "PARAGRAPH_CLOZE"}
MIN_PER_TYPE = {"FILL_BLANK": 4, "SENTENCE_COMPLETION": 3, "TRANSLATION": 3, "PARAGRAPH_CLOZE": 4}


def _norm(text):
    return _WS.sub(" ", str(text or "").strip().lower()).strip("\"'“”‘’.,;:!? ")


def validate(data, valid_topic_ids, required_categories, forbidden_sentences=None):
    forbidden = {_norm(s) for s in (forbidden_sentences or ()) if _norm(s)}
    qs = data.get("questions")
    if not isinstance(qs, list) or len(qs) < 300:
        raise ValueError("grammar_quizzes.json en az 300 soru (42 konu x kolay paragraf + tekil sorular) içermelidir")

    seen_ids = set()
    by_cat = {}
    by_cat_type = {}
    by_topic_para = {}
    by_topic_single = {}
    for q in qs:
        qid = str(q.get("id", "")).strip()
        if not qid or qid in seen_ids:
            raise ValueError(f"grammar_quizzes: geçersiz/yinelenen id: {qid!r}")
        seen_ids.add(qid)

        cat = str(q.get("category", "")).strip()
        tid = str(q.get("grammar_topic_id", "")).strip()
        qtype = str(q.get("question_type", "")).strip()
        if cat not in required_categories:
            raise ValueError(f"{qid}: geçersiz kategori: {cat!r}")
        if tid not in valid_topic_ids:
            raise ValueError(f"{qid}: grammar_cards.json içinde olmayan grammar_topic_id: {tid!r}")
        if qtype not in VALID_TYPES:
            raise ValueError(f"{qid}: geçersiz question_type: {qtype!r}")

        if qtype == "PARAGRAPH_CLOZE":
            pt = str(q.get("passage_title", "")).strip()
            px = str(q.get("passage_text", "")).strip()
            if not pt or not px:
                raise ValueError(f"{qid}: PARAGRAPH_CLOZE sorusunda passage_title ve passage_text zorunludur")
            by_topic_para[tid] = by_topic_para.get(tid, 0) + 1
        else:
            by_topic_single[tid] = by_topic_single.get(tid, 0) + 1

        prompt = str(q.get("prompt", "")).strip()
        tr = str(q.get("sentence_tr", "")).strip()
        exp = str(q.get("explanation", "")).strip()
        tips = str(q.get("tips", "")).strip()
        if not prompt or not tr or not exp or not tips:
            raise ValueError(f"{qid}: prompt, sentence_tr, explanation ve tips boş olamaz")

        options = q.get("options")
        if not isinstance(options, list) or len(options) != 5:
            raise ValueError(f"{qid}: tam 5 şık gereklidir")
        cleaned = [str(o).strip() for o in options]
        if any(not o for o in cleaned) or len({o.lower() for o in cleaned}) != 5:
            raise ValueError(f"{qid}: 5 şık boş olmamalı ve birbirinden farklı olmalı")

        ci = q.get("correct_index")
        if not isinstance(ci, int) or ci < 0 or ci >= 5:
            raise ValueError(f"{qid}: geçersiz correct_index: {ci!r}")

        filled = prompt.replace("_____", cleaned[ci])
        for cand in (prompt, filled, tr):
            if _norm(cand) in forbidden:
                raise ValueError(f"{qid}: mevcut havuz/sınav cümlesiyle çakışma -> {cand!r}")

        by_cat[cat] = by_cat.get(cat, 0) + 1
        by_cat_type[(cat, qtype)] = by_cat_type.get((cat, qtype), 0) + 1

    for cat in sorted(required_categories):
        if by_cat.get(cat, 0) < 10:
            raise ValueError(f"grammar_quizzes: {cat} kategorisinde en az 10 soru olmalı ({by_cat.get(cat, 0)})")
        for qtype, minimum in MIN_PER_TYPE.items():
            cnt = by_cat_type.get((cat, qtype), 0)
            if cnt < minimum:
                raise ValueError(
                    f"grammar_quizzes: {cat} kategorisinde en az {minimum} '{qtype}' sorusu olmalı ({cnt})"
                )

    for tid in sorted(valid_topic_ids):
        if by_topic_para.get(tid, 0) < 4:
            raise ValueError(f"grammar_quizzes: {tid} konusunda en az 4 paragraf boşluğu olmalı ({by_topic_para.get(tid, 0)})")
        if by_topic_single.get(tid, 0) < 3:
            raise ValueError(f"grammar_quizzes: {tid} konusunda en az 3 tekil soru olmalı ({by_topic_single.get(tid, 0)})")

    return len(qs), len(by_cat)


def build(root, valid_topic_ids, required_categories, forbidden_sentences=None):
    src = os.path.join(root, SRC_REL)
    out = os.path.join(root, OUT_REL)
    with open(src, encoding="utf-8") as f:
        data = json.load(f)
    counts = validate(data, valid_topic_ids, required_categories, forbidden_sentences=forbidden_sentences)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, separators=(",", ":"))
        f.write("\n")
    return out, counts
