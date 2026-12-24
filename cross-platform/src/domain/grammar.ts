import rawGrammar from '@/data/grammar_cards.json';
import type { WordItem } from '@/domain/types';

export interface GrammarPattern {
  pattern: string;
  meaning: string;
}

export interface GrammarExample {
  en: string;
  tr: string;
  focus: string;
}

export interface GrammarEntry {
  term: string;
  function: string;
  structure: string;
  exampleEn: string;
  exampleTr: string;
}

/**
 * 6 bölümlü çevrimdışı YDS Gramer kartı:
 *  1. Hafızada Kalıcı Özet
 *  2. Hızlı Formüller ve Kalıplar
 *  3. Detaylı Konu Anlatımı ve Önemli Vurgular (+ Bağlaç/Edat kartlarında tekil tanımlar)
 *  4. Orta Seviye Örnek Cümleler
 *  5. YDS Formatında Örnek Cümleler
 *  6. Taktikler ve ÖSYM Tuzakları
 */
export interface GrammarTopic {
  id: string;
  order: number;
  title: string;
  subtitle: string;
  category: string;
  summary: string;
  keyPatterns: GrammarPattern[];
  explanation: string;
  keyHighlights: string[];
  entries: GrammarEntry[];
  intermediateExamples: GrammarExample[];
  ydsExamples: GrammarExample[];
  tactics: string[];
  commonTraps: string[];
}

interface RawGrammarJson {
  topics?: Array<{
    id: string;
    order?: number;
    title: string;
    subtitle?: string;
    category?: string;
    summary?: string;
    key_patterns?: Array<{ pattern?: string; meaning?: string }>;
    explanation?: string;
    key_highlights?: string[];
    items?: Array<{
      term?: string;
      function?: string;
      structure?: string;
      example_en?: string;
      example_tr?: string;
    }>;
    intermediate_examples?: Array<{ en?: string; tr?: string; focus?: string }>;
    yds_examples?: Array<{ en?: string; tr?: string; focus?: string }>;
    tactics?: string[];
    common_traps?: string[];
  }>;
}

let cachedTopics: GrammarTopic[] | null = null;

export function getGrammarTopics(): GrammarTopic[] {
  if (cachedTopics) return cachedTopics;
  const raw = rawGrammar as RawGrammarJson;
  const list = Array.isArray(raw?.topics) ? raw.topics : [];
  cachedTopics = list
    .map((o, idx): GrammarTopic => ({
      id: o.id,
      order: o.order ?? idx + 1,
      title: o.title,
      subtitle: o.subtitle ?? '',
      category: o.category ?? 'Genel',
      summary: o.summary ?? '',
      keyPatterns: (o.key_patterns ?? [])
        .filter((p) => Boolean(p?.pattern))
        .map((p) => ({ pattern: p.pattern ?? '', meaning: p.meaning ?? '' })),
      explanation: o.explanation ?? '',
      keyHighlights: (o.key_highlights ?? []).filter(Boolean),
      entries: (o.items ?? [])
        .filter((it) => Boolean(it?.term))
        .map((it) => ({
          term: it.term ?? '',
          function: it.function ?? '',
          structure: it.structure ?? '',
          exampleEn: it.example_en ?? '',
          exampleTr: it.example_tr ?? '',
        })),
      intermediateExamples: (o.intermediate_examples ?? [])
        .filter((e) => Boolean(e?.en))
        .map((e) => ({ en: e.en ?? '', tr: e.tr ?? '', focus: e.focus ?? '' })),
      ydsExamples: (o.yds_examples ?? [])
        .filter((e) => Boolean(e?.en))
        .map((e) => ({ en: e.en ?? '', tr: e.tr ?? '', focus: e.focus ?? '' })),
      tactics: (o.tactics ?? []).filter(Boolean),
      commonTraps: (o.common_traps ?? []).filter(Boolean),
    }))
    .sort((a, b) => a.order - b.order);
  return cachedTopics;
}

export function getGrammarTopicById(id: string | undefined): GrammarTopic | undefined {
  if (!id) return undefined;
  return getGrammarTopics().find((t) => t.id === id);
}

export function getGrammarCategories(): string[] {
  const seen = new Set<string>();
  const cats: string[] = ['Tümü'];
  for (const t of getGrammarTopics()) {
    if (!seen.has(t.category)) {
      seen.add(t.category);
      cats.push(t.category);
    }
  }
  return cats;
}

