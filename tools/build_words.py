"""merged_words.json (bütün PDF'lerin birleşimi) + data/gen/*.txt (örnek cümleler) -> words.json

data/gen satır biçimi:  sn|emoji|example_en|example_tr[|answer_form]
  5. alan, kelimenin cümledeki biçimi sözlük biçiminden farklıysa yazılır.

Satır altı çeviri tools/glosses.py + tools/interlinear.py, dilbilgisi notları tools/grammar.py,
boş Türkçe okunuşlar tools/pronounce.py, tahmini sıklık sırası tools/rank.py ile üretilir.

Kontroller:
  * Her PDF kelimesinin tam olarak bir örnek cümlesi olmalı.
  * Kelime (ya da çok biçimli girdilerde bir biçimi) cümlede AYNEN geçmeli;
    cümledeki yazımı `answer_form` alanına yazılır (boşluk doldurma için).
Kullanım: python tools/build_words.py
"""
import glob
import json
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import grammar  # noqa: E402
import grammar_cards  # noqa: E402
import grammar_quizzes  # noqa: E402
import interlinear  # noqa: E402
import pos  # noqa: E402
import pronounce  # noqa: E402
import rank  # noqa: E402
import synonyms  # noqa: E402
import usage  # noqa: E402
import yds_exam  # noqa: E402
from glosses import Glosser  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RAW = os.path.join(ROOT, "data", "merged_words.json")
GEN = os.path.join(ROOT, "data", "gen", "*.txt")
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "words.json")
IMG_DIR = os.path.join(ROOT, "app", "src", "main", "assets", "images")

DISPLAY = {"v.i.p.": "V.I.P.", "ufo": "UFO", "muslim": "Muslim", "okay (ok)": "okay (OK)",
           "withold": "withhold", "take sth.into account": "take sth. into account", "range from…to": "range from … to",
           "turn back on": "turn one's back on"}

# Düzeltilmeyi bekleyen kayıtlar: id -> not (needs_review olur). Düzeltilenler data/turkish_fix.txt'dedir.
REVIEW_NOTES = {}


def load_fixes():
    """data/turkish_fix.txt -> {id: (yeni karşılık, neden)}"""
    out = {}
    for line in open(os.path.join(ROOT, "data", "turkish_fix.txt"), encoding="utf-8"):
        if line.strip() and not line.startswith("#"):
            sn, turkish, why = line.rstrip("\n").split("|")
            out[int(sn)] = (turkish, why)
    return out


def norm_apos(s):
    return s.replace("ʼ", "'").replace("’", "'")


_NUM_MARKER = re.compile(r"(?:^|\s+)\d+\s*[-.)]\s*")


def format_turkish_meanings(text):
    """'1) Erişim, Giriş 2) Yol' veya '1- xxx 2- yyy' biçimindeki numaralı anlamları
    temiz virgüllü ('Erişim, Giriş, Yol') biçime dönüştürür."""
    s = str(text or "").strip()
    if not _NUM_MARKER.search(s):
        return s
    parts = [p.strip(" ,;") for p in _NUM_MARKER.split(s) if p.strip(" ,;")]
    return ", ".join(parts)


def candidates(word):
    w = norm_apos(word)
    out = [w]
    no_paren = re.sub(r"\s*\([^)]*\)", "", w).strip()
    no_paren = re.sub(r"\s+", " ", no_paren)
    if no_paren != w:
        out.append(no_paren)
    if "," in w:  # "set off, out" -> "set off"
        head = w.split(",")[0].strip()
        out.append(head)
    if w.startswith("be "):
        out.append(w[3:])
    m = re.match(r"(.*?)(\S+)/(\S+)(.*)", w)
    if m:  # "compete with/against"
        out += [m[1] + m[2] + m[4], m[1] + m[3] + m[4]]
    return out


