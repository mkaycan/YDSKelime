-- ============================================================================
-- YDS Kelime Cross-Platform — 0001: Initial PostgreSQL Schema (Supabase)
-- ============================================================================
-- Tasarım ilkeleri:
-- 1. Çok kullanıcılı (Multi-tenant): Statik sistem içeriği ile kullanıcı
--    ilerlemesi tamamen ayrılmıştır (decks, cards, user_progress, user_state).
-- 2. Mevcut Android (Room v6, CONTENT_VERSION 7) ile tam özellik paritesi:
--    2.760 kelime, 7 sözcük türü, interlineer glosses (JSONB), edat/bağlaç
--    kullanım gerekçeleri, özel desteler ("Benim Çalışmam"), kilit kuralları,
--    quiz geçmişi ve 145 soruluk bağımsız 5 şıklı YDS deneme arşivi.
-- 3. Aralıklı Tekrar (SM-2 SRS): user_progress tablosunda ease_factor,
--    interval_days, repetitions, lapses, next_review_at, srs_state alanları.
-- 4. Geleceğe dönük esneklik (Future-proof): Tüm ana tablolarda metadata JSONB,
--    schema_version, deleted_at (soft-delete/sync), tags ve yedek alanlar.
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 0. Ortak Yardımcı Tetikleyici Fonksiyonu: updated_at otomatik güncelleme
-- ----------------------------------------------------------------------------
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
-- 1. DECKS (Sistem Desteleri + Kullanıcının Özel Desteleri / "Benim Çalışmam")
-- ----------------------------------------------------------------------------
create table if not exists public.decks (
  id bigint generated always as identity primary key,
  user_id uuid references auth.users(id) on delete cascade,
  slug text,
  name text not null check (char_length(trim(name)) > 0),
  description text not null default '',
  deck_type text not null default 'custom'
    check (deck_type in ('system_pool', 'part_of_speech', 'custom', 'imported')),
  part_of_speech text not null default ''
    check (part_of_speech in ('', 'noun', 'verb', 'adj', 'adv', 'prep', 'conj', 'phrasal')),
  color_key text not null default '',
  icon text not null default '',
  is_system boolean not null default false,
  is_public boolean not null default false,
  sort_order integer not null default 0,

  -- Gelecekteki eklemeler için yedek alanlar
  tags text[] not null default '{}',
  metadata jsonb not null default '{}'::jsonb,
  schema_version smallint not null default 1,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,

  constraint decks_system_owner_check check (
    (is_system = true and user_id is null) or
    (is_system = false and user_id is not null)
  )
);

create unique index if not exists decks_system_slug_uidx
  on public.decks (slug)
  where is_system = true and slug is not null;

create index if not exists decks_user_id_idx
  on public.decks (user_id)
  where user_id is not null and deleted_at is null;

create index if not exists decks_type_sort_idx
  on public.decks (is_system, deck_type, sort_order)
  where deleted_at is null;

drop trigger if exists trg_decks_updated_at on public.decks;
create trigger trg_decks_updated_at
  before update on public.decks
  for each row execute function public.handle_updated_at();

-- ----------------------------------------------------------------------------
-- 2. CARDS (2.760 Sistem YDS Kelimesi + Kullanıcının Kendi Eklediği Kelimeler)
-- ----------------------------------------------------------------------------
create table if not exists public.cards (
  id bigint generated always as identity primary key,
  user_id uuid references auth.users(id) on delete cascade,
  deck_id bigint references public.decks(id) on delete set null,
  source_word_id integer,
  is_system boolean not null default false,

  -- Temel kelime ve anlam alanları
  word text not null check (char_length(trim(word)) > 0),
  word_normalized text not null check (char_length(trim(word_normalized)) > 0),
  turkish text not null check (char_length(trim(turkish)) > 0),
  pronunciation text not null default '',
  part_of_speech text not null default ''
    check (part_of_speech in ('', 'noun', 'verb', 'adj', 'adv', 'prep', 'conj', 'phrasal')),
  frequency_rank integer not null default 0 check (frequency_rank >= 0),

  -- Örnek cümle, interlineer çeviri ve dilbilgisi alanları
  example_en text not null default '',
  example_tr text not null default '',
  answer_form text not null default '',
  example_glosses jsonb not null default '[]'::jsonb,
  grammar_note text not null default '',
  usage_function text not null default '',
  usage_reason text not null default '',

  -- Görsel, ses ve inceleme alanları
  emoji text,
  image_url text,
  audio_url text,
  difficulty_level smallint check (difficulty_level is null or difficulty_level between 1 and 5),
  needs_review boolean not null default false,

  -- Gelecekteki eklemeler için yedek alanlar
  tags text[] not null default '{}',
  metadata jsonb not null default '{}'::jsonb,
  schema_version smallint not null default 1,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,

  constraint cards_system_owner_check check (
    (is_system = true and user_id is null) or
    (is_system = false and user_id is not null)
  )
);

