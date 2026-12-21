import AsyncStorage from '@react-native-async-storage/async-storage';
import type { SupabaseClient } from '@supabase/supabase-js';
import type { PartOfSpeech, SrsState } from '@/types/database';

export const LEGACY_LOCAL_BACKUP_KEY = '@ydskelime/legacy_backup_v1';

const VALID_POS = new Set<string>(['noun', 'verb', 'adj', 'adv', 'prep', 'conj', 'phrasal']);

export interface LegacyWordRecord {
  id?: number;
  word: string;
  turkish: string;
  pronunciation?: string;
  pronunciation_tr?: string;
  exampleEn?: string;
  example_en?: string;
  exampleTr?: string;
  example_tr?: string;
  answerForm?: string;
  answer_form?: string;
  exampleGlosses?: string | [string, string][];
  example_glosses?: string | [string, string][];
  grammarNote?: string;
  grammar_note?: string;
  partOfSpeech?: string;
  part_of_speech?: string;
  frequencyRank?: number;
  frequency_rank?: number;
  usageFunction?: string;
  usage_function?: string;
  usageReason?: string;
  usage_reason?: string;
  emoji?: string | null;
  imageFile?: string | null;
  image_file?: string | null;
  // Kullanıcı ilerlemesi alanları
  groupIndex?: number;
  group_index?: number;
  position?: number;
  studied?: boolean | number;
  inReviewList?: boolean | number;
  in_review_list?: boolean | number;
  isFavorite?: boolean | number;
  is_favorite?: boolean | number;
  isStuck?: boolean | number;
  is_stuck?: boolean | number;
  isUser?: boolean | number;
  is_user?: boolean | number;
  timesCorrect?: number;
  times_correct?: number;
  timesWrong?: number;
  times_wrong?: number;
}

export interface LegacyAppState {
  nextGroup?: number;
  next_group?: number;
  studiesSinceReview?: number;
  studies_since_review?: number;
  completedStudies?: number;
  completed_studies?: number;
  totalAnswered?: number;
  total_answered?: number;
  totalCorrect?: number;
  total_correct?: number;
  lastDailyReview?: string | null;
  last_daily_review?: string | null;
  studySize?: number;
  study_size?: number;
}

export interface LegacyUserStudy {
  id: number;
  name: string;
  createdAt?: number;
  created_at?: number;
}

export interface LegacyUserStudyWord {
  studyId?: number;
  study_id?: number;
  wordId?: number;
  word_id?: number;
  position?: number;
  done?: boolean | number;
}

export interface LegacyBackupPayload {
  version?: number;
  exportedAt?: string;
  words: LegacyWordRecord[];
  app_state?: LegacyAppState | null;
  user_studies?: LegacyUserStudy[];
  user_study_words?: LegacyUserStudyWord[];
}

export interface MigrationPreview {
  totalWords: number;
  userWords: number;
  progressWords: number;
  favoriteCount: number;
  reviewListCount: number;
  customDecks: number;
  hasAppState: boolean;
}

export interface MigrationReport {
  userWordsUpserted: number;
  progressUpserted: number;
  customDecksCreated: number;
  deckCardsLinked: number;
  stateSynced: boolean;
  skipped: number;
  warnings: string[];
}

export function normalizeWordKey(raw: string): string {
  return raw
    .replace(/\u2019/g, "'")
    .replace(/\u02BC/g, "'")
    .trim()
    .replace(/\s+/g, ' ')
    .toLowerCase();
}

function toBool(v: boolean | number | undefined | null): boolean {
  return v === true || v === 1;
}

function toPos(v: string | undefined): PartOfSpeech {
  const clean = (v ?? '').trim().toLowerCase();
  return VALID_POS.has(clean) ? (clean as PartOfSpeech) : '';
}

function parseGlosses(raw: string | [string, string][] | undefined): [string, string][] {
  if (!raw) return [];
  if (Array.isArray(raw)) {
    return raw
      .filter((pair): pair is [string, string] => Array.isArray(pair) && pair.length >= 2)
      .map(([k, v]) => [String(k), String(v)]);
  }
  return raw
    .split('\n')
    .filter((line) => line.includes('='))
    .map((line) => {
      const idx = line.indexOf('=');
      return [line.slice(0, idx), line.slice(idx + 1)] as [string, string];
    });
}

