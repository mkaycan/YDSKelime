#!/usr/bin/env python3
"""
Mevcut Android uygulamasının assets/words.json (3.109 kelime) ve
assets/yds_exam.json (175 bağımsız YDS sorusu — Cloze Test dahil) dosyalarından
Supabase PostgreSQL için idempotent (tekrar çalıştırılabilir) SQL seed
dosyaları üretir.

Kullanım:
    python cross-platform/supabase/scripts/generate_seed.py
"""

from __future__ import annotations

import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
ASSETS_DIR = ROOT / "app" / "src" / "main" / "assets"
SEED_DIR = ROOT / "cross-platform" / "supabase" / "seed"

CONTENT_VERSION = 12
BATCH_SIZE = 250

SYSTEM_DECKS = [
    ("yds-core", "YDS Temel Havuz", "YDS öncelik sırasına göre tüm 3.109 YDS kelimesi", "system_pool", "", "NEW_STUDY", "📚", 0),
    ("pos-noun", "İsim (Noun)", "YDS isim türündeki kelimeler", "part_of_speech", "noun", "BY_TYPE", "🏷️", 1),
    ("pos-verb", "Fiil (Verb)", "YDS fiil türündeki kelimeler", "part_of_speech", "verb", "BY_TYPE", "⚡", 2),
    ("pos-adj", "Sıfat (Adjective)", "YDS sıfat türündeki kelimeler", "part_of_speech", "adj", "BY_TYPE", "🎨", 3),
    ("pos-adv", "Zarf (Adverb)", "YDS zarf türündeki kelimeler", "part_of_speech", "adv", "BY_TYPE", "🧭", 4),
    ("pos-prep", "Edat (Preposition)", "YDS edatlar ve kullanım gerekçeleri", "part_of_speech", "prep", "BY_TYPE", "🔗", 5),
    ("pos-conj", "Bağlaç (Conjunction)", "YDS bağlaçlar ve geçiş ifadeleri", "part_of_speech", "conj", "BY_TYPE", "🔀", 6),
    ("pos-phrasal", "Deyim / Kalıp (Phrasal)", "YDS phrasal verb ve kalıp ifadeler", "part_of_speech", "phrasal", "BY_TYPE", "💬", 7),
]


def normalize_word(text: str) -> str:
    cleaned = text.replace("\u2019", "'").replace("\u02BC", "'").strip()
    return re.sub(r"\s+", " ", cleaned).lower()


def sql_str(value: str | None) -> str:
    if value is None:
        return "null"
    escaped = value.replace("'", "''")
    return f"'{escaped}'"


def sql_jsonb(value: object) -> str:
    raw = json.dumps(value, ensure_ascii=False, separators=(",", ":"))
    escaped = raw.replace("'", "''")
    return f"'{escaped}'::jsonb"


def sql_int_array(values: list[int]) -> str:
    if not values:
        return "'{}'::integer[]"
    return "array[" + ",".join(str(int(v)) for v in values) + "]::integer[]"


def sql_text_array(values: list[str]) -> str:
    if not values:
        return "'{}'::text[]"
    return "array[" + ",".join(sql_str(v) for v in values) + "]::text[]"


def generate_decks_sql() -> str:
    lines = [
        "-- ============================================================================",
        "-- Seed 01: Sistem Desteleri (YDS Ana Havuz + 7 Sözcük Türü)",
        "-- ============================================================================",
        "insert into public.decks (",
        "  slug, name, description, deck_type, part_of_speech,",
        "  color_key, icon, is_system, is_public, sort_order, tags",
        ") values",
    ]
    rows = []
    for slug, name, desc, dtype, pos, color_key, icon, order in SYSTEM_DECKS:
        tags = ["yds", "system"] + ([pos] if pos else ["all"])
        rows.append(
            f"  ({sql_str(slug)}, {sql_str(name)}, {sql_str(desc)}, {sql_str(dtype)}, "
            f"{sql_str(pos)}, {sql_str(color_key)}, {sql_str(icon)}, true, true, {order}, {sql_text_array(tags)})"
        )
    lines.append(",\n".join(rows))
    lines.extend([
        "on conflict (slug) where is_system = true and slug is not null do update set",
        "  name = excluded.name,",
        "  description = excluded.description,",
        "  deck_type = excluded.deck_type,",
        "  part_of_speech = excluded.part_of_speech,",
        "  color_key = excluded.color_key,",
        "  icon = excluded.icon,",
        "  sort_order = excluded.sort_order,",
        "  tags = excluded.tags,",
        "  deleted_at = null;",
        "",
    ])
    return "\n".join(lines)


