"""Edat ve bağlaç kullanım analizi (usage_function, usage_reason) yükleyici ve katı doğrulayıcı.

Kaynak dosya: data/prep_conj_usage.txt
Satır biçimi: id|işlev|gerekçe
"""
import os


def parse_lines(lines, source="<input>"):
    """Satırları katı biçimde ayrıştırır; beklenmeyen '|' ayracı, boş alan veya yinelenen id hata fırlatır."""
    out = {}
    for ln, raw in enumerate(lines, 1):
        line = raw.rstrip("\r\n")
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        parts = line.split("|")
        if len(parts) != 3:
            raise ValueError(
                f"{source}:{ln} tam 3 alan (id|işlev|gerekçe) bekleniyor, {len(parts)} bulundu: {line[:80]}"
            )
        id_s, func, reason = (p.strip() for p in parts)
        if not id_s.isdigit() or int(id_s) <= 0:
            raise ValueError(f"{source}:{ln} geçersiz kelime kimliği: {id_s!r}")
        sn = int(id_s)
        if sn in out:
            raise ValueError(f"{source}:{ln} yinelenen kelime kimliği: {sn}")
        if not func or not reason:
            raise ValueError(f"{source}:{ln} işlev ve gerekçe alanları boş olamaz (id={sn})")
        out[sn] = (func, reason)
    return out


def load(root):
    path = os.path.join(root, "data", "prep_conj_usage.txt")
    with open(path, encoding="utf-8") as f:
        return parse_lines(f, source=path)


def validate(entries, pos_by_id):
    """Tüm edat/bağlaçların kapsandığını ve yetim kimlik bulunmadığını doğrular."""
    unknown = sorted(set(entries) - set(pos_by_id))
    if unknown:
        raise ValueError(f"Veri setinde bulunmayan kullanım kimlikleri: {unknown}")
    required = {sn for sn, code in pos_by_id.items() if code in ("prep", "conj")}
    missing = sorted(required - set(entries))
    if missing:
        raise ValueError(f"Kullanım analizi eksik edat/bağlaç kimlikleri: {missing}")
