-- ============================================================================
-- YDS Kelime Cross-Platform — 0002: Row Level Security (RLS) & RPC Functions
-- ============================================================================
-- Güvenlik ve performans kuralları:
-- 1. Tüm public tablolarda RLS zorunlu olarak etkindir.
-- 2. Her politikada (select auth.uid()) InitPlan önbelleklemesi kullanılır.
-- 3. Sistem içerikleri (is_system = true) giriş yapmış kullanıcılara salt-okunur,
--    kullanıcı verileri ise yalnızca kaydın sahibi olan kullanıcıya açıktır.
-- 4. Yeni kullanıcı kaydında user_state satırı otomatik oluşturulur.
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Tüm tablolarda RLS'yi etkinleştir
-- ----------------------------------------------------------------------------
alter table public.decks enable row level security;
alter table public.cards enable row level security;
alter table public.deck_cards enable row level security;
alter table public.user_progress enable row level security;
alter table public.user_state enable row level security;
alter table public.quiz_results enable row level security;
alter table public.yds_exam_bank enable row level security;
alter table public.yds_exams enable row level security;
alter table public.yds_exam_questions enable row level security;

-- ----------------------------------------------------------------------------
-- 2. DECKS Politikaları
--    - SELECT: Sistem desteleri, herkese açık desteler veya kullanıcının kendi desteleri
--    - INSERT / UPDATE / DELETE: Yalnızca kullanıcının kendi özel desteleri (is_system = false)
-- ----------------------------------------------------------------------------
drop policy if exists decks_select_policy on public.decks;
create policy decks_select_policy on public.decks
  for select
  to authenticated
  using (
    deleted_at is null
    and (
      is_system = true
      or is_public = true
      or user_id = (select auth.uid())
    )
  );

drop policy if exists decks_insert_policy on public.decks;
create policy decks_insert_policy on public.decks
  for insert
  to authenticated
  with check (
    is_system = false
    and user_id = (select auth.uid())
  );

drop policy if exists decks_update_policy on public.decks;
create policy decks_update_policy on public.decks
  for update
  to authenticated
  using (
    is_system = false
    and user_id = (select auth.uid())
  )
  with check (
    is_system = false
    and user_id = (select auth.uid())
  );

drop policy if exists decks_delete_policy on public.decks;
create policy decks_delete_policy on public.decks
  for delete
  to authenticated
  using (
    is_system = false
    and user_id = (select auth.uid())
  );

-- ----------------------------------------------------------------------------
-- 3. CARDS Politikaları
--    - SELECT: Sistem kartları (2.760 kelime) veya kullanıcının kendi kartları
--    - INSERT / UPDATE / DELETE: Yalnızca kullanıcının kendi kartları (is_system = false)
-- ----------------------------------------------------------------------------
drop policy if exists cards_select_policy on public.cards;
create policy cards_select_policy on public.cards
  for select
  to authenticated
  using (
    deleted_at is null
    and (
      is_system = true
      or user_id = (select auth.uid())
    )
  );

drop policy if exists cards_insert_policy on public.cards;
create policy cards_insert_policy on public.cards
  for insert
  to authenticated
  with check (
    is_system = false
    and user_id = (select auth.uid())
    and (
      deck_id is null
      or exists (
        select 1 from public.decks d
        where d.id = deck_id
          and d.deleted_at is null
          and (d.is_system = true or d.user_id = (select auth.uid()))
      )
    )
  );

drop policy if exists cards_update_policy on public.cards;
create policy cards_update_policy on public.cards
  for update
  to authenticated
  using (
    is_system = false
    and user_id = (select auth.uid())
  )
  with check (
    is_system = false
    and user_id = (select auth.uid())
  );

drop policy if exists cards_delete_policy on public.cards;
create policy cards_delete_policy on public.cards
  for delete
  to authenticated
  using (
    is_system = false
    and user_id = (select auth.uid())
  );

-- ----------------------------------------------------------------------------
-- 4. DECK_CARDS Politikaları (Özel Deste ↔ Kart ilişkisi)
-- ----------------------------------------------------------------------------
drop policy if exists deck_cards_select_policy on public.deck_cards;
create policy deck_cards_select_policy on public.deck_cards
  for select
  to authenticated
  using (user_id = (select auth.uid()));

drop policy if exists deck_cards_insert_policy on public.deck_cards;
create policy deck_cards_insert_policy on public.deck_cards
  for insert
  to authenticated
  with check (
    user_id = (select auth.uid())
    and exists (
      select 1 from public.decks d
      where d.id = deck_id
        and d.is_system = false
        and d.user_id = (select auth.uid())
        and d.deleted_at is null
    )
    and exists (
      select 1 from public.cards c
      where c.id = card_id
        and c.deleted_at is null
        and (c.is_system = true or c.user_id = (select auth.uid()))
    )
  );

drop policy if exists deck_cards_update_policy on public.deck_cards;
create policy deck_cards_update_policy on public.deck_cards
  for update
  to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));

drop policy if exists deck_cards_delete_policy on public.deck_cards;
create policy deck_cards_delete_policy on public.deck_cards
  for delete
  to authenticated
  using (user_id = (select auth.uid()));

-- ----------------------------------------------------------------------------
-- 5. USER_PROGRESS Politikaları (Yalnızca kendi ilerleme kayıtları)
-- ----------------------------------------------------------------------------
drop policy if exists user_progress_select_policy on public.user_progress;
create policy user_progress_select_policy on public.user_progress
  for select
  to authenticated
  using (user_id = (select auth.uid()));

