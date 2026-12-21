#!/usr/bin/env python3
"""
Mevcut Android YDSKelime Room SQLite veritabanından (yds_kelime.db)
cross-platform uygulamadaki "Tek Tıkla Supabase Aktarımı" ekranına doğrudan
yüklenebilecek JSON yedeği üretir.

Kullanım:
    python cross-platform/supabase/scripts/export_android_db.py yds_kelime.db -o yds_backup.json
"""

from __future__ import annotations

import argparse
import datetime as dt
import json
import sqlite3
from pathlib import Path


def table_exists(conn: sqlite3.Connection, name: str) -> bool:
    cur = conn.execute(
        "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?",
        (name,),
    )
    return cur.fetchone() is not None


def fetch_all(conn: sqlite3.Connection, query: str) -> list[dict]:
    conn.row_factory = sqlite3.Row
    return [dict(row) for row in conn.execute(query).fetchall()]


def export_db(db_path: Path, output_path: Path) -> None:
    conn = sqlite3.connect(str(db_path))
    try:
        words = fetch_all(conn, "SELECT * FROM words") if table_exists(conn, "words") else []
        state_rows = fetch_all(conn, "SELECT * FROM app_state WHERE id = 1") if table_exists(conn, "app_state") else []
        studies = fetch_all(conn, "SELECT * FROM user_studies") if table_exists(conn, "user_studies") else []
        study_words = (
            fetch_all(conn, "SELECT * FROM user_study_words") if table_exists(conn, "user_study_words") else []
        )

        # Yalnızca kullanıcı kelimeleri veya ilerleme kaydedilmiş kelimeleri küçültülmüş yedekte tut
        filtered_words = [
            w
            for w in words
            if w.get("isUser")
            or w.get("studied")
            or w.get("inReviewList")
            or w.get("isFavorite")
            or w.get("isStuck")
            or (w.get("timesCorrect") or 0) > 0
            or (w.get("timesWrong") or 0) > 0
        ]

        payload = {
            "version": 1,
            "exportedAt": dt.datetime.now(dt.timezone.utc).isoformat(),
            "words": filtered_words,
            "app_state": state_rows[0] if state_rows else None,
            "user_studies": studies,
            "user_study_words": study_words,
        }
        output_path.write_text(json.dumps(payload, ensure_ascii=False, indent=2), encoding="utf-8")
        print(
            f"Exported {len(filtered_words)} words (of {len(words)} total), "
            f"{len(studies)} custom decks -> {output_path}"
        )
    finally:
        conn.close()


def main() -> None:
    parser = argparse.ArgumentParser(description="Android yds_kelime.db -> JSON yedek dönüştürücü")
    parser.add_argument("db", type=Path, help="Android yds_kelime.db dosya yolu")
    parser.add_argument("-o", "--output", type=Path, default=Path("yds_backup.json"), help="Çıktı JSON dosyası")
    args = parser.parse_args()
    export_db(args.db, args.output)


if __name__ == "__main__":
    main()