const MOVEMENT_PREPS = new Set([
  'across',
  'through',
  'via',
  'beyond',
  'against',
  'towards',
  'toward',
  'along',
  'beneath',
  'under',
  'into',
  'without',
]);

function matchGrammarText(s: string): string | null {
  if (!s) return null;
  if (s.includes('devrik yapı') || s.includes('inversion')) {
    return s.includes('only ') || s.includes('not until')
      ? 'inv_only_so_neither'
      : 'inv_negative_adverbs';
  }
  if (
    s.includes('koşul bağlacı') ||
    s.includes('koşul geçiş') ||
    s.includes("'unless'") ||
    s.includes("'provided that'") ||
    s.includes("'as long as'")
  ) {
    return 'cond_alternatives';
  }
  if (s.includes('koşul cümle')) {
    if (s.includes('type 3') || s.includes('type 2')) return 'cond_type23';
    if (s.includes('mixed')) return 'cond_mixed_wish';
    return 'cond_type01';
  }
  if (
    s.includes('ikili bağlaç') ||
    s.includes('paralel karşılaştırma') ||
    s.includes("'not only") ||
    s.includes("'both") ||
    s.includes("'neither") ||
    s.includes("'either")
  ) {
    return 'conj_paired';
  }
  if (
    s.includes('zıtlık') ||
    s.includes('karşıtlık') ||
    s.includes("'although'") ||
    s.includes("'even though'") ||
    s.includes("'despite'") ||
    s.includes("'in spite of'") ||
    s.includes("'whereas'") ||
    s.includes("'however'") ||
    s.includes("'nevertheless'") ||
    s.includes("'nonetheless'") ||
    s.includes("'even if'") ||
    s.includes("'contrary to'") ||
    s.includes("'in contrast to'") ||
    s.includes("'as opposed to'") ||
    s.includes("'notwithstanding'")
  ) {
    return 'conj_contrast';
  }
  if (
    s.includes('neden bağlacı') ||
    s.includes('neden edatı') ||
    s.includes('neden-sonuç') ||
    s.includes('sonuç geçiş') ||
    s.includes("'because of'") ||
    s.includes("'due to'") ||
    s.includes("'owing to'") ||
    s.includes("'thanks to'") ||
    s.includes("'now that'") ||
    s.includes("'given that'") ||
    s.includes("'therefore'") ||
    s.includes("'thus'") ||
    s.includes("'hence'")
  ) {
    return 'conj_cause_effect';
  }
  if (
    s.includes('ekleme') ||
    s.includes('amaç') ||
    s.includes('önlem') ||
    s.includes("'in case") ||
    s.includes("'so that'") ||
    s.includes("'in order to'") ||
    s.includes("'moreover'") ||
    s.includes("'furthermore'") ||
    s.includes("'besides'") ||
    s.includes("'in addition to'") ||
    s.includes("'as well as'") ||
    s.includes("'lest'")
  ) {
    return 'conj_addition_purpose';
  }
  if (
    s.includes('zaman cümleciği') ||
    s.includes("'as soon as'") ||
    s.includes("'by the time'") ||
    s.includes("'until'") ||
    s.includes("'whenever'")
  ) {
    return 'conj_time';
  }
  if (s.includes('kısaltılmış sıfat') || s.includes('reduced relative')) {
    return 'red_relative_active_passive';
  }
  if (
    s.includes('ortaç öbeği') ||
    s.includes('participle clause') ||
    s.includes('kısaltılmış zaman') ||
    s.includes('sonuç bildiren ortaç')
  ) {
    return 'red_adverbial';
  }
  if (s.includes('edatlı sıfat cümleciği') || s.includes("'whose") || s.includes("'whom'")) {
    return 'rel_whose_where_prep';
  }
  if (s.includes('of which') || s.includes('of whom')) return 'rel_quantifiers_sentential';
  if (s.includes('sıfat cümleciği') || s.includes('relative clause')) {
    return 'rel_defining_nondefining';
  }
  if (s.includes('subjunctive') || s.includes('istek kipi')) return 'nc_ever_subjunctive';
  if (s.includes("'whether'") || s.includes('soru değil düz cümle')) return 'nc_whether_if';
  if (
    s.includes('isim cümleciği') ||
    s.includes('noun clause') ||
    s.includes("that ...' yapısı") ||
    s.includes("'it is + sıfat/isim + that'")
  ) {
    return 'nc_that_fact';
  }
  if (s.includes('edilgen yapı') || s.includes('passive')) return 'passive_basics';
  if (s.includes('geçmişe yönelik kip') || s.includes('modal + have + v3')) {
    return 'modals_past_deduction';
  }
  if (s.includes("'used to + v1'")) return 'modals_past_regret_habits';
  if (
    s.includes('zorunluluk') ||
    s.includes('yasak bildirir') ||
    s.includes('tavsiye/beklenti') ||
    s.includes("'must") ||
    s.includes("'should") ||
    s.includes('have to')
  ) {
    return 'modals_obligation';
  }
  if (s.includes('kip:')) return 'modals_ability_permission';
  if (
    s.includes('gerund') ||
    s.includes('edattan sonra isim-fiil') ||
    s.includes('yöntem bildiren yapı') ||
    s.includes('from + ving')
  ) {
    return 'gi_gerund';
  }
  if (
    s.includes('mastar') ||
    s.includes("+ to v'") ||
    s.includes('it is + sıfat/isim + to v') ||
    s.includes('find/make + it') ||
    s.includes('süre kalıbı') ||
    s.includes("'too + sıfat + to v'") ||
    s.includes('enough') ||
    s.includes("to v' kalıbı")
  ) {
    return 'gi_infinitive_meaning';
  }
  if (s.includes('edat kalıbı')) return 'prep_collocations';
  if (s.includes("'instead of'") || s.includes("'regardless of'") || s.includes("'prior to'")) {
    return 'prep_time_place';
  }
  if (s.includes("'one of the") || s.includes('tekil isim + tekil fiil')) {
    return 'quant_pronouns_agreement';
  }
  if (s.includes('miktar sözcüğü')) return 'quant_countable_uncountable';
  if (s.includes('present perfect')) return 'tenses_present_perfect';
  if (s.includes('past perfect')) return 'tenses_past_perfect';
  if (s.includes('present continuous')) return 'tenses_present_continuous';
  if (s.includes('past continuous')) return 'tenses_past_continuous';
  if (s.includes('simple future') || s.includes("'will + v1'")) return 'tenses_future';
  if (s.includes('simple past')) return 'tenses_simple_past';
  if (
    s.includes('simple present') ||
    s.includes('emir cümlesi') ||
    s.includes('soru cümlesi') ||
    s.includes("'there ")
  ) {
    return 'tenses_simple_present';
  }
  if (s.includes('karşılaştırma') || s.includes('en üstünlük')) {
    return 'quant_countable_uncountable';
  }
  if (
    s.includes('geçiş ifadesi') ||
    s.includes("'in that'") ||
    s.includes("'insofar as'") ||
    s.includes("'rather than'")
  ) {
    return 'conj_contrast';
  }
  return null;
}

