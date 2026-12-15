"""İngilizce ses birimleri -> Türkçe okunuş (pronunciation_tr).

data/phonemes.tsv: Windows'un çevrimdışı en-US sesinin (Microsoft Zira, SAPI) her sözcük için verdiği ses
birimleri. Buradan elde edilen okunuş Amerikan İngilizcesidir. Yazım yöntemi (PDF'deki okunuşlarla aynı düzen):
  ae,eh=e  ah,aa=a  ax=ı  ih,iy=i  uh,uw=u  ao=o  ow=ou  ey=ey  ay=ay  aw=au  oy=oy  er=ör (vurgusuz ır)
  ch=ç jh=c sh=ş zh=j th=th dh=d ng=ng y=y w=w
data/pronunciation_fix.txt: elle düzeltilenler (id|okunuş[|neden]; neden yazılırsa kayıt needs_review olur).
"""
import os
import re

NAMES = {i + 10: n for i, n in enumerate(
    "aa ae ah ao aw ax ay b ch d dh eh er ey f g h ih iy jh k l m n ng ow oy p r s sh t th uh uw v w y z zh".split())}
TR = {"aa": "a", "ae": "e", "ah": "a", "ao": "o", "aw": "au", "ax": "ı", "ay": "ay", "b": "b", "ch": "ç", "d": "d",
      "dh": "d", "eh": "e", "ey": "ey", "f": "f", "g": "g", "h": "h", "ih": "i", "iy": "i", "jh": "c", "k": "k",
      "l": "l", "m": "m", "n": "n", "ng": "ng", "ow": "ou", "oy": "oy", "p": "p", "r": "r", "s": "s", "sh": "ş",
      "t": "t", "th": "th", "uh": "u", "uw": "u", "v": "v", "w": "w", "y": "y", "z": "z", "zh": "j"}
VOWELS = {"aa", "ae", "ah", "ao", "aw", "ax", "ay", "eh", "er", "ey", "ih", "iy", "ow", "oy", "uh", "uw"}
FINAL_STRESS = re.compile(r"(confer|defer|deter|infer|refer|prefer|transfer|occur|incur|concur|spur|stir|blur|neur)$")
# 'er' hecesi vurgusuz olan önek, sonek ve sözcükler
WEAK_FIRST = re.compile(r"^(per(?!il|son|mit|vert|fume|fect|iod|manent)|pur|sur(?!face|geon|gery|plus|vey$|ly)|for)")
WEAK_PREFIX = re.compile(r"^(inter|under|over|super|hyper|enter|after|ever)")
WEAK_LAST = re.compile(r"(wards?|hazard|govern|modern|pattern|western|standard|effort|comfort|cupboard|stubborn|ered)$")
WEAK_WORD = {"exacerbate", "expertise", "insurmountable", "property", "elderly", "entirely", "hazardous"}
SMALL = {"a": "ı", "the": "dı", "of": "ıv", "to": "tu", "for": "for", "and": "end", "or": "or"}


def to_turkish(word, codes):
    ph = [NAMES[int(c)] for c in codes.split() if int(c) in NAMES]
    vowels = [i for i, n in enumerate(ph) if n in VOWELS]
    out = []
    for i, n in enumerate(ph):
        nxt = ph[i + 1] if i + 1 < len(ph) else ""
        prev = ph[i - 1] if i else ""
        if n == "er":
            first, last = i == vowels[0], i == vowels[-1]
            after = next((n2 for n2 in ph[i + 1:] if n2 != "r"), "")  # motor bazen er + r verir
            closed = after != "" and after not in VOWELS
            if len(vowels) == 1 or (last and FINAL_STRESS.search(word)):
                s = "ör"
            elif not closed:
                s = "ör" if first and nxt and word[0] not in "aeio" else "ır"
            elif (word in WEAK_WORD or prev in ("ay", "aw") or (first and WEAK_FIRST.search(word))
                  or (last and WEAK_LAST.search(word)) or (i == vowels[min(1, len(vowels) - 1)] and WEAK_PREFIX.search(word))):
                s = "ır"
            else:
                s = "ör"
        elif n == "r" and prev == "er":
            s = ""
        elif n == "ng" and nxt in ("k", "g"):
            s = "n"
        else:
            s = TR[n]
        if n == prev and n not in VOWELS:
            s = ""
        out.append(s)
    return "".join(out)


def load(root):
    """-> (sözcük -> okunuş, {id: (okunuş, belirsizlik nedeni | None)})"""
    lex = {}
    for line in open(os.path.join(root, "data", "phonemes.tsv"), encoding="utf-8"):
        w, _, codes = line.rstrip("\n").partition("\t")
        lex[w] = SMALL.get(w) or to_turkish(w, codes)
    fix = {}
    path = os.path.join(root, "data", "pronunciation_fix.txt")
    if os.path.exists(path):
        for line in open(path, encoding="utf-8"):
            p = line.strip().split("|")
            if len(p) >= 2 and p[0].isdigit():
                fix[int(p[0])] = (p[1], p[2] if len(p) > 2 else None)
    return lex, fix


def spoken(word):
    """Sözlük girdisinin seslendirilen hâli: 'set off, out' -> 'set off'."""
    return (re.sub(r"\s*\([^)]*\)", "", word).split(",")[0].replace("…", " ")
            .replace("sth.", "something").replace("/", " or ").strip())


def pronounce(sn, word, lex, fix):
    """-> (okunuş, neden | None). Sözcüğün sesi bilinmiyorsa uydurulmaz: boş okunuş + neden."""
    known = fix.get(sn)
    if known and known[0]:
        return known
    parts = [lex.get(t.strip(".,").lower()) for t in spoken(word).split() if t.strip(".,")]
    if not parts or not all(parts):
        return "", "Türkçe okunuşu üretilemedi."
    joined = " ".join(parts)
    return joined.replace(" or ", " / ") if "/" in word else joined, known[1] if known else None
