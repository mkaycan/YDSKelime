"""Örnek cümlelerdeki her kelime için Türkçe karşılık üretir (build_words.py kullanır).

Öncelik sırası:
  1. data/gloss/overrides.txt  (cümleye özel karşılık:  id|kelime=anlam;kelime=anlam)
  2. cümlede geçen çok kelimeli kalıplar (data/gloss/phrases.txt ve kelimenin kendi kalıbı)
  3. kelimenin kendisi ise words.json'daki Türkçesi
  4. data/gloss/lexicon*.txt   (n: isim, v: fiil, a: sıfat; komşu kelimelere göre seçilir)
  5. PDF'deki başka bir kelimenin Türkçesi
Bulunamayan kelime uydurulmaz; boş bırakılır ve kayıt needs_review olur.
"""
import glob
import os
import re

TOKEN = re.compile(r"[A-Za-zÀ-ÿĀ-ž]+(?:'[A-Za-z]+)*(?:-[A-Za-zÀ-ÿĀ-ž]+)*")

IRREGULAR = {}
for _l in """be:am,is,are,was,were,been|become:became|begin:began,begun|bite:bit,bitten|blow:blew,blown|break:broke,broken|bring:brought
build:built|burn:burnt|buy:bought|catch:caught|choose:chose,chosen|come:came|do:did,does,done|draw:drew,drawn|drink:drank,drunk|drive:drove,driven|eat:ate,eaten
fall:fell,fallen|feed:fed|feel:felt|fight:fought|find:found|fly:flew,flown|forbid:forbade,forbidden|forget:forgot,forgotten|freeze:froze,frozen|get:got,gotten|give:gave,given|go:went,gone,goes
grow:grew,grown|have:has,had|hear:heard|hide:hid,hidden|hold:held|keep:kept|know:knew,known|lay:laid|lead:led|leave:left|lose:lost|make:made|mean:meant|meet:met|pay:paid
ride:rode,ridden|rise:rose,risen|run:ran|say:said|see:saw,seen|sell:sold|send:sent|shake:shook,shaken|show:shown|sing:sang,sung|sink:sank,sunk|sit:sat|sleep:slept|speak:spoke,spoken|spend:spent
stand:stood|steal:stole,stolen|stick:stuck|sting:stung|strike:struck|swim:swam,swum|take:took,taken|teach:taught|tell:told|think:thought|throw:threw,thrown|understand:understood|wake:woke,woken|wear:wore,worn
weave:wove,woven|win:won|withdraw:withdrew,withdrawn|withhold:withheld|write:wrote,written|dig:dug|shoot:shot|swell:swollen|arise:arose,arisen|overcome:overcame|undertake:undertook,undertaken|seek:sought|deal:dealt|bear:bore,borne|foresee:foresaw,foreseen
man:men|woman:women|child:children|foot:feet|tooth:teeth|mouse:mice|wolf:wolves|thief:thieves|leaf:leaves|life:lives|wife:wives|half:halves|phenomenon:phenomena|criterion:criteria|fisherman:fishermen|hypothesis:hypotheses|analysis:analyses|crisis:crises""".replace("\n", "|").split("|"):
    _b, _f = _l.split(":")
    for _x in _f.split(","):
        IRREGULAR.setdefault(_x, _b)

VERB_FORMS_PAST = set(IRREGULAR) - {"men", "women", "children", "feet", "teeth", "mice", "wolves", "thieves", "leaves", "lives",
                                    "wives", "halves", "phenomena", "criteria", "fishermen", "hypotheses", "analyses", "crises"}

DET = set("a an the this that these those his her its their our my your no any some every each another many few several most all of in "
          "for with by from on at about into under over between without during after before against through among both two three four "
          "five ten one first second third last next other more less much such".split())
MODAL = set("to can could may might must shall should will would cannot not do does did don't never also always often usually "
            "who they we you i he she it help helps helped let".split())


def lemmas(w):
    """olası kök biçimler: (kök, fiil_mi)"""
    out = [(w, None)]
    base = w
    if w.endswith("'s"):
        base = w[:-2]
        out.append((base, False))
    elif w.endswith("s'"):
        base = w[:-1]
    if base in IRREGULAR:
        out.append((IRREGULAR[base], base in VERB_FORMS_PAST))
    for suf, reps, verb in (("ies", ("y",), None), ("ied", ("y",), True), ("es", ("e", ""), None), ("s", ("",), None),
                            ("ed", ("e", ""), True), ("ing", ("e", ""), True)):
        if base.endswith(suf) and len(base) > len(suf) + 1:
            b = base[: -len(suf)]
            out += [(b + r, verb) for r in reps]
            if suf in ("ed", "ing") and len(b) > 3 and b[-1] == b[-2]:
                out.append((b[:-1], True))
            if suf == "ing" and b.endswith("y"):
                out.append((b[:-1] + "ie", True))
    return out


def parse_lex(root):
    lex = {}
    for p in sorted(glob.glob(os.path.join(root, "data", "gloss", "lexicon*.txt"))):
        for line in open(p, encoding="utf-8"):
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            for ent in line.split(";"):
                if not ent.strip():
                    continue
                k, _, v = ent.partition("=")
                lex[k.strip().lower()] = v.strip()
    return lex