function hasProgressSignal(w: LegacyWordRecord): boolean {
  return (
    toBool(w.studied) ||
    toBool(w.inReviewList ?? w.in_review_list) ||
    toBool(w.isFavorite ?? w.is_favorite) ||
    toBool(w.isStuck ?? w.is_stuck) ||
    (w.timesCorrect ?? w.times_correct ?? 0) > 0 ||
    (w.timesWrong ?? w.times_wrong ?? 0) > 0
  );
}

/**
 * Android Room JSON yedeğini, düz JSON kelime dizisini veya "kelime=anlam" / CSV
 * metnini tek tip LegacyBackupPayload biçimine ayrıştırır.
 */
export function parseLegacyInput(rawText: string): LegacyBackupPayload {
  const trimmed = rawText.trim();
  if (!trimmed) {
    throw new Error('Aktarılacak veri boş.');
  }

  if (trimmed.startsWith('{') || trimmed.startsWith('[')) {
    let parsed: unknown;
    try {
      parsed = JSON.parse(trimmed);
    } catch {
      throw new Error('Geçersiz JSON biçimi. Lütfen dışa aktarılan JSON dosyasını kontrol edin.');
    }

    if (Array.isArray(parsed)) {
      const words = parsed.filter(
        (item): item is LegacyWordRecord =>
          typeof item === 'object' &&
          item !== null &&
          typeof (item as LegacyWordRecord).word === 'string' &&
          typeof (item as LegacyWordRecord).turkish === 'string',
      );
      if (words.length === 0) {
        throw new Error('JSON dizisinde geçerli "word" ve "turkish" alanı içeren kayıt bulunamadı.');
      }
      return { words };
    }

    if (typeof parsed === 'object' && parsed !== null) {
      const obj = parsed as Record<string, unknown>;
      const wordsRaw = Array.isArray(obj.words) ? obj.words : [];
      const words = wordsRaw.filter(
        (item): item is LegacyWordRecord =>
          typeof item === 'object' &&
          item !== null &&
          typeof (item as LegacyWordRecord).word === 'string' &&
          typeof (item as LegacyWordRecord).turkish === 'string',
      );
      if (words.length === 0) {
        throw new Error('JSON nesnesinde geçerli "words" listesi bulunamadı.');
      }
      return {
        version: typeof obj.version === 'number' ? obj.version : undefined,
        exportedAt: typeof obj.exportedAt === 'string' ? obj.exportedAt : undefined,
        words,
        app_state: (obj.app_state as LegacyAppState | undefined) ?? null,
        user_studies: Array.isArray(obj.user_studies) ? (obj.user_studies as LegacyUserStudy[]) : [],
        user_study_words: Array.isArray(obj.user_study_words)
          ? (obj.user_study_words as LegacyUserStudyWord[])
          : [],
      };
    }
  }

  // Basit metin desteği: "kelime = türkçe" veya CSV/TSV satırları
  const words: LegacyWordRecord[] = [];
  const lines = trimmed.split(/\r?\n/);
  for (const rawLine of lines) {
    const line = rawLine.trim();
    if (!line || line.startsWith('#')) continue;
    let parts: string[];
    if (line.includes('\t')) {
      parts = line.split('\t');
    } else if (line.includes('=')) {
      const idx = line.indexOf('=');
      parts = [line.slice(0, idx), line.slice(idx + 1)];
    } else if (line.includes(';')) {
      parts = line.split(';');
    } else if (line.includes(',')) {
      parts = line.split(',');
    } else {
      continue;
    }

    const word = (parts[0] ?? '').trim();
    const turkish = (parts[1] ?? '').trim();
    if (!word || !turkish) continue;
    if (word.toLowerCase() === 'word' && turkish.toLowerCase() === 'turkish') continue;

    words.push({
      word,
      turkish,
      exampleEn: (parts[2] ?? '').trim(),
      exampleTr: (parts[3] ?? '').trim(),
      isUser: true,
    });
  }

  if (words.length === 0) {
    throw new Error(
      'Veri ayrıştırılamadı. Android JSON yedeği veya satır başına "kelime = anlam" biçiminde metin girin.',
    );
  }
  return { words };
}