export function matchGrammarByNote(grammarNote: string): string | null {
  const raw = grammarNote.trim();
  if (!raw) return null;
  const n = raw.toLocaleLowerCase('tr-TR');
  const dotIdx = n.indexOf('. ');
  const primary = (dotIdx >= 0 ? n.slice(0, dotIdx) : n).trim();
  return matchGrammarText(primary) ?? matchGrammarText(n);
}

export function matchGrammarTopicId(word: Pick<WordItem, 'word' | 'grammarNote' | 'partOfSpeech' | 'usageFunction'>): string | null {
  const fromNote = matchGrammarByNote(word.grammarNote);
  if (fromNote) return fromNote;

  if (word.partOfSpeech === 'prep') {
    const w = word.word.trim().toLowerCase();
    return MOVEMENT_PREPS.has(w) ? 'prep_movement_relation' : 'prep_time_place';
  }
  if (word.partOfSpeech === 'conj') {
    const fn = word.usageFunction.toLocaleLowerCase('tr-TR');
    if (fn.includes('zıt') || fn.includes('karşıt')) return 'conj_contrast';
    if (fn.includes('sebep') || fn.includes('neden') || fn.includes('sonuç')) return 'conj_cause_effect';
    if (fn.includes('zaman')) return 'conj_time';
    if (fn.includes('koşul')) return 'cond_alternatives';
    if (fn.includes('ekleme') || fn.includes('amaç') || fn.includes('örnek')) return 'conj_addition_purpose';
    return 'conj_contrast';
  }
  return null;
}
