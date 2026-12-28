-- ============================================================================
-- Seed 01: Sistem Desteleri (YDS Ana Havuz + 7 Sözcük Türü)
-- ============================================================================
insert into public.decks (
  slug, name, description, deck_type, part_of_speech,
  color_key, icon, is_system, is_public, sort_order, tags
) values
  ('yds-core', 'YDS Temel Havuz', 'YDS öncelik sırasına göre tüm 3.109 YDS kelimesi', 'system_pool', '', 'NEW_STUDY', '📚', true, true, 0, array['yds','system','all']::text[]),
  ('pos-noun', 'İsim (Noun)', 'YDS isim türündeki kelimeler', 'part_of_speech', 'noun', 'BY_TYPE', '🏷️', true, true, 1, array['yds','system','noun']::text[]),
  ('pos-verb', 'Fiil (Verb)', 'YDS fiil türündeki kelimeler', 'part_of_speech', 'verb', 'BY_TYPE', '⚡', true, true, 2, array['yds','system','verb']::text[]),
  ('pos-adj', 'Sıfat (Adjective)', 'YDS sıfat türündeki kelimeler', 'part_of_speech', 'adj', 'BY_TYPE', '🎨', true, true, 3, array['yds','system','adj']::text[]),
  ('pos-adv', 'Zarf (Adverb)', 'YDS zarf türündeki kelimeler', 'part_of_speech', 'adv', 'BY_TYPE', '🧭', true, true, 4, array['yds','system','adv']::text[]),
  ('pos-prep', 'Edat (Preposition)', 'YDS edatlar ve kullanım gerekçeleri', 'part_of_speech', 'prep', 'BY_TYPE', '🔗', true, true, 5, array['yds','system','prep']::text[]),
  ('pos-conj', 'Bağlaç (Conjunction)', 'YDS bağlaçlar ve geçiş ifadeleri', 'part_of_speech', 'conj', 'BY_TYPE', '🔀', true, true, 6, array['yds','system','conj']::text[]),
  ('pos-phrasal', 'Deyim / Kalıp (Phrasal)', 'YDS phrasal verb ve kalıp ifadeler', 'part_of_speech', 'phrasal', 'BY_TYPE', '💬', true, true, 7, array['yds','system','phrasal']::text[])
on conflict (slug) where is_system = true and slug is not null do update set
  name = excluded.name,
  description = excluded.description,
  deck_type = excluded.deck_type,
  part_of_speech = excluded.part_of_speech,
  color_key = excluded.color_key,
  icon = excluded.icon,
  sort_order = excluded.sort_order,
  tags = excluded.tags,
  deleted_at = null;
