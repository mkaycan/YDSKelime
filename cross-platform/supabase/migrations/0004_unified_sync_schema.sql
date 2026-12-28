-- ============================================================================
-- YDS Kelime — 0004: Unified Cross-Platform Sync Schema (Android v5.2 <-> Web)
-- ============================================================================
-- 1) Tamamen idempotenttir; mevcut tablolara (0001..0003) dokunmaz.
-- 2) Hem Android APK (Room v9) hem YDSKelime-Web (IndexedDB) doğrudan aynı
--    word_id (1..3109), topic_id ve client_id anahtarlarıyla senkronize olur.
-- 3) Tüm tablolarda Row Level Security (RLS) zorunludur: her kullanıcı
--    yalnızca kendi user_id = (select auth.uid()) kayıtlarına erişebilir.
-- ============================================================================

create or replace function public.handle_updated_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  new.updated_at := now();
  return new;
end;
$$;

-- ----------------------------------------------------------------------------
-- 1. SYNC_USER_STATE (Çalışma/Kilit Sayaçları + Kullanıcı Tercihleri)
-- ----------------------------------------------------------------------------
create table if not exists public.sync_user_state (
  user_id uuid primary key references auth.users(id) on delete cascade,
  next_group integer not null default 0 check (next_group >= 0),
  studies_since_review integer not null default 0 check (studies_since_review >= 0),
  pending_groups integer[] not null default '{}',
  pending_user_words integer[] not null default '{}',
  completed_studies integer not null default 0 check (completed_studies >= 0),
  total_answered integer not null default 0 check (total_answered >= 0),
  total_correct integer not null default 0 check (total_correct >= 0),
  last_daily_review text,
  last_mandatory_exam_milestone integer not null default 0 check (last_mandatory_exam_milestone >= 0),
  recent_exam_words integer[] not null default '{}',
  recent_yds_items text[] not null default '{}',

  -- Tercihler
  theme text not null default 'SYSTEM' check (theme in ('LIGHT', 'DARK', 'SYSTEM')),
  translation_view text not null default 'INTERLINEAR' check (translation_view in ('INTERLINEAR', 'NORMAL')),
  study_size smallint not null default 10 check (study_size in (10, 15, 20, 25, 30)),
  daily_goal integer not null default 10 check (daily_goal >= 1),
  reminders_on boolean not null default false,
  reminder_times text[] not null default '{}',

  updated_at timestamptz not null default now()
);

drop trigger if exists trg_sync_user_state_updated_at on public.sync_user_state;
create trigger trg_sync_user_state_updated_at
  before update on public.sync_user_state
  for each row execute function public.handle_updated_at();

-- ----------------------------------------------------------------------------
-- 2. SYNC_WORD_PROGRESS (Kelime Çalışma Durumu — word_id doğrudan 1..3109+)
-- ----------------------------------------------------------------------------
create table if not exists public.sync_word_progress (
  user_id uuid not null references auth.users(id) on delete cascade,
  word_id integer not null check (word_id > 0),
  group_index integer not null default -1,
  position integer not null default 0,
  studied boolean not null default false,
  in_review_list boolean not null default false,
  is_favorite boolean not null default false,
  is_stuck boolean not null default false,
  times_correct integer not null default 0 check (times_correct >= 0),
  times_wrong integer not null default 0 check (times_wrong >= 0),
  last_reviewed_at timestamptz,
  updated_at timestamptz not null default now(),
  primary key (user_id, word_id)
);

create index if not exists sync_word_progress_user_updated_idx
  on public.sync_word_progress (user_id, updated_at desc);

drop trigger if exists trg_sync_word_progress_updated_at on public.sync_word_progress;
create trigger trg_sync_word_progress_updated_at
  before update on public.sync_word_progress
  for each row execute function public.handle_updated_at();

-- ----------------------------------------------------------------------------
-- 3. SYNC_GRAMMAR_PROGRESS (42 Gramer Kartı İlerlemesi)
-- ----------------------------------------------------------------------------
create table if not exists public.sync_grammar_progress (
  user_id uuid not null references auth.users(id) on delete cascade,
  topic_id text not null,
  category text not null default '',
  completed boolean not null default false,
  completed_at timestamptz,
  review_count integer not null default 0 check (review_count >= 0),
  updated_at timestamptz not null default now(),
  primary key (user_id, topic_id)
);