export function previewLegacyPayload(payload: LegacyBackupPayload): MigrationPreview {
  let userWords = 0;
  let progressWords = 0;
  let favoriteCount = 0;
  let reviewListCount = 0;

  for (const w of payload.words) {
    const isUser = toBool(w.isUser ?? w.is_user) || (typeof w.id === 'number' && w.id >= 1_000_000);
    if (isUser) userWords++;
    if (hasProgressSignal(w)) progressWords++;
    if (toBool(w.isFavorite ?? w.is_favorite)) favoriteCount++;
    if (toBool(w.inReviewList ?? w.in_review_list)) reviewListCount++;
  }

  return {
    totalWords: payload.words.length,
    userWords,
    progressWords,
    favoriteCount,
    reviewListCount,
    customDecks: payload.user_studies?.length ?? 0,
    hasAppState: Boolean(payload.app_state),
  };
}

export async function readLocalLegacyBackup(): Promise<LegacyBackupPayload | null> {
  const raw = await AsyncStorage.getItem(LEGACY_LOCAL_BACKUP_KEY);
  if (!raw) return null;
  try {
    return parseLegacyInput(raw);
  } catch {
    return null;
  }
}

export async function clearLocalLegacyBackup(): Promise<void> {
  await AsyncStorage.removeItem(LEGACY_LOCAL_BACKUP_KEY);
}

function deriveInitialSrs(studied: boolean, inReviewList: boolean, timesCorrect: number, timesWrong: number) {
  const now = new Date();
  if (!studied) {
    return {
      srs_state: 'new' as SrsState,
      ease_factor: 2.5,
      interval_days: 0,
      repetitions: 0,
      lapses: timesWrong,
      next_review_at: null as string | null,
      last_reviewed_at: null as string | null,
    };
  }
  if (inReviewList) {
    return {
      srs_state: 'relearning' as SrsState,
      ease_factor: Math.max(1.3, Number((2.5 - timesWrong * 0.15).toFixed(2))),
      interval_days: 1,
      repetitions: 0,
      lapses: Math.max(1, timesWrong),
      next_review_at: now.toISOString(),
      last_reviewed_at: now.toISOString(),
    };
  }
  const reps = Math.max(1, Math.min(6, timesCorrect || 1));
  const intervalDays = reps === 1 ? 1 : reps === 2 ? 6 : Math.min(60, Math.round(6 * Math.pow(2.2, reps - 2)));
  const nextReview = new Date(now.getTime() + intervalDays * 24 * 60 * 60 * 1000);
  return {
    srs_state: (reps >= 4 ? 'mastered' : 'review') as SrsState,
    ease_factor: 2.5,
    interval_days: intervalDays,
    repetitions: reps,
    lapses: timesWrong,
    next_review_at: nextReview.toISOString(),
    last_reviewed_at: now.toISOString(),
  };
}

function chunk<T>(items: T[], size: number): T[][] {
  const out: T[][] = [];
  for (let i = 0; i < items.length; i += size) {
    out.push(items.slice(i, i + size));
  }
  return out;
}

/**
 * Eski Android / yerel verileri giriş yapmış kullanıcının Supabase hesabına
 * tek tıkla ve idempotent (tekrar çalıştırıldığında veri çoğaltmayan) biçimde aktarır.
 */
