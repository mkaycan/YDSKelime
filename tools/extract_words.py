"""Bir veya daha çok PDF'den kelime çıkarır ve mevcut listeyle birleştirir.

Desteklenen PDF düzenleri (içerikten otomatik tanınır):
  zafer : S.N | English | Okunuş | Türkçe | Tekrar tablosu
  yds   : # | Kelime/Anlamı | Eş anlamlılar | Örnek cümle tablosu
  gun60 : "KELİME / (v) / Türkçe Karşılığı : ..." girdileri + deyimsel fiil
          listesi (55. gün) + sık çıkan kelimeler tablosu (60. gün)

PDF'lerdeki örnek cümleler bilerek ALINMAZ; yalnızca kelime ve kısa Türkçe karşılık okunur.

Birleştirme kuralı: aynı kelime = küçük harf + kırpılmış boşluk eşleşmesi.
Mevcut kayıt ve id korunur, yalnızca boş alanları doldurulur. Yeni kelime en
büyük id'nin ardından numara alır. Betik yeniden çalıştırılınca id'ler değişmez.

Kullanım:
  python tools/extract_words.py <pdf> [<pdf> ...]
      taban: data/raw_words.json   çıktı: data/merged_words.json, data/merge_report.json
"""
import json
import logging
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BASE = os.path.join(ROOT, "data", "raw_words.json")
MERGED = os.path.join(ROOT, "data", "merged_words.json")
REPORT = os.path.join(ROOT, "data", "merge_report.json")
LINE_TOL = 3


def normalize_word(s):
    """Eşleştirme anahtarı: küçük harf, tek boşluk, kırpılmış, düz kesme işareti."""
    s = s.replace("ʼ", "'").replace("’", "'")
    return re.sub(r"\s+", " ", s).strip().lower()


def clean(s):
    return re.sub(r"\s+", " ", s).strip()


def page_lines(words):
    lines = []
    for w in sorted(words, key=lambda w: (round(w["top"]), w["x0"])):
        if lines and abs(lines[-1][0] - w["top"]) <= LINE_TOL:
            lines[-1][1].append(w)
        else:
            lines.append([w["top"], [w]])
    for ln in lines:
        ln[1].sort(key=lambda w: w["x0"])
    return lines


def join(ws, lo, hi):
    return " ".join(w["text"] for w in ws if lo <= w["x0"] < hi)


# --------------------------------------------------------------- zafer düzeni
def extract_zafer(pdf):
    rows = []
    for page in pdf.pages:
        if "S.N English" not in (page.extract_text() or ""):
            continue
        in_table = False
        for _, ws in page_lines(page.extract_words()):
            text = " ".join(w["text"] for w in ws)
            if text.startswith("S.N") or text.startswith("(X)"):
                in_table = True
                continue
            if "zaferhoca.com.tr" in text or not in_table:
                continue
            sn, en = join(ws, 0, 80), join(ws, 80, 180)
            pron, tr = join(ws, 180, 262), join(ws, 262, 495)
            if re.fullmatch(r"\d+", sn):
                rows.append({"word": en, "pronunciation": pron, "turkish": tr, "pos": ""})
            elif rows and not sn:
                for k, v in (("word", en), ("pronunciation", pron), ("turkish", tr)):
                    if v:
                        rows[-1][k] = clean(rows[-1][k] + " " + v)
    return rows


# ----------------------------------------------------------------- yds düzeni
YDS_POS = {"1": "v", "2": "adj", "3": "n", "4": "adv", "5": "conj", "6": "phr"}


def extract_yds(pdf):
    rows, pos = [], ""
    for page in pdf.pages[1:]:  # ilk sayfa kapak + içindekiler
        after_meaning = True
        for _, ws in page_lines(page.extract_words(extra_attrs=["fontname", "size"])):
            text = " ".join(w["text"] for w in ws)
            m = re.match(r"([1-6])\. (Fiiller|Sıfatlar|İsimler|Zarflar|Bağlaçlar|Phrasal)", text)
            if m:
                pos = YDS_POS[m.group(1)]
                continue
            col = [w for w in ws if 70 <= w["x0"] < 203]
            if not pos or not col or text.startswith(("#", "(")) and "kelime)" in text or text.startswith("# ") or ws[0]["top"] > 800:
                continue
            bold = "Bold" in col[0]["fontname"]
            t = " ".join(w["text"] for w in col)
            if bold and after_meaning:
                rows.append({"word": t, "pronunciation": "", "turkish": "", "pos": pos})
                after_meaning = False
            elif bold:
                rows[-1]["word"] += " " + t
            elif rows:
                rows[-1]["turkish"] = clean(rows[-1]["turkish"] + " " + t)
                after_meaning = True
    return rows


# --------------------------------------------------------------- gun60 düzeni
KARSILIK = re.compile(r"^T.rk.e Kar..l...\s*:\s*(.*)$")
FIELD = re.compile(r"^(.rnek C.mle|.evirisi|E. ya da|Z.t Anl|Di.er Hal)")
POS_LINE = re.compile(r"^\(([a-z]+)\)?(?:\s*/\s*\(?[a-z]+)?\)$")
FOOT = re.compile(r"iremyayincilik|GÜRCAN|60 GÜNDE")


