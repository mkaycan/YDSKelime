# YDS Kelime — Supabase PostgreSQL Şeması ve Kurulum Rehberi

Bu dizin, mevcut Android uygulamasının tüm özelliklerini (2.760 kelime, 7 sözcük türü, interlineer çeviriler, edat/bağlaç kullanım gerekçeleri, özel desteler, kilit kuralları, 145 soruluk bağımsız YDS deneme bankası ve deneme arşivi) çok kullanıcılı **Supabase PostgreSQL + RLS + SM-2 Aralıklı Tekrar** mimarisine taşır.

## Dosya Sırası ve Uygulama Adımları

Supabase Dashboard → **SQL Editor** (veya Supabase CLI / MCP) üzerinden şu sırayla çalıştırın:

1. `migrations/0001_initial_schema.sql` — 9 tablo, kısıtlar (`CHECK` / `UNIQUE`), performans indeksleri ve `updated_at` tetikleyicileri.
2. `migrations/0002_rls_policies.sql` — Tüm tablolarda Row Level Security (`(select auth.uid())` InitPlan optimizasyonlu), yeni kullanıcı kaydında otomatik `user_state` tetikleyicisi ve `get_yds_exam_usage()` RPC fonksiyonu.
3. `seed/01_system_decks.sql` — 8 sistem destesi (YDS Temel Havuz + 7 sözcük türü).
4. `seed/02_system_cards.sql` — 2.760 YDS kelime kartı (`app/src/main/assets/words.json` kaynağından idempotent `UPSERT`).
5. `seed/03_yds_exam_bank.sql` — 145 bağımsız 5 şıklı YDS deneme sorusu ve 10 paragraf (`app/src/main/assets/yds_exam.json` kaynağından idempotent `UPSERT`).

## Başlangıç Verisini (Seed) Yeniden Üretme

Android tarafında `words.json` veya `yds_exam.json` güncellendiğinde SQL seed dosyalarını yenilemek için:

```bash
python cross-platform/supabase/scripts/generate_seed.py
```

## Gelecekteki Eklemeler İçin Yedek Alanlar

- Tüm ana tablolarda `metadata jsonb`, `schema_version smallint`, `created_at` / `updated_at` ve uygun tablolarda `deleted_at timestamptz` (soft-delete & çoklu cihaz delta senkronizasyonu) bulunur.
- `decks` ve `cards`: `tags text[]` (örn. YÖKDİL, YDT, CEFR etiketleri), `decks.is_public` (topluluk desteleri), `cards.audio_url` ve `cards.difficulty_level` (1–5).
- `user_progress`: SM-2 alanları (`srs_state`, `ease_factor`, `interval_days`, `repetitions`, `lapses`, `next_review_at`, `last_reviewed_at`) + `personal_note` (kullanıcının kendi ipucu/notu).
- `user_state`: `display_name`, `daily_goal`, `streak_days`, `longest_streak`, `last_study_date`, `xp_points`.