create unique index if not exists cards_system_source_word_id_uidx
  on public.cards (source_word_id)
  where is_system = true and source_word_id is not null;

create unique index if not exists cards_user_word_normalized_uidx
  on public.cards (user_id, word_normalized)
  where is_system = false and deleted_at is null;

create index if not exists cards_user_id_idx
  on public.cards (user_id)
  where user_id is not null and deleted_at is null;

create index if not exists cards_deck_id_idx
  on public.cards (deck_id)
  where deck_id is not null and deleted_at is null;

create index if not exists cards_system_rank_idx
  on public.cards (frequency_rank, id)
  where is_system = true and deleted_at is null;

create index if not exists cards_system_pos_rank_idx
  on public.cards (part_of_speech, frequency_rank, id)
  where is_system = true and deleted_at is null;

drop trigger if exists trg_cards_updated_at on public.cards;
create trigger trg_cards_updated_at
  before update on public.cards
  for each row execute function public.handle_updated_at();

-- ----------------------------------------------------------------------------
-- 3. DECK_CARDS (Kullanıcı Özel Destelerindeki Kart Sırası ve Tamamlanma)
--    Android karşılığı: user_study_words
-- ----------------------------------------------------------------------------
create table if not exists public.deck_cards (
  deck_id bigint not null references public.decks(id) on delete cascade,
  card_id bigint not null references public.cards(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  position integer not null default 0 check (position >= 0),
  done boolean not null default false,

  -- Gelecekteki eklemeler için yedek alanlar
  metadata jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),

  primary key (deck_id, card_id)
);

create index if not exists deck_cards_user_id_idx
  on public.deck_cards (user_id);

create index if not exists deck_cards_card_id_idx
  on public.deck_cards (card_id);

create index if not exists deck_cards_deck_done_pos_idx
  on public.deck_cards (deck_id, done, position);

drop trigger if exists trg_deck_cards_updated_at on public.deck_cards;
create trigger trg_deck_cards_updated_at
  before update on public.deck_cards
  for each row execute function public.handle_updated_at();

-- ----------------------------------------------------------------------------
-- 4. USER_PROGRESS (Kullanıcı-Kart Bazlı İlerleme + SM-2 Aralıklı Tekrar)
-- ----------------------------------------------------------------------------
create table if not exists public.user_progress (
  id bigint generated always as identity primary key,
  user_id uuid not null references auth.users(id) on delete cascade,
  card_id bigint not null references public.cards(id) on delete cascade,

  -- Android YDSKelime uyumlu ilerleme ve liste alanları
  group_index integer not null default -1,
  position integer not null default 0,
  studied boolean not null default false,
  in_review_list boolean not null default false,
  is_favorite boolean not null default false,
  is_stuck boolean not null default false,
  times_correct integer not null default 0 check (times_correct >= 0),
  times_wrong integer not null default 0 check (times_wrong >= 0),

  -- SM-2 Aralıklı Tekrar (Spaced Repetition) alanları
  srs_state text not null default 'new'
    check (srs_state in ('new', 'learning', 'review', 'relearning', 'mastered')),
  ease_factor numeric(4,2) not null default 2.50 check (ease_factor >= 1.30),
  interval_days integer not null default 0 check (interval_days >= 0),
  repetitions integer not null default 0 check (repetitions >= 0),
  lapses integer not null default 0 check (lapses >= 0),
  next_review_at timestamptz,
  last_reviewed_at timestamptz,

  -- Gelecekteki eklemeler için yedek alanlar
  personal_note text not null default '',
  metadata jsonb not null default '{}'::jsonb,
  schema_version smallint not null default 1,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),

  constraint user_progress_user_card_unique unique (user_id, card_id)
);