drop policy if exists user_progress_insert_policy on public.user_progress;
create policy user_progress_insert_policy on public.user_progress
  for insert
  to authenticated
  with check (
    user_id = (select auth.uid())
    and exists (
      select 1 from public.cards c
      where c.id = card_id
        and c.deleted_at is null
        and (c.is_system = true or c.user_id = (select auth.uid()))
    )
  );

drop policy if exists user_progress_update_policy on public.user_progress;
create policy user_progress_update_policy on public.user_progress
  for update
  to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));

drop policy if exists user_progress_delete_policy on public.user_progress;
create policy user_progress_delete_policy on public.user_progress
  for delete
  to authenticated
  using (user_id = (select auth.uid()));

-- ----------------------------------------------------------------------------
-- 6. USER_STATE Politikaları (Yalnızca kendi durum/ayar satırı)
-- ----------------------------------------------------------------------------
drop policy if exists user_state_select_policy on public.user_state;
create policy user_state_select_policy on public.user_state
  for select
  to authenticated
  using (user_id = (select auth.uid()));

drop policy if exists user_state_insert_policy on public.user_state;
create policy user_state_insert_policy on public.user_state
  for insert
  to authenticated
  with check (user_id = (select auth.uid()));

drop policy if exists user_state_update_policy on public.user_state;
create policy user_state_update_policy on public.user_state
  for update
  to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));

-- ----------------------------------------------------------------------------
-- 7. QUIZ_RESULTS Politikaları
-- ----------------------------------------------------------------------------
drop policy if exists quiz_results_select_policy on public.quiz_results;
create policy quiz_results_select_policy on public.quiz_results
  for select
  to authenticated
  using (user_id = (select auth.uid()));

drop policy if exists quiz_results_insert_policy on public.quiz_results;
create policy quiz_results_insert_policy on public.quiz_results
  for insert
  to authenticated
  with check (user_id = (select auth.uid()));

drop policy if exists quiz_results_delete_policy on public.quiz_results;
create policy quiz_results_delete_policy on public.quiz_results
  for delete
  to authenticated
  using (user_id = (select auth.uid()));

-- ----------------------------------------------------------------------------
-- 8. YDS_EXAM_BANK Politikaları (Salt-okunur sistem soru bankası)
-- ----------------------------------------------------------------------------
drop policy if exists yds_exam_bank_select_policy on public.yds_exam_bank;
create policy yds_exam_bank_select_policy on public.yds_exam_bank
  for select
  to authenticated
  using (true);

-- ----------------------------------------------------------------------------
-- 9. YDS_EXAMS & YDS_EXAM_QUESTIONS Politikaları
-- ----------------------------------------------------------------------------
drop policy if exists yds_exams_select_policy on public.yds_exams;
create policy yds_exams_select_policy on public.yds_exams
  for select
  to authenticated
  using (deleted_at is null and user_id = (select auth.uid()));

drop policy if exists yds_exams_insert_policy on public.yds_exams;
create policy yds_exams_insert_policy on public.yds_exams
  for insert
  to authenticated
  with check (user_id = (select auth.uid()));

drop policy if exists yds_exams_update_policy on public.yds_exams;
create policy yds_exams_update_policy on public.yds_exams
  for update
  to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));

drop policy if exists yds_exams_delete_policy on public.yds_exams;
create policy yds_exams_delete_policy on public.yds_exams
  for delete
  to authenticated
  using (user_id = (select auth.uid()));

drop policy if exists yds_exam_questions_select_policy on public.yds_exam_questions;
create policy yds_exam_questions_select_policy on public.yds_exam_questions
  for select
  to authenticated
  using (user_id = (select auth.uid()));

drop policy if exists yds_exam_questions_insert_policy on public.yds_exam_questions;
create policy yds_exam_questions_insert_policy on public.yds_exam_questions
  for insert
  to authenticated
  with check (
    user_id = (select auth.uid())
    and exists (
      select 1 from public.yds_exams e
      where e.id = exam_id
        and e.user_id = (select auth.uid())
        and e.deleted_at is null
    )
  );

drop policy if exists yds_exam_questions_delete_policy on public.yds_exam_questions;
create policy yds_exam_questions_delete_policy on public.yds_exam_questions
  for delete
  to authenticated
  using (user_id = (select auth.uid()));

-- ----------------------------------------------------------------------------
-- 10. Yeni Kullanıcı Kaydında Otomatik user_state Oluşturma Tetikleyicisi
-- ----------------------------------------------------------------------------
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  insert into public.user_state (user_id, display_name)
  values (
    new.id,
    coalesce(new.raw_user_meta_data ->> 'display_name', '')
  )
  on conflict (user_id) do nothing;
  return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();

revoke execute on function public.handle_new_user() from public, anon, authenticated;

-- ----------------------------------------------------------------------------
-- 11. Yardımcı RPC: Kullanıcının YDS Soru Bankası Tekrarsızlık İstatistikleri
--     (SECURITY INVOKER: RLS otomatik uygulanır, Android usageStats() karşılığı)
-- ----------------------------------------------------------------------------
create or replace function public.get_yds_exam_usage()
returns table (
  bank_group_id text,
  seen_count integer,
  last_asked_at timestamptz
)
language sql
stable
security invoker
set search_path = ''
as $$
  select
    q.bank_group_id,
    count(distinct q.exam_id)::integer as seen_count,
    max(q.asked_at) as last_asked_at
  from public.yds_exam_questions q
  join public.yds_exams e on e.id = q.exam_id
  where q.user_id = (select auth.uid())
    and e.deleted_at is null
  group by q.bank_group_id;
$$;

grant execute on function public.get_yds_exam_usage() to authenticated;
