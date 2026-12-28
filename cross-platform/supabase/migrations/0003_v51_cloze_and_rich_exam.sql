-- ============================================================================
-- YDS Kelime Cross-Platform — 0003: v5.1 Cloze Test & Rich Exam Review Fields
-- ============================================================================
-- İdempotenttir (tekrar çalıştırılabilir). Mevcut kullanıcı verisini korur.
-- 1) yds_exam_bank ve yds_exam_questions tablolarında 'CLOZE_TEST' bölümünü etkinleştirir.
-- 2) yds_exam_bank tablosuna sentence_tr, tips ve grammar_topic_ids alanlarını ekler.
-- 3) user_state.content_version varsayılanını 12'ye yükseltir.
-- ============================================================================

-- 1. yds_exam_bank: section check constraint + zengin çözüm alanları
do $$
declare
  c_name text;
begin
  for c_name in
    select conname
    from pg_constraint
    where conrelid = 'public.yds_exam_bank'::regclass
      and contype = 'c'
      and pg_get_constraintdef(oid) like '%section%'
  loop
    execute format('alter table public.yds_exam_bank drop constraint %I', c_name);
  end loop;
end $$;

alter table public.yds_exam_bank
  add constraint yds_exam_bank_section_check
  check (section in ('CLOZE', 'PREP_CONJ', 'CLOZE_TEST', 'TRANSLATION', 'RESTATEMENT', 'PASSAGE'));

alter table public.yds_exam_bank
  add column if not exists sentence_tr text not null default '',
  add column if not exists tips text not null default '',
  add column if not exists grammar_topic_ids text[] not null default '{}';

-- 2. yds_exam_questions: section check constraint + zengin çözüm alanları
do $$
declare
  c_name text;
begin
  for c_name in
    select conname
    from pg_constraint
    where conrelid = 'public.yds_exam_questions'::regclass
      and contype = 'c'
      and pg_get_constraintdef(oid) like '%section%'
  loop
    execute format('alter table public.yds_exam_questions drop constraint %I', c_name);
  end loop;
end $$;

alter table public.yds_exam_questions
  add constraint yds_exam_questions_section_check
  check (section in ('CLOZE', 'PREP_CONJ', 'CLOZE_TEST', 'TRANSLATION', 'RESTATEMENT', 'PASSAGE'));

-- 3. user_state.content_version varsayılanı
alter table public.user_state
  alter column content_version set default 12;