def find_form(sentence, word):
    for c in candidates(word):
        pat = r"(?<![A-Za-z])" + re.escape(c).replace(r"\ ", r"\s+") + r"(?![A-Za-z])"
        m = re.search(pat, sentence, flags=re.IGNORECASE)
        if m:
            return m.group(0)
    return None


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    raw = json.load(open(RAW, encoding="utf-8"))
    gen = {}
    for path in sorted(glob.glob(GEN)):
        for ln, line in enumerate(open(path, encoding="utf-8"), 1):
            line = line.strip()
            if not line:
                continue
            parts = line.split("|")
            if len(parts) not in (4, 5):
                sys.exit(f"{path}:{ln} hatalı satır: {line[:60]}")
            sn = int(parts[0])
            if sn in gen:
                sys.exit(f"S.N {sn} iki kez tanımlı")
            gen[sn] = {"emoji": parts[1].strip(), "en": parts[2].strip(), "tr": parts[3].strip(),
                       "form": parts[4].strip() if len(parts) == 5 else None}

    errors, words, gaps = [], [], []
    fixes = {sn: tr for sn, (tr, _) in load_fixes().items()}
    fixed = [dict(r, turkish=fixes.get(r["sn"], r["turkish"])) for r in raw]
    glosser = Glosser(ROOT, fixed)
    every, own = interlinear.load(ROOT)
    sounds = pronounce.load(ROOT)
    pos_overrides = pos.load_overrides(ROOT)
    usages = usage.load(ROOT)
    syns = synonyms.load(ROOT)
    pre_pos_by_id = {
        r["sn"]: pos.classify(
            r["sn"],
            DISPLAY.get(r["word"], norm_apos(r["word"])),
            format_turkish_meanings(fixes.get(r["sn"], r["turkish"])),
            r.get("pos"),
            pos_overrides,
        )
        for r in raw
    }
    order = rank.ranks(
        raw,
        json.load(open(rank.COUNTS, encoding="utf-8")),
        rank.load_estimate(),
        pos_by_id=pre_pos_by_id,
        syns_by_id=syns,
    )
    pos_by_id = {}
    words_by_id = {}
    notes = grammar.load_overrides(os.path.join(ROOT, "data", "grammar_overrides.txt"))
    for r in raw:
        sn = r["sn"]
        g = gen.get(sn)
        if not g:
            errors.append(f"{sn} {r['word']}: örnek cümle yok")
            continue
        form = find_form(norm_apos(g["en"]), g["form"] or r["word"])
        if not form:
            errors.append(f"{sn} {r['word']}: cümlede aynen geçmiyor -> {g['en']}")
            continue
        img = f"images/{sn:04d}.png"
        has_img = os.path.exists(os.path.join(IMG_DIR, f"{sn:04d}.png"))
        word_display = DISPLAY.get(r["word"], norm_apos(r["word"]))
        sentence = norm_apos(g["en"])
        turkish = format_turkish_meanings(fixes.get(sn, r["turkish"]))
        glosses, _ = glosser.glosses(sn, sentence, form, turkish)
        segments, missing = interlinear.segments(sn, sentence, glosses, g["tr"], every, own)
        review = REVIEW_NOTES.get(sn)
        reading, doubt = r["pronunciation"], None      # PDF'deki okunuş değiştirilmez
        if not reading:
            reading, doubt = pronounce.pronounce(sn, word_display, *sounds)
        if doubt:
            review = " ".join(filter(None, [review, "Okunuş: " + doubt]))
        if missing:
            gaps.append((sn, missing))
            review = " ".join(filter(None, [review, "Satır altı çeviride kontrol edin (cümledeki anlam PDF anlamından farklı): " + ", ".join(missing) + "."]))
        word_pos = pos.classify(sn, word_display, turkish, r.get("pos"), pos_overrides)
        pos_by_id[sn] = word_pos
        words_by_id[sn] = word_display
        usage_fn, usage_why = usages.get(sn, ("", ""))
        words.append({
            "id": sn,
            "word": word_display,
            "turkish": turkish,
            "part_of_speech": word_pos,
            "pronunciation_tr": reading,
            "frequency_rank": order[sn],
            "example_en": norm_apos(g["en"]),
            "example_tr": g["tr"],
            "answer_form": form,
            "image_file": img if has_img else None,
            "emoji": g["emoji"] or None,
            "example_glosses": segments,
            "grammar_note": notes.get(sn) or grammar.note(sentence),
            "usage_function": usage_fn,
            "usage_reason": usage_why,
            "synonyms": syns.get(sn, ""),
            "needs_review": review is not None,
            "review_note": review,
        })
    usage.validate(usages, pos_by_id)
    synonyms.validate(syns, words_by_id)
    extra = sorted(set(gen) - {r["sn"] for r in raw})
    if extra:
        errors.append(f"PDF'de olmayan S.N: {extra}")
    if errors:
        print("HATALAR:")
        print("\n".join(errors))
        sys.exit(1)
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8") as f:
        f.write("[\n" + ",\n".join(json.dumps(w, ensure_ascii=False) for w in words) + "\n]\n")
    print(f"words.json yazıldı: {len(words)} kelime -> {OUT}")
    print(f"needs_review: {sum(w['needs_review'] for w in words)}")
    print(f"satır altı kontrol edilecek: {gaps or 'yok'}")
    print(f"görsel dosyası olmayan: {sum(1 for w in words if not w['image_file'])}, "
          f"emojisi de olmayan: {sum(1 for w in words if not w['image_file'] and not w['emoji'])}")
    forbidden = [s for w in words for s in (w["example_en"], w["example_tr"]) if s]
    gram_out, (gt_n, gi_n, gy_n, git_n, gtc_n) = grammar_cards.build(ROOT, forbidden)
    with open(gram_out, encoding="utf-8") as gf:
        gram_data = json.load(gf)
    valid_grammar_ids = {t["id"] for t in gram_data["topics"]}
    grammar_categories = {t["category"] for t in gram_data["topics"]}
    print(
        f"grammar_cards.json yazıldı: {gt_n} konu, {gi_n} orta seviye + {gy_n} YDS örneği, "
        f"{git_n} tekil bağlaç/edat, {gtc_n} taktik -> {gram_out}"
    )
    yds_out, (cl_n, pc_n, cp_n, cpq_n, tr_n, rs_n, pg_n, pq_n) = yds_exam.build(
        ROOT, set(pos_by_id), forbidden, valid_grammar_ids=valid_grammar_ids
    )
    print(
        f"yds_exam.json yazıldı: {cl_n} boşluk, {pc_n} edat/bağlaç, {cp_n} Cloze Test ({cpq_n} soru), "
        f"{tr_n} çeviri, {rs_n} yakın anlam, {pg_n} paragraf ({pq_n} soru) -> {yds_out}"
    )
    with open(yds_out, encoding="utf-8") as yf:
        yds_built = json.load(yf)
    quiz_forbidden = list(forbidden)
    for sec in ("cloze", "prep_conj", "translation", "restatement"):
        for it in yds_built[sec]:
            quiz_forbidden.append(it["prompt"])
    gq_out, (gq_n, gqc_n) = grammar_quizzes.build(
        ROOT, valid_grammar_ids, grammar_categories, forbidden_sentences=quiz_forbidden
    )
    print(f"grammar_quizzes.json yazıldı: {gq_n} soru ({gqc_n} ana başlık) -> {gq_out}")


if __name__ == "__main__":
    main()