drop trigger if exists trg_sync_grammar_progress_updated_at on public.sync_grammar_progress;
create trigger trg_sync_grammar_progress_updated_at
  before update on public.sync_grammar_progress
  for each row execute function public.handle_updated_at();

-- ----------------------------------------------------------------------------
-- 4. SYNC_GRAMMAR_QUIZ_RESULTS (5 Şıklı Gramer Ana Başlık Quiz Sonuçları)
-- ----------------------------------------------------------------------------
create table if not exists public.sync_grammar_quiz_results (
  user_id uuid not null references auth.users(id) on delete cascade,
  client_id text not null,
  category text not null,
  finished_at timestamptz not null default now(),
  total_questions integer not null check (total_questions >= 0),
  correct_count integer not null check (correct_count >= 0),
  score_percent smallint not null check (score_percent between 0 and 100),
  updated_at timestamptz not null default now(),
  primary key (user_id, client_id)
);

-- ----------------------------------------------------------------------------
-- 5. SYNC_YDS_EXAMS (20/40/80 Soruluk YDS Deneme Sınavı Geçmişi)
-- ----------------------------------------------------------------------------
create table if not exists public.sync_yds_exams (
  user_id uuid not null references auth.users(id) on delete cascade,
  client_id text not null,
  created_at timestamptz not null default now(),
  size_name text not null check (size_name in ('MINI', 'MEDIUM', 'FULL')),
  total_questions integer not null check (total_questions >= 0),
  correct_count integer not null default 0 check (correct_count >= 0),
  wrong_count integer not null default 0 check (wrong_count >= 0),
  blank_count integer not null default 0 check (blank_count >= 0),
  score_percent smallint not null default 0 check (score_percent between 0 and 100),
  answers_json jsonb not null default '[]'::jsonb,
  updated_at timestamptz not null default now(),
  primary key (user_id, client_id)
);

create index if not exists sync_yds_exams_user_created_idx
  on public.sync_yds_exams (user_id, created_at desc);

-- ----------------------------------------------------------------------------
-- 6. SYNC_QUIZ_RESULTS (Çalışma & Tekrar Quiz Oturum Geçmişi)
-- ----------------------------------------------------------------------------
create table if not exists public.sync_quiz_results (
  user_id uuid not null references auth.users(id) on delete cascade,
  client_id text not null,
  kind text not null,
  finished_at timestamptz not null default now(),
  correct integer not null default 0 check (correct >= 0),
  wrong integer not null default 0 check (wrong >= 0),
  wrong_word_ids integer[] not null default '{}',
  updated_at timestamptz not null default now(),
  primary key (user_id, client_id)
);

-- ============================================================================
-- ROW LEVEL SECURITY (RLS) — YALNIZCA KENDİ KULLANICISI ERİŞEBİLİR
-- ============================================================================
alter table public.sync_user_state enable row level security;
alter table public.sync_word_progress enable row level security;
alter table public.sync_grammar_progress enable row level security;
alter table public.sync_grammar_quiz_results enable row level security;
alter table public.sync_yds_exams enable row level security;
alter table public.sync_quiz_results enable row level security;

-- sync_user_state
drop policy if exists sync_user_state_owner_all on public.sync_user_state;
create policy sync_user_state_owner_all on public.sync_user_state
  for all to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));

-- sync_word_progress
drop policy if exists sync_word_progress_owner_all on public.sync_word_progress;
create policy sync_word_progress_owner_all on public.sync_word_progress
  for all to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));

-- sync_grammar_progress
drop policy if exists sync_grammar_progress_owner_all on public.sync_grammar_progress;
create policy sync_grammar_progress_owner_all on public.sync_grammar_progress
  for all to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));

-- sync_grammar_quiz_results
drop policy if exists sync_grammar_quiz_results_owner_all on public.sync_grammar_quiz_results;
create policy sync_grammar_quiz_results_owner_all on public.sync_grammar_quiz_results
  for all to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));

-- sync_yds_exams
drop policy if exists sync_yds_exams_owner_all on public.sync_yds_exams;
create policy sync_yds_exams_owner_all on public.sync_yds_exams
  for all to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));

-- sync_quiz_results
drop policy if exists sync_quiz_results_owner_all on public.sync_quiz_results;
create policy sync_quiz_results_owner_all on public.sync_quiz_results
  for all to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));