def split_pos(v):
    if not re.match(r"[nva]:", v):
        return None
    return {p[0]: p[2:].strip() for p in v.split("|")}


def clean_tr(t):
    t = re.sub(r"\b\d\)\s*", "", t).strip().rstrip(".")
    return t


class Glosser:
    def __init__(self, root, records):
        self.lex = parse_lex(root)
        self.heads, self.phr = {}, {}
        for r in records:
            w = r["word"].lower()
            w = re.sub(r"\s*\([^)]*\)", "", w).strip()
            if " " not in w:
                self.heads.setdefault(w, clean_tr(r["turkish"]))
        self.over, self.verbs = {}, set()
        p = os.path.join(root, "data", "gloss", "overrides.txt")
        if os.path.exists(p):
            for line in open(p, encoding="utf-8"):
                line = line.strip()
                if not line or line.startswith("#"):
                    continue
                if line.startswith("@v"):
                    self.verbs |= {(int(a), b) for a, b in (x.split(":") for x in line[2:].split())}
                    continue
                sn, _, rest = line.partition("|")
                for ent in rest.split(";"):
                    if ent.strip():
                        k, _, v = ent.partition("=")
                        self.over.setdefault(int(sn), {})[k.strip().lower()] = v.strip()
        p = os.path.join(root, "data", "gloss", "phrases.txt")
        if os.path.exists(p):
            for line in open(p, encoding="utf-8"):
                line = line.strip()
                if line and not line.startswith("#"):
                    k, _, v = line.partition("=")
                    self.phr[tuple(k.strip().lower().split())] = v.strip()
        self.ambiguous = []

    def pick(self, pos, toks, i, verbish):
        w = toks[i]
        prev = toks[i - 1] if i else ""
        nxt = toks[i + 1] if i + 1 < len(toks) else ""
        if verbish and "v" in pos:
            return pos["v"]
        if "v" in pos and prev in MODAL and not (prev == "it" and "a" in pos):
            return pos["v"]
        if "a" in pos and "n" not in pos:
            if prev in DET or prev in ("is", "are", "was", "were", "be", "very", "more", "so", "and", "become", "becomes"):
                return pos["a"]
        if "n" in pos and "a" not in pos:
            if prev in DET or prev.endswith("'s") or nxt in ("of", "is", "are", "was", "were", "has", "have", "can", "may", "will", "in", "that"):
                return pos["n"]
        if "n" in pos and "a" in pos:
            if nxt in ("", "of", "is", "are", "was", "were", "has", "have", "can", "may", "will", "and", "to", "in", "about", "against"):
                return pos["n"]
            return pos["a"]
        return None

    def lookup(self, toks, i, sn):
        w = toks[i]
        for lem, verb in lemmas(w):
            v = self.lex.get(lem)
            if v:
                pos = split_pos(v)
                if not pos:
                    return v
                if "v" in pos and (sn, w) in self.verbs:
                    return pos["v"]
                g = self.pick(pos, toks, i, verb)
                if g:
                    return g
                self.ambiguous.append((sn, w, " ".join(toks)))
                return pos.get("n") or pos.get("a") or pos["v"]
        for lem, verb in lemmas(w):
            if lem in self.heads:
                return self.heads[lem]
        return None

    def glosses(self, sn, sentence, form, turkish):
        """-> ({kelime: karşılık}, [karşılığı bulunamayanlar])"""
        low = sentence.replace("’", "'").lower()
        spans = [(m.group(0), m.start(), m.end()) for m in TOKEN.finditer(low)]
        toks = [s[0] for s in spans]
        res, missing = {}, []
        own = self.over.get(sn, {})
        m = re.search(r"(?<![a-z])" + re.escape(form.lower()) + r"(?![a-z])", low)
        f0, f1 = (m.start(), m.end()) if m else (-1, -1)
        in_phrase = {}
        for i in range(len(toks)):
            for n in (5, 4, 3, 2):
                part = tuple(toks[i:i + n])
                if len(part) < n:
                    continue
                hit = self.phr.get(part)
                if not hit:
                    for lem, _ in lemmas(part[0])[1:]:
                        hit = self.phr.get((lem,) + part[1:])
                        if hit:
                            break
                if hit:
                    for j in range(i, i + n):
                        in_phrase.setdefault(j, "(" + " ".join(part) + ") " + hit)
                    break
        for i, (w, s, e) in enumerate(spans):
            if w in own:
                g = own[w]
            elif f0 <= s and e <= f1:
                multi = " " in form
                g = ("(" + form.lower() + ") " if multi else "") + clean_tr(turkish)
            elif i in in_phrase:
                g = in_phrase[i]
            else:
                g = self.lookup(toks, i, sn)
            if g:
                # aynı kelime iki kez geçiyorsa kelimenin kendi (hedef) anlamı korunur
                if w not in res or (f0 <= s and e <= f1):
                    res[w] = g
            else:
                missing.append(w)
        return res, missing