def generate_cards_sql(words: list[dict]) -> str:
    lines = [
        "-- ============================================================================",
        f"-- Seed 02: Sistem YDS Kelime Kartları ({len(words)} kelime, CONTENT_VERSION {CONTENT_VERSION})",
        "-- ============================================================================",
        "begin;",
        "",
    ]

    for start in range(0, len(words), BATCH_SIZE):
        batch = words[start : start + BATCH_SIZE]
        lines.append(
            "with deck_map as (\n"
            "  select slug, id from public.decks where is_system = true and slug is not null\n"
            "),\n"
            "payload(\n"
            "  source_word_id, deck_slug, word, word_normalized, turkish, pronunciation,\n"
            "  part_of_speech, frequency_rank, example_en, example_tr, answer_form,\n"
            "  example_glosses, grammar_note, usage_function, usage_reason,\n"
            "  emoji, image_url, needs_review, tags\n"
            ") as (\n"
            "  values"
        )
        rows = []
        for w in batch:
            pos = (w.get("part_of_speech") or "").strip()
            deck_slug = f"pos-{pos}" if pos in {"noun", "verb", "adj", "adv", "prep", "conj", "phrasal"} else "yds-core"
            word = w["word"]
            answer_form = w.get("answer_form") or word
            glosses = w.get("example_glosses") or []
            tags = ["yds"] + ([pos] if pos else [])
            rows.append(
                "    ("
                f"{int(w['id'])}, "
                f"{sql_str(deck_slug)}, "
                f"{sql_str(word)}, "
                f"{sql_str(normalize_word(word))}, "
                f"{sql_str(w['turkish'])}, "
                f"{sql_str(w.get('pronunciation_tr') or '')}, "
                f"{sql_str(pos)}, "
                f"{int(w.get('frequency_rank') or 0)}, "
                f"{sql_str(w.get('example_en') or '')}, "
                f"{sql_str(w.get('example_tr') or '')}, "
                f"{sql_str(answer_form)}, "
                f"{sql_jsonb(glosses)}, "
                f"{sql_str(w.get('grammar_note') or '')}, "
                f"{sql_str(w.get('usage_function') or '')}, "
                f"{sql_str(w.get('usage_reason') or '')}, "
                f"{sql_str(w.get('emoji'))}, "
                f"{sql_str(w.get('image_file'))}, "
                f"{'true' if w.get('needs_review') else 'false'}, "
                f"{sql_text_array(tags)}"
                ")"
            )
        lines.append(",\n".join(rows))
        lines.extend([
            ")",
            "insert into public.cards (",
            "  user_id, deck_id, source_word_id, is_system,",
            "  word, word_normalized, turkish, pronunciation,",
            "  part_of_speech, frequency_rank, example_en, example_tr, answer_form,",
            "  example_glosses, grammar_note, usage_function, usage_reason,",
            "  emoji, image_url, needs_review, tags",
            ")",
            "select",
            "  null, dm.id, p.source_word_id, true,",
            "  p.word, p.word_normalized, p.turkish, p.pronunciation,",
            "  p.part_of_speech, p.frequency_rank, p.example_en, p.example_tr, p.answer_form,",
            "  p.example_glosses, p.grammar_note, p.usage_function, p.usage_reason,",
            "  p.emoji, p.image_url, p.needs_review, p.tags",
            "from payload p",
            "left join deck_map dm on dm.slug = p.deck_slug",
            "on conflict (source_word_id) where is_system = true and source_word_id is not null do update set",
            "  deck_id = excluded.deck_id,",
            "  word = excluded.word,",
            "  word_normalized = excluded.word_normalized,",
            "  turkish = excluded.turkish,",
            "  pronunciation = excluded.pronunciation,",
            "  part_of_speech = excluded.part_of_speech,",
            "  frequency_rank = excluded.frequency_rank,",
            "  example_en = excluded.example_en,",
            "  example_tr = excluded.example_tr,",
            "  answer_form = excluded.answer_form,",
            "  example_glosses = excluded.example_glosses,",
            "  grammar_note = excluded.grammar_note,",
            "  usage_function = excluded.usage_function,",
            "  usage_reason = excluded.usage_reason,",
            "  emoji = excluded.emoji,",
            "  image_url = excluded.image_url,",
            "  needs_review = excluded.needs_review,",
            "  tags = excluded.tags,",
            "  deleted_at = null;",
            "",
        ])

    lines.append("commit;\n")
    return "\n".join(lines)