def extract_gun60(pdf):
    rows = []
    for page in pdf.pages:
        lines = [l.strip() for l in (page.extract_text() or "").split("\n") if l.strip()]
        body = "\n".join(lines)
        for i, line in enumerate(lines):
            m = KARSILIK.match(line)
            if not m or i < 2:
                continue
            pm = POS_LINE.match(lines[i - 1])
            if pm:
                head, pos = lines[i - 2], pm.group(1)
            else:
                pm = re.match(r"^(.*?)\s*\(([a-z]+)[^)]*\)$", lines[i - 1])
                head, pos = (pm.group(1), pm.group(2)) if pm else (lines[i - 1], "")
            tr = m.group(1)
            for nxt in lines[i + 1:i + 4]:
                if FIELD.match(nxt) or FOOT.search(nxt):
                    break
                tr += " " + nxt
            rows.append({"word": head, "pronunciation": "", "turkish": clean(tr), "pos": pos})
        if "Kelime Türkçe Karşılığı Eş / Yakın" in body:
            rows += gun60_table(page)
        if "PHRASAL VERB / DEFINITION" in body or "stop short of :" in body:
            rows += gun60_phrasal(page)
    return rows


def gun60_table(page):
    out, started, xs = [], False, None
    for _, ws in page_lines(page.extract_words()):
        text = " ".join(w["text"] for w in ws)
        if text.startswith("Kelime Türkçe"):
            started = True
            # sütun başlangıçları satırlardan bulunur: en sık görülen x0 değerleri
            xs = column_starts(page)
            continue
        if not started or FOOT.search(text):
            continue
        en, tr = join(ws, 0, xs[1] - 3), join(ws, xs[1] - 3, xs[2] - 3)
        if en and tr:
            out.append({"word": en, "pronunciation": "", "turkish": tr, "pos": ""})
    return out


def column_starts(page):
    from collections import Counter
    c = Counter()
    for _, ws in page_lines(page.extract_words()):
        prev = None
        for w in ws:
            if prev is None or w["x0"] - prev > 8:
                c[round(w["x0"])] += 1
            prev = w["x1"]
    merged = []
    for x, n in sorted(c.items()):
        if merged and x - merged[-1][0] <= 3:
            merged[-1][1] += n
        else:
            merged.append([x, n])
    return sorted(x for x, _ in sorted(merged, key=lambda t: -t[1])[:3])


def gun60_phrasal(page):
    out = []
    for lo, hi in ((0, 0.5), (0.5, 1)):
        x0 = split_x(page)
        box = (0, 0, x0, page.height) if lo == 0 else (x0, 0, page.width, page.height)
        for line in (page.crop(box).extract_text() or "").split("\n"):
            m = re.match(r"^([a-z][a-z /()]+?)\s*:\s*(.+)$", line.strip())
            if m:
                out.append({"word": m.group(1), "pronunciation": "", "turkish": m.group(2), "pos": "phr"})
    return out


def split_x(page):
    """İki sütunlu sayfada ikinci sütunun başlangıcı (iki nokta üst üsteye göre)."""
    starts = []
    for _, ws in page_lines(page.extract_words()):
        colons = [i for i, w in enumerate(ws) if w["text"] == ":"]
        if len(colons) == 2:
            gap = max(range(colons[0] + 1, colons[1]), key=lambda i: ws[i]["x0"] - ws[i - 1]["x1"])
            starts.append(ws[gap]["x0"])
    starts.sort()
    return starts[len(starts) // 2] - 4 if starts else page.width / 2


# ------------------------------------------------------------------- birleştir
def detect(pdf):
    head = "\n".join((p.extract_text() or "") for p in pdf.pages[:5])
    if "S.N English" in head:
        return "zafer", extract_zafer
    if "Eş anlamlılar Örnek cümle" in head:
        return "yds", extract_yds
    if re.search(r"T.rk.e Kar..l", head):
        return "gun60", extract_gun60
    raise SystemExit("Tanınmayan PDF düzeni")


def merge(base, rows, source):
    """[base] listesini yerinde günceller. Dönen: (yeni, tekrar, pdf içi tekrar) sayıları."""
    index = {normalize_word(r["word"]): r for r in base}
    next_id = max((r["sn"] for r in base), default=0) + 1
    new = dup = inner = 0
    seen = set()
    for row in rows:
        key = normalize_word(row["word"])
        if not key:
            continue
        if key in seen:
            inner += 1
            continue
        seen.add(key)
        old = index.get(key)
        if old is not None:
            dup += 1
            for f in ("turkish", "pronunciation", "pos"):
                if not old.get(f) and row.get(f):
                    old[f] = row[f]
            if source not in old.setdefault("sources", []):
                old["sources"].append(source)
            continue
        rec = {"sn": next_id, "word": key, "pronunciation": clean(row["pronunciation"]),
               "turkish": clean(row["turkish"]), "pos": row["pos"], "sources": [source]}
        base.append(rec)
        index[key] = rec
        next_id += 1
        new += 1
    return new, dup, inner


def main():
    import pdfplumber
    logging.disable(logging.WARNING)
    sys.stdout.reconfigure(encoding="utf-8")
    if len(sys.argv) < 2:
        raise SystemExit(__doc__)
    base = json.load(open(BASE, encoding="utf-8"))
    report = {"base": len(base), "pdfs": []}
    for path in sys.argv[1:]:
        name = os.path.basename(path)
        with pdfplumber.open(path) as pdf:
            layout, fn = detect(pdf)
            rows = fn(pdf)
        new, dup, inner = merge(base, rows, name)
        report["pdfs"].append({"file": name, "layout": layout, "entries": len(rows),
                               "unique": new + dup, "new": new, "existing": dup, "repeated_inside": inner})
        print(f"{name}\n  düzen={layout} girdi={len(rows)} benzersiz={new + dup} "
              f"yeni={new} tekrar={dup} pdf içi tekrar={inner}")
    report["total"] = len(base)
    json.dump(base, open(MERGED, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    json.dump(report, open(REPORT, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print(f"toplam: {report['base']} -> {report['total']}")
    print("Türkçesi boş:", [r["word"] for r in base if not r["turkish"]])


if __name__ == "__main__":
    main()