create index if not exists user_progress_user_id_idx
  on public.user_progress (user_id);

create index if not exists user_progress_card_id_idx
  on public.user_progress (card_id);

create index if not exists user_progress_user_group_idx
  on public.user_progress (user_id, group_index, position)
  where group_index >= 0;

create index if not exists user_progress_user_due_idx
  on public.user_progress (user_id, next_review_at)
  where studied = true and next_review_at is not null;

create index if not exists user_progress_user_review_list_idx
  on public.user_progress (user_id)
  where in_review_list = true;

create index if not exists user_progress_user_favorite_idx
  on public.user_progress (user_id)
  where is_favorite = true;

create index if not exists user_progress_user_stuck_idx
  on public.user_progress (user_id)
  where is_stuck = true;

drop trigger if exists trg_user_progress_updated_at on public.user_progress;
create trigger trg_user_progress_updated_at
  before update on public.user_progress
  for each row execute function public.handle_updated_at();

-- ----------------------------------------------------------------------------
-- 5. USER_STATE (Kullanıcı Kilit Durumu, Ayarlar, Seri & Hedefler)
--    Android karşılığı: app_state + SettingsStore
-- ----------------------------------------------------------------------------
create table if not exists public.user_state (
  user_id uuid primary key references auth.users(id) on delete cascade,

  -- Çalışma / kilit akışı sayaçları
  next_group integer not null default 0 check (next_group >= 0),
  studies_since_review integer not null default 0 check (studies_since_review >= 0),
  pending_groups integer[] not null default '{}',
  pending_user_card_ids bigint[] not null default '{}',
  completed_studies integer not null default 0 check (completed_studies >= 0),
  total_answered integer not null default 0 check (total_answered >= 0),
  total_correct integer not null default 0 check (total_correct >= 0),
  group_count integer not null default 0 check (group_count >= 0),
  content_version integer not null default 7,
  last_daily_review date,

  -- Uygulama ayarları
  theme text not null default 'SYSTEM'
    check (theme in ('LIGHT', 'DARK', 'SYSTEM')),
  study_size smallint not null default 10
    check (study_size in (10, 15, 20, 25, 30)),
  reminder_times text[] not null default '{}',
  reminders_on boolean not null default false,
  reminder_asked boolean not null default false,
  recent_exam_card_ids bigint[] not null default '{}',
  recent_yds_items text[] not null default '{}',

  -- Gelecekteki eklemeler için yedek alanlar (profil, seri, oyunlaştırma)
  display_name text not null default '',
  daily_goal integer not null default 10 check (daily_goal >= 1),
  streak_days integer not null default 0 check (streak_days >= 0),
  longest_streak integer not null default 0 check (longest_streak >= 0),
  last_study_date date,
  xp_points integer not null default 0 check (xp_points >= 0),
  metadata jsonb not null default '{}'::jsonb,
  schema_version smallint not null default 1,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

drop trigger if exists trg_user_state_updated_at on public.user_state;
create trigger trg_user_state_updated_at
  before update on public.user_state
  for each row execute function public.handle_updated_at();

-- ----------------------------------------------------------------------------
-- 6. QUIZ_RESULTS (Kullanıcı Quiz Oturum Geçmişi)
-- ----------------------------------------------------------------------------
create table if not exists public.quiz_results (
  id bigint generated always as identity primary key,
  user_id uuid not null references auth.users(id) on delete cascade,
  kind text not null check (
    kind in (
      'STUDY', 'MANDATORY_REVIEW', 'REVIEW_LIST', 'GENERAL_REVIEW',
      'DAILY_REVIEW', 'STUCK_LIST', 'FAVORITE_LIST', 'TYPING_EXAM',
      'USER_STUDY', 'TYPE_STUDY', 'STUDY_RETAKE', 'SRS_REVIEW'
    )
  ),
  deck_id bigint references public.decks(id) on delete set null,
  finished_at timestamptz not null default now(),
  duration_seconds integer check (duration_seconds is null or duration_seconds >= 0),
  correct integer not null default 0 check (correct >= 0),
  wrong integer not null default 0 check (wrong >= 0),
  wrong_card_ids bigint[] not null default '{}',

  -- Gelecekteki eklemeler için yedek alanlar
  metadata jsonb not null default '{}'::jsonb,
  schema_version smallint not null default 1,
  created_at timestamptz not null default now()
);

create index if not exists quiz_results_user_finished_idx
  on public.quiz_results (user_id, finished_at desc);

create index if not exists quiz_results_deck_id_idx
  on public.quiz_results (deck_id)
  where deck_id is not null;

-- ----------------------------------------------------------------------------
-- 7. YDS_EXAM_BANK (Sistem 145 Bağımsız 5 Şıklı YDS Soru Bankası)
--    Android karşılığı: assets/yds_exam.json
-- ----------------------------------------------------------------------------
create table if not exists public.yds_exam_bank (
  id text primary key,
  bank_group_id text not null,
  section text not null
    check (section in ('CLOZE', 'PREP_CONJ', 'TRANSLATION', 'RESTATEMENT', 'PASSAGE')),
  prompt text not null,
  options jsonb not null check (jsonb_typeof(options) = 'array' and jsonb_array_length(options) = 5),
  correct_index smallint not null check (correct_index between 0 and 4),
  explanation text not null default '',
  passage_title text,
  passage_text text,
  passage_question_order smallint not null default 0,
  source_word_ids integer[] not null default '{}',
  content_version integer not null default 7,

  -- Gelecekteki eklemeler için yedek alanlar
  tags text[] not null default '{}',
  metadata jsonb not null default '{}'::jsonb,
  schema_version smallint not null default 1,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists yds_exam_bank_section_idx
  on public.yds_exam_bank (section, bank_group_id, passage_question_order);

drop trigger if exists trg_yds_exam_bank_updated_at on public.yds_exam_bank;
create trigger trg_yds_exam_bank_updated_at
  before update on public.yds_exam_bank
  for each row execute function public.handle_updated_at();

-- ----------------------------------------------------------------------------
-- 8. YDS_EXAMS & YDS_EXAM_QUESTIONS (Kullanıcı YDS Deneme Arşivi — Room v6)
-- ----------------------------------------------------------------------------
create table if not exists public.yds_exams (
  id bigint generated always as identity primary key,
  user_id uuid not null references auth.users(id) on delete cascade,
  created_at timestamptz not null default now(),
  size_name text not null check (size_name in ('MINI', 'MEDIUM', 'FULL', 'CUSTOM')),
  total_questions integer not null check (total_questions >= 0),
  correct_count integer not null default 0 check (correct_count >= 0),
  wrong_count integer not null default 0 check (wrong_count >= 0),
  blank_count integer not null default 0 check (blank_count >= 0),
  score_percent smallint not null default 0 check (score_percent between 0 and 100),
  duration_seconds integer check (duration_seconds is null or duration_seconds >= 0),
  source_exam_id bigint references public.yds_exams(id) on delete set null,

  -- Gelecekteki eklemeler için yedek alanlar
  metadata jsonb not null default '{}'::jsonb,
  schema_version smallint not null default 1,
  deleted_at timestamptz
);

create index if not exists yds_exams_user_created_idx
  on public.yds_exams (user_id, created_at desc, id desc)
  where deleted_at is null;

create index if not exists yds_exams_source_exam_idx
  on public.yds_exams (source_exam_id)
  where source_exam_id is not null;

create table if not exists public.yds_exam_questions (
  exam_id bigint not null references public.yds_exams(id) on delete cascade,
  position integer not null check (position >= 0),
  user_id uuid not null references auth.users(id) on delete cascade,
  item_id text not null,
  bank_group_id text not null,
  section text not null
    check (section in ('CLOZE', 'PREP_CONJ', 'TRANSLATION', 'RESTATEMENT', 'PASSAGE')),
  prompt text not null,
  options jsonb not null check (jsonb_typeof(options) = 'array' and jsonb_array_length(options) = 5),
  correct_index smallint not null check (correct_index between 0 and 4),
  selected_index smallint not null default -1 check (selected_index between -1 and 4),
  explanation text not null default '',
  passage_title text,
  passage_text text,
  source_word_id integer,
  asked_at timestamptz not null default now(),

  -- Gelecekteki eklemeler için yedek alanlar
  metadata jsonb not null default '{}'::jsonb,

  primary key (exam_id, position)
);

create index if not exists yds_exam_questions_user_group_idx
  on public.yds_exam_questions (user_id, bank_group_id);

create index if not exists yds_exam_questions_exam_idx
  on public.yds_exam_questions (exam_id);
