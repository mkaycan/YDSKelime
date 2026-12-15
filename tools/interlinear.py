"""Satır altı (interlineer) çeviri: örnek cümleyi sırayla [İngilizce parça, kısa Türkçe karşılık] çiftlerine böler.

glosses.py'nin sözlük karşılıklarından ("yönetmek, başarmak") cümlenin akıcı Türkçesine en çok uyan TEK anlam seçilir.
Bitişik kalıplar ("in order to") tek parça olur. data/gloss/interlinear.txt elle verilen karşılıkları tutar:
  kelime=karşılık            her cümlede
  id|kelime=karşılık;...     yalnızca o cümlede (kalıp da olabilir: 12|give up=vazgeçmek)
"""
import os
import re

from glosses import IRREGULAR, TOKEN, VERB_FORMS_PAST, clean_tr

SOFT = {"k": "ğ", "p": "b", "t": "d", "ç": "c", "g": "ğ"}
LIGHT = {"etmek", "olmak", "yapmak", "vermek", "almak", "ve", "bir", "ile", "için", "gibi", "çok", "en", "da", "de", "daha", "kendi", "şey"}
VOW = "aeıioöuü"


def lower_tr(s):
    return s.replace("I", "ı").replace("İ", "i").lower()


def stem(w):
    w = re.sub(r"(m[ae]k)$", "", w) if len(w) > 4 else w
    return w


def stems(w):
    s = stem(w)
    out = {s}
    if len(s) > 2 and s[-1] in SOFT:
        out.add(s[:-1] + SOFT[s[-1]])
    if len(s) > 3 and s[-1] in VOW and w != s:           # başla-mak -> başl(ıyor)
        out.add(s[:-1])
    if len(s) > 4 and s[-2] in VOW and s[-1] not in VOW:  # şehir -> şehr-i
        out.add(s[:-2] + s[-1])
    return out


def match(sense, target):
    """Anlamın sözcüklerinden kaçı akıcı çeviride (kök olarak) geçiyor? 0..1"""
    ws = [w for w in re.findall(r"[a-zçğıöşüâîû]+", lower_tr(sense)) if w not in LIGHT] or \
         re.findall(r"[a-zçğıöşüâîû]+", lower_tr(sense))
    if not ws:
        return 0.0
    hit = 0
    for w in ws:
        if any((t.startswith(st) if len(st) > 2 else t[:len(st)] == st and len(t) <= len(st) + 6)
               for st in stems(w) for t in target):
            hit += 1
    return hit / len(ws)


def senses(g):
    """'1) Bağlı, Sınırlı (Be Bound To)' -> ['bağlı', 'sınırlı']"""
    g = re.sub(r"\b\d\)", ";", g)
    g = re.sub(r"(?<=[^\W\d_])\(([^)\W]{1,3})\)(?=[^\W\d_])", r"\1", g)          # azal(t)mak -> azaltmak
    g2 = re.sub(r"\([^)]*\)?", " ", g)
    g2 = g2 if re.search(r"[^\W\d_]", g2) else re.sub(r"[()]", " ", g)
    parts = [re.sub(r"\s+", " ", p).strip(" .=:") for p in re.split(r"[;,:=]|\s/\s", g2)]
    return [p for p in parts if p]


ADVERBS = {"not", "never", "also", "always", "often", "usually", "already", "just", "still", "ever", "only", "now", "recently", "once"}
BASE_PP = {"become", "come", "run", "cut", "put", "set", "hit", "hurt", "cost", "let", "shut", "spread", "split", "read", "upset", "cast", "burst", "bound"}
MODALS = {"can": "-ebilir", "could": "-ebilirdi", "may": "-ebilir", "might": "-ebilir", "must": "-meli", "should": "-meli", "shall": "-ecek",
          "will": "-ecek", "would": "-erdi", "cannot": "-emez", "can't": "-emez", "won't": "-meyecek", "couldn't": "-emedi",
          "wouldn't": "-mezdi", "shouldn't": "-memeli", "don't": "-me", "doesn't": "-mez", "didn't": "-medi"}