export async function migrateLegacyDataToSupabase(
  supabase: SupabaseClient,
  userId: string,
  payload: LegacyBackupPayload,
  onProgress?: (percent: number, label: string) => void,
): Promise<MigrationReport> {
  const report: MigrationReport = {
    userWordsUpserted: 0,
    progressUpserted: 0,
    customDecksCreated: 0,
    deckCardsLinked: 0,
    stateSynced: false,
    skipped: 0,
    warnings: [],
  };

  onProgress?.(5, 'Sistem kelime havuzu eşleştiriliyor...');

  // 1. Sistem kartlarını (source_word_id ve word_normalized -> card.id) çek
  const systemBySourceId = new Map<number, number>();
  const systemByNorm = new Map<string, number>();

  const pageSize = 1000;
  for (let from = 0; ; from += pageSize) {
    const { data, error } = await supabase
      .from('cards')
      .select('id, source_word_id, word_normalized')
      .eq('is_system', true)
      .range(from, from + pageSize - 1);

    if (error) {
      throw new Error(`Sistem kartları okunamadı: ${error.message}`);
    }
    if (!data || data.length === 0) break;
    for (const row of data) {
      if (typeof row.source_word_id === 'number') {
        systemBySourceId.set(row.source_word_id, row.id);
      }
      if (typeof row.word_normalized === 'string') {
        systemByNorm.set(row.word_normalized, row.id);
      }
    }
    if (data.length < pageSize) break;
  }

  // 2. Kullanıcının özel kelimelerini belirle ve Supabase'e aktar
  onProgress?.(20, 'Kullanıcı kelimeleri aktarılıyor...');
  const legacyIdToCardId = new Map<number, number>();
  const normToCardId = new Map<string, number>();
  const userCardsToInsert: {
    legacyId?: number;
    row: Record<string, unknown>;
    norm: string;
  }[] = [];

  const seenUserNorms = new Set<string>();

  for (const w of payload.words) {
    const norm = normalizeWordKey(w.word);
    if (!norm || !w.turkish.trim()) {
      report.skipped++;
      continue;
    }

    const explicitUser = toBool(w.isUser ?? w.is_user) || (typeof w.id === 'number' && w.id >= 1_000_000);
    const matchedSystemId =
      !explicitUser && typeof w.id === 'number' && systemBySourceId.has(w.id)
        ? systemBySourceId.get(w.id)
        : !explicitUser
          ? systemByNorm.get(norm)
          : undefined;

    if (matchedSystemId !== undefined) {
      if (typeof w.id === 'number') legacyIdToCardId.set(w.id, matchedSystemId);
      normToCardId.set(norm, matchedSystemId);
      continue;
    }

    if (seenUserNorms.has(norm)) {
      report.skipped++;
      continue;
    }
    seenUserNorms.add(norm);

    const exampleEn = (w.exampleEn ?? w.example_en ?? '').trim();
    const exampleTr = (w.exampleTr ?? w.example_tr ?? '').trim();
    const answerForm = (w.answerForm ?? w.answer_form ?? w.word).trim();

    userCardsToInsert.push({
      legacyId: w.id,
      norm,
      row: {
        user_id: userId,
        deck_id: null,
        source_word_id: typeof w.id === 'number' ? w.id : null,
        is_system: false,
        word: w.word.trim(),
        word_normalized: norm,
        turkish: w.turkish.trim(),
        pronunciation: (w.pronunciation ?? w.pronunciation_tr ?? '').trim(),
        part_of_speech: toPos(w.partOfSpeech ?? w.part_of_speech),
        frequency_rank: Number(w.frequencyRank ?? w.frequency_rank ?? 0) || 0,
        example_en: exampleEn,
        example_tr: exampleTr,
        answer_form: answerForm,
        example_glosses: parseGlosses(w.exampleGlosses ?? w.example_glosses),
        grammar_note: (w.grammarNote ?? w.grammar_note ?? '').trim(),
        usage_function: (w.usageFunction ?? w.usage_function ?? '').trim(),
        usage_reason: (w.usageReason ?? w.usage_reason ?? '').trim(),
        emoji: w.emoji ?? null,
        image_url: null,
        tags: ['migrated'],
        metadata: { migrated_from: 'android_local' },
      },
    });
  }

  // Mevcut kullanıcı kartlarını çek (çakışmasız idempotent güncelleme)
  const existingUserCards = new Map<string, number>();
  const { data: existingRows, error: existingErr } = await supabase
    .from('cards')
    .select('id, word_normalized')
    .eq('user_id', userId)
    .eq('is_system', false)
    .is('deleted_at', null);

  if (existingErr) {
    throw new Error(`Mevcut kullanıcı kartları okunamadı: ${existingErr.message}`);
  }
  for (const row of existingRows ?? []) {
    existingUserCards.set(row.word_normalized, row.id);
  }

  const brandNewUserCards = userCardsToInsert.filter((item) => !existingUserCards.has(item.norm));
  const alreadyPresentUserCards = userCardsToInsert.filter((item) => existingUserCards.has(item.norm));

  for (const item of alreadyPresentUserCards) {
    const existingId = existingUserCards.get(item.norm)!;
    if (typeof item.legacyId === 'number') legacyIdToCardId.set(item.legacyId, existingId);
    normToCardId.set(item.norm, existingId);
  }

  for (const batch of chunk(brandNewUserCards, 100)) {
    const { data: inserted, error: insErr } = await supabase
      .from('cards')
      .insert(batch.map((b) => b.row))
      .select('id, word_normalized');

    if (insErr) {
      throw new Error(`Kullanıcı kelimeleri eklenemedi: ${insErr.message}`);
    }
    const insertedMap = new Map<string, number>();
    for (const r of inserted ?? []) {
      insertedMap.set(r.word_normalized, r.id);
    }
    for (const b of batch) {
      const cardId = insertedMap.get(b.norm);
      if (cardId !== undefined) {
        if (typeof b.legacyId === 'number') legacyIdToCardId.set(b.legacyId, cardId);
        normToCardId.set(b.norm, cardId);
        report.userWordsUpserted++;
      }
    }
  }

  // 3. İlerleme kayıtlarını (user_progress) toplu upsert et
  onProgress?.(55, 'Çalışma ilerlemesi ve listeler aktarılıyor...');
  const progressMap = new Map<number, Record<string, unknown>>();

  for (const w of payload.words) {
    if (!hasProgressSignal(w)) continue;
    const norm = normalizeWordKey(w.word);
    const cardId =
      (typeof w.id === 'number' ? legacyIdToCardId.get(w.id) : undefined) ?? normToCardId.get(norm);
    if (cardId === undefined) continue;

    const studied = toBool(w.studied);
    const inReviewList = toBool(w.inReviewList ?? w.in_review_list);
    const isFavorite = toBool(w.isFavorite ?? w.is_favorite);
    const isStuck = toBool(w.isStuck ?? w.is_stuck);
    const timesCorrect = Math.max(0, Number(w.timesCorrect ?? w.times_correct ?? 0) || 0);
    const timesWrong = Math.max(0, Number(w.timesWrong ?? w.times_wrong ?? 0) || 0);
    const groupIndex = Number(w.groupIndex ?? w.group_index ?? -1);
    const position = Math.max(0, Number(w.position ?? 0) || 0);
    const srs = deriveInitialSrs(studied, inReviewList, timesCorrect, timesWrong);

    progressMap.set(cardId, {
      user_id: userId,
      card_id: cardId,
      group_index: Number.isFinite(groupIndex) ? groupIndex : -1,
      position,
      studied,
      in_review_list: inReviewList,
      is_favorite: isFavorite,
      is_stuck: isStuck,
      times_correct: timesCorrect,
      times_wrong: timesWrong,
      ...srs,
      metadata: { migrated_from: 'android_local' },
    });
  }

  const progressRows = Array.from(progressMap.values());
  for (const batch of chunk(progressRows, 200)) {
    const { error: progErr } = await supabase
      .from('user_progress')
      .upsert(batch, { onConflict: 'user_id,card_id' });
    if (progErr) {
      throw new Error(`İlerleme kayıtları aktarılamadı: ${progErr.message}`);
    }
    report.progressUpserted += batch.length;
  }

  // 4. Kullanıcının özel çalışma sayfalarını ("Benim Çalışmam" -> decks + deck_cards) aktar
  if (payload.user_studies && payload.user_studies.length > 0) {
    onProgress?.(78, 'Özel çalışma desteleri aktarılıyor...');
    const { data: existingDecks } = await supabase
      .from('decks')
      .select('id, name')
      .eq('user_id', userId)
      .eq('is_system', false)
      .is('deleted_at', null);

    const existingDeckByName = new Map<string, number>();
    for (const d of existingDecks ?? []) {
      existingDeckByName.set(d.name.trim().toLowerCase(), d.id);
    }

    const legacyStudyToDeckId = new Map<number, number>();
    for (const study of payload.user_studies) {
      const cleanName = study.name.trim();
      if (!cleanName) continue;
      const existingId = existingDeckByName.get(cleanName.toLowerCase());
      if (existingId !== undefined) {
        legacyStudyToDeckId.set(study.id, existingId);
        continue;
      }

      const { data: created, error: deckErr } = await supabase
        .from('decks')
        .insert({
          user_id: userId,
          name: cleanName,
          description: 'Android uygulamasından aktarıldı',
          deck_type: 'imported',
          is_system: false,
          tags: ['migrated'],
          metadata: { legacy_study_id: study.id },
        })
        .select('id')
        .single();

      if (deckErr || !created) {
        report.warnings.push(`"${cleanName}" destesi oluşturulamadı: ${deckErr?.message ?? 'bilinmeyen hata'}`);
        continue;
      }
      legacyStudyToDeckId.set(study.id, created.id);
      report.customDecksCreated++;
    }

    const deckCardRows: Record<string, unknown>[] = [];
    for (const sw of payload.user_study_words ?? []) {
      const sId = sw.studyId ?? sw.study_id;
      const wId = sw.wordId ?? sw.word_id;
      if (sId === undefined || wId === undefined) continue;
      const deckId = legacyStudyToDeckId.get(sId);
      const cardId = legacyIdToCardId.get(wId);
      if (deckId === undefined || cardId === undefined) continue;
      deckCardRows.push({
        deck_id: deckId,
        card_id: cardId,
        user_id: userId,
        position: Math.max(0, Number(sw.position ?? 0) || 0),
        done: toBool(sw.done),
      });
    }

    for (const batch of chunk(deckCardRows, 200)) {
      const { error: dcErr } = await supabase
        .from('deck_cards')
        .upsert(batch, { onConflict: 'deck_id,card_id' });
      if (dcErr) {
        report.warnings.push(`Bazı deste-kart bağları eklenemedi: ${dcErr.message}`);
      } else {
        report.deckCardsLinked += batch.length;
      }
    }
  }

  // 5. Genel sayaçları (app_state -> user_state) veri kaybetmeden birleştir
  if (payload.app_state) {
    onProgress?.(92, 'Genel istatistik ve ayarlar eşitleniyor...');
    const s = payload.app_state;
    const { data: current } = await supabase
      .from('user_state')
      .select('next_group, completed_studies, total_answered, total_correct, study_size, last_daily_review')
      .eq('user_id', userId)
      .maybeSingle();

    const rawSize = Number(s.studySize ?? s.study_size ?? current?.study_size ?? 10);
    const safeSize = [10, 15, 20, 25, 30].includes(rawSize) ? rawSize : 10;

    const { error: stateErr } = await supabase.from('user_state').upsert(
      {
        user_id: userId,
        next_group: Math.max(current?.next_group ?? 0, Number(s.nextGroup ?? s.next_group ?? 0) || 0),
        studies_since_review: Number(s.studiesSinceReview ?? s.studies_since_review ?? 0) || 0,
        completed_studies: Math.max(
          current?.completed_studies ?? 0,
          Number(s.completedStudies ?? s.completed_studies ?? 0) || 0,
        ),
        total_answered: Math.max(
          current?.total_answered ?? 0,
          Number(s.totalAnswered ?? s.total_answered ?? 0) || 0,
        ),
        total_correct: Math.max(
          current?.total_correct ?? 0,
          Number(s.totalCorrect ?? s.total_correct ?? 0) || 0,
        ),
        last_daily_review: s.lastDailyReview ?? s.last_daily_review ?? current?.last_daily_review ?? null,
        study_size: safeSize,
      },
      { onConflict: 'user_id' },
    );
    if (stateErr) {
      report.warnings.push(`Genel sayaçlar güncellenemedi: ${stateErr.message}`);
    } else {
      report.stateSynced = true;
    }
  }

  onProgress?.(100, 'Aktarım tamamlandı.');
  return report;
}
