"""Çevrimdışı 5 şıklı bağımsız YDS deneme sınavı soru bankası doğrulayıcı ve üretici.

Kaynak: data/yds_exam_bank.json
Çıktı:  app/src/main/assets/yds_exam.json

Tüm soru cümleleri, çalışma kartlarındaki ve quizlerdeki örnek cümlelerden (words.json)
tamamen bağımsız olmalıdır; normalize edilmiş cümle çakışması varsa üretim hata verir.
"""
import json
import os
import re

SRC_REL = os.path.join("data", "yds_exam_bank.json")
OUT_REL = os.path.join("app", "src", "main", "assets", "yds_exam.json")
_WS = re.compile(r"\s+")
_SENT_SPLIT = re.compile(r"(?<=[.!?])\s+")


def normalize_sentence(text):
    s = _WS.sub(" ", str(text or "").strip().lower())
    return s.strip("\"'“”‘’.,;:!? ")


def extract_candidate_sentences(text):
    """Soru metninden veya paragraftan karşılaştırılacak normalize cümleleri çıkarır."""
    out = set()
    raw = str(text or "").strip()
    if not raw:
        return out
    out.add(normalize_sentence(raw))
    for line in raw.splitlines():
        n = normalize_sentence(line)
        if len(n) >= 12:
            out.add(n)
    for quoted in re.findall(r'"([^"]+)"', raw):
        n = normalize_sentence(quoted)
        if len(n) >= 12:
            out.add(n)
    for sent in _SENT_SPLIT.split(raw):
        n = normalize_sentence(sent)
        if len(n) >= 12:
            out.add(n)
    return out


def _check_no_overlap(texts, forbidden, label):
    if not forbidden:
        return
    for t in texts:
        for cand in extract_candidate_sentences(t):
            if cand in forbidden:
                raise ValueError(f"{label}: quiz/kart örnek cümlesiyle çakışan deneme cümlesi -> {cand!r}")


def _check_item(item, valid_word_ids, seen_ids, label, require_words=True, forbidden=None):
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

    # Boşluk doldurmada doğru şıkkı yerine koyarak da kart cümlesiyle çakışma kontrolü yap
    check_texts = [prompt, *cleaned]
    if "_____" in prompt:
        check_texts.append(prompt.replace("_____", cleaned[ci]))
    _check_no_overlap(check_texts, forbidden, f"{label} ({item_id})")


def validate(data, valid_word_ids, forbidden_sentences=None):
    forbidden = {normalize_sentence(s) for s in (forbidden_sentences or ()) if normalize_sentence(s)}
    seen_ids = set()
    cloze = data.get("cloze")
    prep_conj = data.get("prep_conj")
    translation = data.get("translation")
    restatement = data.get("restatement")
    passages = data.get("passages")

    if not isinstance(cloze, list) or len(cloze) < 20:
        raise ValueError("cloze en az 20 bağımsız soru içermelidir")
    if not isinstance(prep_conj, list) or len(prep_conj) < 15:
        raise ValueError("prep_conj en az 15 bağımsız soru içermelidir")
    if not isinstance(translation, list) or len(translation) < 20:
        raise ValueError("translation en az 20 bağımsız soru içermelidir")
    if not isinstance(restatement, list) or len(restatement) < 15:
        raise ValueError("restatement en az 15 bağımsız soru içermelidir")
    if not isinstance(passages, list) or len(passages) < 5:
        raise ValueError("passages en az 5 bağımsız paragraf içermelidir")

    for it in cloze:
        _check_item(it, valid_word_ids, seen_ids, "cloze", forbidden=forbidden)
    for it in prep_conj:
        _check_item(it, valid_word_ids, seen_ids, "prep_conj", forbidden=forbidden)
    for it in translation:
        _check_item(it, valid_word_ids, seen_ids, "translation", forbidden=forbidden)
    for it in restatement:
        _check_item(it, valid_word_ids, seen_ids, "restatement", forbidden=forbidden)

    seen_passages = set()
    total_pq = 0
    for pg in passages:
        pid = pg.get("id", "").strip()
        if not pid or pid in seen_passages:
            raise ValueError(f"passages: geçersiz veya yinelenen paragraf kimliği: {pid!r}")
        seen_passages.add(pid)
        if not pg.get("title", "").strip() or not pg.get("text", "").strip():
            raise ValueError(f"passages ({pid}): başlık ve metin boş olamaz")
        _check_no_overlap([pg["text"]], forbidden, f"passage:{pid}")
        wids = pg.get("word_ids")
        if not isinstance(wids, list) or not wids or any(w not in valid_word_ids for w in wids):
            raise ValueError(f"passages ({pid}): geçersiz word_ids: {wids!r}")
        qs = pg.get("questions")
        if not isinstance(qs, list) or len(qs) < 3:
            raise ValueError(f"passages ({pid}): en az 3 anlama sorusu gereklidir")
        for q in qs:
            _check_item(q, valid_word_ids, seen_ids, f"passage:{pid}", require_words=False, forbidden=forbidden)
            total_pq += 1
    return len(cloze), len(prep_conj), len(translation), len(restatement), len(passages), total_pq


def build(root, valid_word_ids, forbidden_sentences=None):
    src = os.path.join(root, SRC_REL)
    out = os.path.join(root, OUT_REL)
    with open(src, encoding="utf-8") as f:
        data = json.load(f)
    counts = validate(data, valid_word_ids, forbidden_sentences=forbidden_sentences)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, separators=(",", ":"))
        f.write("\n")
    return out, counts