BE = {"is": ("-dir", "-ilir", "-iyor"), "are": ("-dir", "-ilir", "-iyor"), "am": ("-im", "-ilirim", "-iyorum"), "was": ("idi", "-ildi", "-iyordu"),
      "were": ("idi", "-ildi", "-iyordu"), "be": ("olmak", "-ilmek", "-iyor olmak"), "been": ("olmuş", "-ilmiş", "-mekte"), "being": ("olan", "-ilen", "-ilen")}
FIXED = {"the": "(belirli)", "a": "bir", "an": "bir", "of": "-nin", "from": "-den", "than": "-den", "and": "ve", "with": "ile"}


def participle(w):
    return w in BASE_PP or w.endswith("ed") or w.endswith("en") and w in IRREGULAR or w in VERB_FORMS_PAST


def function_word(toks, i, glosses):
    """Dilbilgisel sözcükler için cümledeki görevine göre kısa karşılık; değilse None."""
    w = toks[i]
    j = i + 1
    while j < len(toks) and (toks[j] in ADVERBS or toks[j].endswith("ly")):
        j += 1
    nxt = toks[j] if j < len(toks) else ""
    if w in FIXED:
        return FIXED[w]
    if w in MODALS:
        return MODALS[w]
    if w in BE:
        plain, passive, prog = BE[w]
        return prog if nxt.endswith("ing") and w != "being" and len(nxt) > 5 else passive if participle(nxt) else plain
    if w in ("have", "has", "had", "having") and (participle(nxt) or nxt == "been"):
        return {"had": "-mişti", "having": "-miş olarak"}.get(w, "-miş")
    if w == "had" and nxt != "to":
        return "sahipti"
    if w in ("do", "does", "did"):
        if "not" in toks[i + 1:j + 1] or i == 0 or (nxt and verb_like(glosses.get(nxt, "")) and w != "do"):
            return {"did": "(geçmiş)"}.get(w, "(yardımcı)")
        return None
    if w == "not":
        return "-me" if i and toks[i - 1] in ("do", "does", "did", "to", "could", "would", "should", "will", "can", "may", "must", "might") else "değil"
    if w == "to":
        n = toks[i + 1] if i + 1 < len(toks) else ""
        inflected = n.endswith("ing") and n != "bring" or n.endswith("s") and not n.endswith(("ss", "us")) or n.endswith("ed") and not n.endswith("eed")
        return "-mek" if n == "be" or verb_like(glosses.get(n, "")) and not inflected else "-e"
    if w == "that":
        return "o" if i == 0 else "ki"
    return None


# "There is/are (no)" tek parçadır: (olumsuz mu, geçmiş mi) -> karşılık
THERE = re.compile(r"there (is|are|was|were)(?: (no|not))?(?= |$)")
EXISTS = {(False, False): "var", (True, False): "yok", (False, True): "vardı", (True, True): "yoktu"}

# Akıcı çeviride iz bırakmayan edatlar için kısa varsayılan
PREP = {"in": "-de", "on": "üzerinde", "at": "-de"}


def verb_like(g):
    g = re.sub(r"\([^)]*\)", " ", g)
    return bool(re.search(r"m[ae]k\b", lower_tr(g.split(";")[0])))


def load(root):
    every, own = {}, {}
    p = os.path.join(root, "data", "gloss", "interlinear.txt")
    if os.path.exists(p):
        for line in open(p, encoding="utf-8"):
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            head, bar, rest = line.partition("|")
            if bar and head.isdigit():
                for e in rest.split(";"):
                    k, _, v = e.partition("=")
                    own.setdefault(int(head), {})[k.strip().lower()] = v.strip()
            else:
                k, _, v = line.partition("=")
                every[k.strip().lower()] = v.strip()
    return every, own