def generate_yds_bank_sql(bank: dict) -> tuple[str, int]:
    flat_items: list[dict] = []
    section_map = [
        ("cloze", "CLOZE"),
        ("prep_conj", "PREP_CONJ"),
        ("translation", "TRANSLATION"),
        ("restatement", "RESTATEMENT"),
    ]
    for json_key, section in section_map:
        for item in bank.get(json_key, []):
            flat_items.append({
                "id": item["id"],
                "bank_group_id": item["id"],
                "section": section,
                "prompt": item["prompt"],
                "options": item["options"],
                "correct_index": int(item["correct_index"]),
                "explanation": item.get("explanation") or "",
                "sentence_tr": item.get("sentence_tr") or "",
                "tips": item.get("tips") or "",
                "grammar_topic_ids": [str(x) for x in item.get("grammar_topic_ids", [])],
                "passage_title": None,
                "passage_text": None,
                "passage_question_order": 0,
                "source_word_ids": [int(x) for x in item.get("word_ids", [])],
            })

    for cp in bank.get("cloze_passages", []):
        cp_word_ids = [int(x) for x in cp.get("word_ids", [])]
        for idx, b in enumerate(cp.get("questions", [])):
            b_word_ids = [int(x) for x in b.get("word_ids", [])] or cp_word_ids
            blank_no = int(b.get("blank_number") or (idx + 1))
            flat_items.append({
                "id": b["id"],
                "bank_group_id": cp["id"],
                "section": "CLOZE_TEST",
                "prompt": b.get("prompt") or f"Paragraftaki ({blank_no}) numaralı boşluğa en uygun ifadeyi seçin.",
                "options": b["options"],
                "correct_index": int(b["correct_index"]),
                "explanation": b.get("explanation") or "",
                "sentence_tr": b.get("sentence_tr") or cp.get("text_tr") or "",
                "tips": b.get("tips") or "",
                "grammar_topic_ids": [str(x) for x in b.get("grammar_topic_ids", [])],
                "passage_title": cp["title"],
                "passage_text": cp["text"],
                "passage_question_order": idx,
                "source_word_ids": b_word_ids,
            })

    for passage in bank.get("passages", []):
        p_word_ids = [int(x) for x in passage.get("word_ids", [])]
        for idx, q in enumerate(passage.get("questions", [])):
            q_word_ids = [int(x) for x in q.get("word_ids", [])] or p_word_ids
            flat_items.append({
                "id": q["id"],
                "bank_group_id": passage["id"],
                "section": "PASSAGE",
                "prompt": q["prompt"],
                "options": q["options"],
                "correct_index": int(q["correct_index"]),
                "explanation": q.get("explanation") or "",
                "sentence_tr": q.get("sentence_tr") or passage.get("text_tr") or "",
                "tips": q.get("tips") or "",
                "grammar_topic_ids": [str(x) for x in q.get("grammar_topic_ids", [])],
                "passage_title": passage["title"],
                "passage_text": passage["text"],
                "passage_question_order": idx,
                "source_word_ids": q_word_ids,
            })

    lines = [
        "-- ============================================================================",
        f"-- Seed 03: Bağımsız 5 Şıklı YDS Soru Bankası ({len(flat_items)} soru, CONTENT_VERSION {CONTENT_VERSION})",
        "-- Önce 0003_v51_cloze_and_rich_exam.sql migration'ını çalıştırın.",
        "-- ============================================================================",
        "begin;",
        "",
        "insert into public.yds_exam_bank (",
        "  id, bank_group_id, section, prompt, options, correct_index,",
        "  explanation, sentence_tr, tips, grammar_topic_ids,",
        "  passage_title, passage_text, passage_question_order,",
        "  source_word_ids, content_version, tags",
        ") values",
    ]

    rows = []
    for item in flat_items:
        tags = ["yds", item["section"].lower()]
        rows.append(
            "  ("
            f"{sql_str(item['id'])}, "
            f"{sql_str(item['bank_group_id'])}, "
            f"{sql_str(item['section'])}, "
            f"{sql_str(item['prompt'])}, "
            f"{sql_jsonb(item['options'])}, "
            f"{item['correct_index']}, "
            f"{sql_str(item['explanation'])}, "
            f"{sql_str(item['sentence_tr'])}, "
            f"{sql_str(item['tips'])}, "
            f"{sql_text_array(item['grammar_topic_ids'])}, "
            f"{sql_str(item['passage_title'])}, "
            f"{sql_str(item['passage_text'])}, "
            f"{item['passage_question_order']}, "
            f"{sql_int_array(item['source_word_ids'])}, "
            f"{CONTENT_VERSION}, "
            f"{sql_text_array(tags)}"
            ")"
        )

    lines.append(",\n".join(rows))
    lines.extend([
        "on conflict (id) do update set",
        "  bank_group_id = excluded.bank_group_id,",
        "  section = excluded.section,",
        "  prompt = excluded.prompt,",
        "  options = excluded.options,",
        "  correct_index = excluded.correct_index,",
        "  explanation = excluded.explanation,",
        "  sentence_tr = excluded.sentence_tr,",
        "  tips = excluded.tips,",
        "  grammar_topic_ids = excluded.grammar_topic_ids,",
        "  passage_title = excluded.passage_title,",
        "  passage_text = excluded.passage_text,",
        "  passage_question_order = excluded.passage_question_order,",
        "  source_word_ids = excluded.source_word_ids,",
        "  content_version = excluded.content_version,",
        "  tags = excluded.tags;",
        "",
        "commit;",
        "",
    ])
    return "\n".join(lines), len(flat_items)


def main() -> None:
    SEED_DIR.mkdir(parents=True, exist_ok=True)
    with (ASSETS_DIR / "words.json").open(encoding="utf-8") as f:
        words = json.load(f)
    with (ASSETS_DIR / "yds_exam.json").open(encoding="utf-8") as f:
        bank = json.load(f)

    decks_sql = generate_decks_sql()
    cards_sql = generate_cards_sql(words)
    yds_sql, yds_count = generate_yds_bank_sql(bank)

    (SEED_DIR / "01_system_decks.sql").write_text(decks_sql, encoding="utf-8", newline="\n")
    (SEED_DIR / "02_system_cards.sql").write_text(cards_sql, encoding="utf-8", newline="\n")
    (SEED_DIR / "03_yds_exam_bank.sql").write_text(yds_sql, encoding="utf-8", newline="\n")

    print(f"Generated 01_system_decks.sql ({len(SYSTEM_DECKS)} decks)")
    print(f"Generated 02_system_cards.sql ({len(words)} cards)")
    print(f"Generated 03_yds_exam_bank.sql ({yds_count} YDS questions)")


if __name__ == "__main__":
    main()
