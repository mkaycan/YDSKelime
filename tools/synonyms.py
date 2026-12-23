"""Kelime eş anlamlıları (synonyms) yükleyici ve katı doğrulayıcı.

Kaynak dosya: data/synonyms.txt
Satır biçimi: id|syn1, syn2, syn3
"""
import os
import re

_WS = re.compile(r"\s+")


def _norm(s):
    return _WS.sub(" ", s.replace("ʼ", "'").replace("’", "'")).strip().lower()


def parse_lines(lines, source="<input>"):
    """Satırları katı biçimde ayrıştırır; hatalı biçim, boş değer veya yinelenen id hata fırlatır."""
    out = {}
    for ln, raw in enumerate(lines, 1):
        line = raw.rstrip("\r\n")
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        parts = line.split("|")
        if len(parts) != 2:
            raise ValueError(
                f"{source}:{ln} tam 2 alan (id|syn1, syn2) bekleniyor, {len(parts)} bulundu: {line[:80]}"
            )
        id_s, syn_s = parts[0].strip(), parts[1].strip()
        if not id_s.isdigit() or int(id_s) <= 0:
            raise ValueError(f"{source}:{ln} geçersiz kelime kimliği: {id_s!r}")
        sn = int(id_s)
        if sn in out:
            raise ValueError(f"{source}:{ln} yinelenen kelime kimliği: {sn}")
        items = [_WS.sub(" ", p).strip() for p in syn_s.split(",") if p.strip()]
        if not items:
            raise ValueError(f"{source}:{ln} en az bir eş anlamlı gereklidir (id={sn})")
        seen = set()
        deduped = []
        for it in items:
            k = _norm(it)
            if k not in seen:
                seen.add(k)
                deduped.append(it)
        out[sn] = ", ".join(deduped)
    return out


def load(root):
    path = os.path.join(root, "data", "synonyms.txt")
    if not os.path.exists(path):
        return {}
    with open(path, encoding="utf-8") as f:
        return parse_lines(f, source=path)


def validate(entries, words_by_id):
    """Yetim kimlik bulunmadığını ve hiçbir kelimenin kendisini eş anlamlı olarak listelemediğini doğrular."""
    unknown = sorted(set(entries) - set(words_by_id))
    if unknown:
        raise ValueError(f"Veri setinde bulunmayan eş anlamlı kimlikleri: {unknown[:10]}")
    for sn, syn_str in entries.items():
        w_key = _norm(words_by_id[sn])
        syns = [_norm(s) for s in syn_str.split(",") if s.strip()]
        if w_key in syns:
            raise ValueError(f"id={sn} ({words_by_id[sn]}): kelime kendisini eş anlamlı olarak içeriyor")