def segments(sn, sentence, glosses, example_tr, every, own, stats=None):
    """-> ([[parça, karşılık]], [karşılığı bulunamayan ya da kuşkulu parçalar])"""
    spans = [(m.start(), m.end()) for m in TOKEN.finditer(sentence)]
    toks = [sentence[a:b].lower() for a, b in spans]
    target = re.findall(r"[a-zçğıöşüâîû]+", lower_tr(example_tr))
    mine = own.get(sn, {})
    out, missing, i = [], [], 0
    used, end = {}, 0
    while i < len(toks):
        n, g, fixed = 1, None, False
        for k in range(min(6, len(toks) - i), 0, -1):       # elle verilen
            key = " ".join(toks[i:i + k])
            if key in mine or (k == 1 and key in every and toks[i] not in used):
                n, g, fixed = k, mine.get(key) or every[key], True
                break
        exists = THERE.match(" ".join(toks[i:i + 3]))
        if exists and not any(k.startswith("there") for k in mine):
            n, g, fixed = len(exists.group(0).split()), EXISTS[bool(exists.group(2)), exists.group(1) in ("was", "were")], True
        if g is None:
            g = glosses.get(toks[i])
            short = None if (g or "").startswith("(") and toks[i] not in FIXED and " " in (g or "")[:(g or "").find(")")] else function_word(toks, i, glosses)
            if toks[i] in FIXED and re.match(r"\((?!belirli)[^)]* [^)]*\)", g or ""):
                short = None
            if short:
                g, fixed = short, True
            m = re.match(r"\(([^)]*)\)\s*(\S.*)", g or "")
            if m:
                part = [x.lower() for x in TOKEN.findall(m.group(1))]
                if toks[i] in part and len(part) > 1:
                    if toks[i:i + len(part)] == part:
                        n, g = len(part), m.group(2)
                    elif m.group(1) in used:                 # kalıbın ayrı düşen devamı
                        g, fixed = "(" + used[m.group(1)] + ")", True
                    else:
                        g = m.group(2)
                    key = m.group(1)
                else:
                    key = None
            else:
                key = None
        else:
            key = None
        # Noktalama komşu parçaya yapışır; aradaki rakamlar ("1945") kendi sütununu alır.
        a, b = spans[i][0], spans[i + n - 1][1]
        before = sentence[end:a]
        for num in re.findall(r"\S*\d\S*(?=\s)", before):
            out.append([num, num.strip(".,;:!?()\"'")])
        a -= len(re.search(r"[^\s]*$", before).group(0))
        limit = spans[i + n][0] if i + n < len(spans) else len(sentence)
        b += len(re.match(r"\S*", sentence[b:limit]).group(0))
        end = b
        text = sentence[a:b]
        if not g:
            missing.append(text)
            out.append([text, ""])
        elif fixed:
            if g.endswith("?"):
                g = g[:-1]
                missing.append(f"{text.strip('.,;')} = {g}")
            out.append([text, g])
        else:
            cand = senses(clean_tr(g)) or [g]
            score = [match(c, target) for c in cand]
            best = max(range(len(cand)), key=lambda j: (score[j], -j))
            tr = cand[best]
            if n == 1 and toks[i] in PREP and (score[best] == 0 or tr.startswith("-de")):
                tr = PREP[toks[i]]
            if len(tr) > 1 and not text[0].isupper() or i == 0:
                tr = lower_tr(tr) if not re.match(r"[A-ZÇĞİÖŞÜ][a-zçğıöşü]+$", tr) or text[0].islower() or i == 0 else tr
            if stats is not None:
                stats.append((sn, " ".join(toks[i:i + n]), tr, cand, score[best]))
            if key:
                used[key] = tr
            out.append([text, tr])
        i += n
    for num in re.findall(r"\S+", sentence[end:]):
        out.append([num, num.strip(".,;:!?()\"'")])
    return out, missing
