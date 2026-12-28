import AsyncStorage from '@react-native-async-storage/async-storage';
import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { useAuth } from '@/context/AuthContext';
import { calculateNextSrs, isSrsDue, type SrsRating } from '@/domain/srs';
import {
  computeGate,
  dailyReviewWordIds,
  gateReason,
  generalReviewOrder,
  nextRecentExamWords,
  reviewListAfterReview,
  reviewListAfterStudy,
  todayIsoDate,
} from '@/domain/studyRules';
import { normalizeWord } from '@/domain/typingRules';
import {
  defaultStudyState,
  defaultWordProgress,
  WORD_TYPES,
  type Answer,
  type CompletedGroupSummary,
  type QuizKind,
  type StudyGate,
  type StudyProgressState,
  type UserStudyDeck,
  type WordItem,
  type WordProgress,
  type WordWithProgress,
} from '@/domain/types';
import {
  scorePercent,
  YdsExamGenerator,
  type YdsAnswer,
  type YdsAvailability,
  type YdsExamArchiveRecord,
  type YdsExamSizeKey,
  type YdsItemUsage,
} from '@/domain/ydsExam';
import { getSystemWords, getYdsBank } from '@/lib/catalog';
import { getSupabaseClient } from '@/lib/supabase';
import type { PartOfSpeech } from '@/types/database';

interface PersistedSnapshot {
  progress: Record<string, WordProgress>;
  state: StudyProgressState;
  userWords: WordItem[];
  userStudies?: UserStudyDeck[];
  ydsExams: YdsExamArchiveRecord[];
}

export interface AppStats {
  totalWords: number;
  studiedCount: number;
  learnedCount: number;
  dueSrsCount: number;
  masteredCount: number;
  reviewListCount: number;
  favoriteCount: number;
  stuckCount: number;
  completedStudies: number;
  totalAnswered: number;
  totalCorrect: number;
  accuracyPercent: number;
}

interface AppDataContextValue {
  ready: boolean;
  syncing: boolean;
  lastSyncedAt: string | null;
  refreshFromCloud: (opts?: { silent?: boolean }) => Promise<void>;
  allWords: WordWithProgress[];
  state: StudyProgressState;
  gate: StudyGate;
  typeGate: StudyGate;
  gateMessage: string | null;
  stats: AppStats;
  dueSrsWords: WordWithProgress[];
  reviewListWords: WordWithProgress[];
  favoriteWords: WordWithProgress[];
  stuckWords: WordWithProgress[];
  studiedWords: WordWithProgress[];
  ydsExams: YdsExamArchiveRecord[];
  ydsUsageMap: Map<string, YdsItemUsage>;
  userStudies: UserStudyDeck[];
  completedGroups: CompletedGroupSummary[];
  getYdsAvailability: (size: YdsExamSizeKey) => YdsAvailability;
  getYdsExamById: (examId: number) => YdsExamArchiveRecord | undefined;
  getWordById: (id: number) => WordWithProgress | undefined;
  getNextStudyGroupWords: () => WordWithProgress[];
  getNextTypeStudyWords: (pos: Exclude<PartOfSpeech, ''>) => WordWithProgress[];
  getNextUserStudyWords: (studyId: number) => WordWithProgress[];
  getStudyRetakeWords: (opts: { groupIndex?: number; studyId?: number }) => WordWithProgress[];
  getOpenCountByType: (pos: Exclude<PartOfSpeech, ''>) => number;
  getMandatoryReviewWords: () => WordWithProgress[];
  getDailyReviewWords: () => WordWithProgress[];
  getGeneralReviewWords: (limit: number) => WordWithProgress[];
  createUserStudy: (name: string, wordIds: number[]) => Promise<UserStudyDeck | null>;
  deleteUserStudy: (studyId: number) => Promise<void>;
  completeQuizSession: (params: {
    kind: QuizKind;
    wordIds: number[];
    answers: Answer[];
    userStudyId?: number;
  }) => Promise<void>;
  exportBackupJsonForAndroid: () => string;
  rateSrsCard: (wordId: number, rating: SrsRating) => Promise<void>;
  toggleFavorite: (wordId: number) => Promise<void>;
  toggleStuck: (wordId: number) => Promise<void>;
  setStudySize: (size: 10 | 15 | 20 | 25 | 30) => Promise<void>;
  addUserWord: (input: {
    word: string;
    turkish: string;
    exampleEn?: string;
    exampleTr?: string;
    partOfSpeech?: PartOfSpeech;
  }) => Promise<{ ok: boolean; error?: string }>;
  saveYdsExamResult: (sizeName: YdsExamSizeKey, answers: YdsAnswer[]) => Promise<YdsExamArchiveRecord>;
  resetAllProgress: () => Promise<void>;
}

const AppDataContext = createContext<AppDataContextValue | null>(null);

const SYSTEM_CARD_MAP_CACHE_KEY = '@ydskelime/system_card_map_v1';

function storageKeyFor(userId: string | null): string {
  return userId ? `@ydskelime/state_v1_${userId}` : '@ydskelime/local_state_v1';
}

function withTimeout<T>(promise: Promise<T>, ms: number, label: string): Promise<T> {
  return new Promise<T>((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error(`${label} zaman aşımına uğradı`)), ms);
    promise.then(
      (val) => {
        clearTimeout(timer);
        resolve(val);
      },
      (err) => {
        clearTimeout(timer);
        reject(err);
      },
    );
  });
}

function mergeProgressItem(local: WordProgress | undefined, cloud: WordProgress): WordProgress {
  if (!local) return cloud;
  const localTs = local.lastReviewedAt ? new Date(local.lastReviewedAt).getTime() : 0;
  const cloudTs = cloud.lastReviewedAt ? new Date(cloud.lastReviewedAt).getTime() : 0;
  const newer = localTs > cloudTs ? local : cloud;
  return {
    ...newer,
    wordId: cloud.wordId,
    groupIndex: cloud.groupIndex >= 0 ? cloud.groupIndex : local.groupIndex,
    position: cloud.groupIndex >= 0 ? cloud.position : local.position,
    studied: local.studied || cloud.studied,
    inReviewList: newer.inReviewList,
    isFavorite: local.isFavorite || cloud.isFavorite,
    isStuck: local.isStuck || cloud.isStuck,
    timesCorrect: Math.max(local.timesCorrect, cloud.timesCorrect),
    timesWrong: Math.max(local.timesWrong, cloud.timesWrong),
  };
}

function sortByFrequency(words: WordItem[]): WordItem[] {
  return [...words].sort((a, b) => {
    const ra = a.frequencyRank > 0 ? a.frequencyRank : Number.MAX_SAFE_INTEGER;
    const rb = b.frequencyRank > 0 ? b.frequencyRank : Number.MAX_SAFE_INTEGER;
    return ra !== rb ? ra - rb : a.id - b.id;
  });
}

export function AppDataProvider({ children }: { children: React.ReactNode }) {
  const { user, isConfigured } = useAuth();
  const userId = user?.id ?? null;
  const systemWords = useMemo(() => getSystemWords(), []);
  const ydsBank = useMemo(() => getYdsBank(), []);
  const ydsGenerator = useMemo(() => new YdsExamGenerator(ydsBank), [ydsBank]);

  const [ready, setReady] = useState(false);
  const [syncing, setSyncing] = useState(false);
  const [lastSyncedAt, setLastSyncedAt] = useState<string | null>(null);
  const [progressMap, setProgressMap] = useState<Record<number, WordProgress>>({});
  const [studyState, setStudyState] = useState<StudyProgressState>(() => defaultStudyState());
  const [userWords, setUserWords] = useState<WordItem[]>([]);
  const [userStudies, setUserStudies] = useState<UserStudyDeck[]>([]);
  const [ydsExams, setYdsExams] = useState<YdsExamArchiveRecord[]>([]);

  // Güncel state'leri stable callback'ler ve arka plan eşitlemesi için ref'te tut (sonsuz döngüyü önler)
  const progressRef = useRef<Record<number, WordProgress>>({});
  const studyStateRef = useRef<StudyProgressState>(studyState);
  const userWordsRef = useRef<WordItem[]>([]);
  const userStudiesRef = useRef<UserStudyDeck[]>([]);
  const ydsExamsRef = useRef<YdsExamArchiveRecord[]>([]);
  progressRef.current = progressMap;
  studyStateRef.current = studyState;
  userWordsRef.current = userWords;
  userStudiesRef.current = userStudies;
  ydsExamsRef.current = ydsExams;

  // source_word_id -> Supabase cards.id eşlemesi (bulut senkronizasyonu için)
  const cloudCardIdByWordId = useRef<Map<number, number>>(new Map());
  const wordIdByCloudCardId = useRef<Map<number, number>>(new Map());
  const syncRunIdRef = useRef(0);
  const lastAutoSyncMsRef = useRef(0);

  const persistLocal = useCallback(
    async (
      nextProgress: Record<number, WordProgress>,
      nextState: StudyProgressState,
      nextUserWords: WordItem[],
      nextExams: YdsExamArchiveRecord[],
      nextUserStudies?: UserStudyDeck[],
    ) => {
      const snapshot: PersistedSnapshot = {
        progress: Object.fromEntries(Object.entries(nextProgress)),
        state: nextState,
        userWords: nextUserWords,
        userStudies: nextUserStudies ?? userStudiesRef.current,
        ydsExams: nextExams,
      };
      try {
        await AsyncStorage.setItem(storageKeyFor(userId), JSON.stringify(snapshot));
      } catch {
        // Depolama kotası vb. durumlarda arayüzü kilitleme
      }
    },
    [userId],
  );

  // Hızlı, tek-tur paralel ve zaman aşımlı otomatik bulut eşitleme
  const syncFromCloud = useCallback(
    async (opts?: {
      silent?: boolean;
      baseProgress?: Record<number, WordProgress>;
      baseState?: StudyProgressState;
      baseUserWords?: WordItem[];
      baseUserStudies?: UserStudyDeck[];
      baseExams?: YdsExamArchiveRecord[];
    }) => {
      const supabase = getSupabaseClient();
      if (!supabase || !isConfigured || !userId) {
        setSyncing(false);
        return;
      }

      const runId = ++syncRunIdRef.current;
      if (!opts?.silent) setSyncing(true);

      try {
        // 1) Sistem kartlarının source_word_id <-> cards.id haritasını yerel önbellekten anında yükle
        const mapByWord = new Map<number, number>(cloudCardIdByWordId.current);
        const mapByCloud = new Map<number, number>(wordIdByCloudCardId.current);

        if (mapByWord.size < systemWords.length) {
          try {
            const cachedRaw = await AsyncStorage.getItem(SYSTEM_CARD_MAP_CACHE_KEY);
            if (cachedRaw) {
              const pairs = JSON.parse(cachedRaw) as [number, number][];
              if (Array.isArray(pairs)) {
                for (const [wid, cid] of pairs) {
                  mapByWord.set(wid, cid);
                  mapByCloud.set(cid, wid);
                }
              }
            }
          } catch {
            // Önbellek bozuksa buluttan çekilecek
          }
        }

        const needSystemMap = mapByWord.size < systemWords.length;

        // 2) Tüm sorguları tek paralel turda çalıştır (ardışık beklemeyi sıfırlar)
        const fetchAll = async () => {
          const systemPagesPromise = needSystemMap
            ? Promise.all([
                supabase.from('cards').select('id, source_word_id').eq('is_system', true).range(0, 999),
                supabase.from('cards').select('id, source_word_id').eq('is_system', true).range(1000, 1999),
                supabase.from('cards').select('id, source_word_id').eq('is_system', true).range(2000, 2999),
                supabase.from('cards').select('id, source_word_id').eq('is_system', true).range(3000, 3999),
              ])
            : Promise.resolve(null);

          const [
            systemPages,
            customCardsRes,
            progRes,
            stRes,
            deckRes,
            deckCardRes,
            examRes,
            examQRes,
          ] = await Promise.all([
            systemPagesPromise,
            supabase.from('cards').select('*').eq('user_id', userId).eq('is_system', false).is('deleted_at', null),
            supabase.from('user_progress').select('*').eq('user_id', userId),
            supabase.from('user_state').select('*').eq('user_id', userId).maybeSingle(),
            supabase.from('decks').select('*').eq('user_id', userId).eq('is_system', false).is('deleted_at', null).order('created_at', { ascending: false }),
            supabase.from('deck_cards').select('*').eq('user_id', userId).order('position', { ascending: true }),
            supabase.from('yds_exams').select('*').eq('user_id', userId).is('deleted_at', null).order('created_at', { ascending: false }).limit(50),
            supabase.from('yds_exam_questions').select('*').eq('user_id', userId).order('position', { ascending: true }),
          ]);

          return {
            systemPages,
            customCards: customCardsRes.data,
            progRows: progRes.data,
            stRow: stRes.data,
            deckRows: deckRes.data,
            deckCardRows: deckCardRes.data,
            examRows: examRes.data,
            examQRows: examQRes.data,
          };
        };

        const {
          systemPages,
          customCards,
          progRows,
          stRow,
          deckRows,
          deckCardRows,
          examRows,
          examQRows,
        } = await withTimeout(fetchAll(), 12_000, 'Bulut eşitleme');

        if (runId !== syncRunIdRef.current) return;

        if (systemPages) {
          const pairsToCache: [number, number][] = [];
          for (const page of systemPages) {
            for (const row of page.data ?? []) {
              if (typeof row.source_word_id === 'number') {
                mapByWord.set(row.source_word_id, row.id);
                mapByCloud.set(row.id, row.source_word_id);
                pairsToCache.push([row.source_word_id, row.id]);
              }
            }
          }
          if (pairsToCache.length >= systemWords.length) {
            AsyncStorage.setItem(SYSTEM_CARD_MAP_CACHE_KEY, JSON.stringify(pairsToCache)).catch(() => {});
          }
        }

        const cloudUserWords: WordItem[] = [];
        for (const c of customCards ?? []) {
          const localId = typeof c.source_word_id === 'number' ? c.source_word_id : 1_000_000 + c.id;
          mapByWord.set(localId, c.id);
          mapByCloud.set(c.id, localId);
          cloudUserWords.push({
            id: localId,
            cardDbId: c.id,
            word: c.word,
            turkish: c.turkish,
            pronunciation: c.pronunciation ?? '',
            partOfSpeech: (c.part_of_speech ?? '') as PartOfSpeech,
            frequencyRank: c.frequency_rank ?? 0,
            exampleEn: c.example_en ?? '',
            exampleTr: c.example_tr ?? '',
            answerForm: c.answer_form || c.word,
            exampleGlosses: Array.isArray(c.example_glosses) ? c.example_glosses : [],
            grammarNote: c.grammar_note ?? '',
            usageFunction: c.usage_function ?? '',
            usageReason: c.usage_reason ?? '',
            emoji: c.emoji ?? null,
            isUser: true,
          });
        }

        cloudCardIdByWordId.current = mapByWord;
        wordIdByCloudCardId.current = mapByCloud;

        const cloudStudies: UserStudyDeck[] = (deckRows ?? []).map((d) => {
          const links = (deckCardRows ?? []).filter((dc) => dc.deck_id === d.id);
          const wordIds = links
            .map((dc) => mapByCloud.get(dc.card_id))
            .filter((id): id is number => id !== undefined);
          const doneWordIds = links
            .filter((dc) => dc.done)
            .map((dc) => mapByCloud.get(dc.card_id))
            .filter((id): id is number => id !== undefined);
          return {
            id: d.id,
            cloudDeckId: d.id,
            name: d.name,
            createdAt: d.created_at,
            wordIds,
            doneWordIds,
          };
        });

        const qsByExam = new Map<number, YdsAnswer[]>();
        for (const qr of examQRows ?? []) {
          const list = qsByExam.get(qr.exam_id) ?? [];
          const meta = (qr.metadata ?? {}) as Record<string, unknown>;
          list.push({
            question: {
              id: qr.item_id,
              bankGroupId: qr.bank_group_id,
              section: qr.section,
              prompt: qr.prompt,
              options: Array.isArray(qr.options) ? qr.options : [],
              correctIndex: qr.correct_index,
              explanation: qr.explanation ?? '',
              sentenceTr: typeof meta.sentence_tr === 'string' ? meta.sentence_tr : '',
              tips: typeof meta.tips === 'string' ? meta.tips : '',
              grammarTopicIds: Array.isArray(meta.grammar_topic_ids)
                ? (meta.grammar_topic_ids as string[])
                : [],
              wordIds: Array.isArray(meta.word_ids)
                ? (meta.word_ids as number[])
                : qr.source_word_id
                  ? [qr.source_word_id]
                  : [],
              passageTitle: qr.passage_title ?? null,
              passageText: qr.passage_text ?? null,
              wordId: qr.source_word_id ?? null,
            },
            selectedIndex: qr.selected_index,
          });
          qsByExam.set(qr.exam_id, list);
        }

        const cloudExams: YdsExamArchiveRecord[] = (examRows ?? []).map((ex) => ({
          id: ex.id,
          createdAt: ex.created_at,
          sizeName: (ex.size_name === 'MEDIUM' || ex.size_name === 'FULL' ? ex.size_name : 'MINI') as YdsExamSizeKey,
          totalQuestions: ex.total_questions,
          correctCount: ex.correct_count,
          wrongCount: ex.wrong_count,
          blankCount: ex.blank_count,
          scorePercent: ex.score_percent,
          answers: qsByExam.get(ex.id) ?? [],
        }));

        const localProgress = opts?.baseProgress ?? progressRef.current;
        const localState = opts?.baseState ?? studyStateRef.current;
        const localUserWords = opts?.baseUserWords ?? userWordsRef.current;
        const localStudies = opts?.baseUserStudies ?? userStudiesRef.current;
        const localExams = opts?.baseExams ?? ydsExamsRef.current;

        const cloudProgWordIds = new Set<number>();
        const mergedProgress: Record<number, WordProgress> = { ...localProgress };
        for (const r of progRows ?? []) {
          const wordId = mapByCloud.get(r.card_id);
          if (wordId === undefined) continue;
          cloudProgWordIds.add(wordId);
          const cloudItem: WordProgress = {
            wordId,
            groupIndex: r.group_index ?? -1,
            position: r.position ?? 0,
            studied: Boolean(r.studied),
            inReviewList: Boolean(r.in_review_list),
            isFavorite: Boolean(r.is_favorite),
            isStuck: Boolean(r.is_stuck),
            timesCorrect: r.times_correct ?? 0,
            timesWrong: r.times_wrong ?? 0,
            srsState: r.srs_state ?? 'new',
            easeFactor: Number(r.ease_factor ?? 2.5),
            intervalDays: r.interval_days ?? 0,
            repetitions: r.repetitions ?? 0,
            lapses: r.lapses ?? 0,
            nextReviewAt: r.next_review_at ?? null,
            lastReviewedAt: r.last_reviewed_at ?? null,
          };
          mergedProgress[wordId] = mergeProgressItem(localProgress[wordId], cloudItem);
        }

        const localOnlyToPush: WordProgress[] = [];
        for (const lp of Object.values(localProgress)) {
          if (
            !cloudProgWordIds.has(lp.wordId) &&
            (lp.studied || lp.isFavorite || lp.isStuck || lp.inReviewList || lp.timesCorrect > 0 || lp.timesWrong > 0)
          ) {
            localOnlyToPush.push(lp);
          }
        }

        let mergedState = { ...localState };
        if (stRow) {
          const validSize = [10, 15, 20, 25, 30].includes(stRow.study_size)
            ? (stRow.study_size as 10 | 15 | 20 | 25 | 30)
            : localState.studySize;
          mergedState = {
            ...mergedState,
            nextGroup: Math.max(stRow.next_group ?? 0, localState.nextGroup),
            studiesSinceReview: stRow.studies_since_review ?? localState.studiesSinceReview,
            pendingGroups: Array.isArray(stRow.pending_groups) ? stRow.pending_groups : localState.pendingGroups,
            completedStudies: Math.max(stRow.completed_studies ?? 0, localState.completedStudies),
            totalAnswered: Math.max(stRow.total_answered ?? 0, localState.totalAnswered),
            totalCorrect: Math.max(stRow.total_correct ?? 0, localState.totalCorrect),
            lastDailyReview: stRow.last_daily_review ?? localState.lastDailyReview,
            studySize: validSize,
            groupCount: Math.ceil(systemWords.length / validSize),
          };
        }

        if (runId !== syncRunIdRef.current) return;

        const nextUserWords = cloudUserWords.length > 0 ? cloudUserWords : localUserWords;
        const nextStudies = cloudStudies.length > 0 ? cloudStudies : localStudies;
        const nextExams = cloudExams.length > 0 ? cloudExams : localExams;

        setProgressMap(mergedProgress);
        setStudyState(mergedState);
        setUserWords(nextUserWords);
        setUserStudies(nextStudies);
        setYdsExams(nextExams);
        setLastSyncedAt(new Date().toISOString());
        lastAutoSyncMsRef.current = Date.now();

        void persistLocal(mergedProgress, mergedState, nextUserWords, nextExams, nextStudies);

        if (localOnlyToPush.length > 0) {
          const rows = localOnlyToPush
            .map((p) => {
              const cardId = mapByWord.get(p.wordId);
              if (cardId === undefined) return null;
              return {
                user_id: userId,
                card_id: cardId,
                group_index: p.groupIndex,
                position: p.position,
                studied: p.studied,
                in_review_list: p.inReviewList,
                is_favorite: p.isFavorite,
                is_stuck: p.isStuck,
                times_correct: p.timesCorrect,
                times_wrong: p.timesWrong,
                srs_state: p.srsState,
                ease_factor: p.easeFactor,
                interval_days: p.intervalDays,
                repetitions: p.repetitions,
                lapses: p.lapses,
                next_review_at: p.nextReviewAt,
                last_reviewed_at: p.lastReviewedAt,
              };
            })
            .filter((r): r is NonNullable<typeof r> => r !== null);
          if (rows.length > 0) {
            void supabase.from('user_progress').upsert(rows, { onConflict: 'user_id,card_id' });
          }
        }
      } catch {
        // Ağ hatası veya zaman aşımında yerel verilerle sorunsuz devam et
      } finally {
        if (runId === syncRunIdRef.current) {
          setSyncing(false);
        }
      }
    },
    [isConfigured, userId, systemWords.length, persistLocal],
  );

  const refreshFromCloud = useCallback(
    async (opts?: { silent?: boolean }) => {
      await syncFromCloud({ silent: opts?.silent });
    },
    [syncFromCloud],
  );

  // İlk yükleme: yerel önbellekten anında aç, Supabase bağlıysa tek paralel turda otomatik eşitle
  useEffect(() => {
    let active = true;
    const key = storageKeyFor(userId);

    async function hydrate() {
      let loadedProgress: Record<number, WordProgress> = {};
      let loadedState = defaultStudyState();
      let loadedUserWords: WordItem[] = [];
      let loadedUserStudies: UserStudyDeck[] = [];
      let loadedExams: YdsExamArchiveRecord[] = [];

      try {
        const raw = await AsyncStorage.getItem(key);
        if (raw) {
          const parsed = JSON.parse(raw) as Partial<PersistedSnapshot>;
          if (parsed.progress) {
            for (const [k, v] of Object.entries(parsed.progress)) {
              const id = Number(k);
              if (Number.isFinite(id)) loadedProgress[id] = v;
            }
          }
          if (parsed.state) {
            loadedState = { ...defaultStudyState(), ...parsed.state };
          }
          if (Array.isArray(parsed.userWords)) loadedUserWords = parsed.userWords;
          if (Array.isArray(parsed.userStudies)) loadedUserStudies = parsed.userStudies;
          if (Array.isArray(parsed.ydsExams)) loadedExams = parsed.ydsExams;
        }
      } catch {
        // Bozuk yerel önbellek varsa varsayılanlarla devam et
      }

      if (!active) return;
      const totalGroups = Math.ceil(systemWords.length / loadedState.studySize);
      loadedState = { ...loadedState, groupCount: totalGroups };

      const today = todayIsoDate();
      const studiedAny = Object.values(loadedProgress).some((p) => p.studied);
      if (!studiedAny && loadedState.lastDailyReview !== today) {
        loadedState = { ...loadedState, lastDailyReview: today };
      }

      setProgressMap(loadedProgress);
      setStudyState(loadedState);
      setUserWords(loadedUserWords);
      setUserStudies(loadedUserStudies);
      setYdsExams(loadedExams);
      setReady(true);

      if (isConfigured && userId) {
        void syncFromCloud({
          baseProgress: loadedProgress,
          baseState: loadedState,
          baseUserWords: loadedUserWords,
          baseUserStudies: loadedUserStudies,
          baseExams: loadedExams,
        });
      } else {
        setSyncing(false);
      }
    }

    void hydrate();
    return () => {
      active = false;
      syncRunIdRef.current += 1;
      setSyncing(false);
    };
  }, [userId, isConfigured, systemWords.length, syncFromCloud]);

  // Sekmeye dönüldüğünde veya internet bağlantısı geri geldiğinde otomatik sessiz eşitleme
  useEffect(() => {
    if (!isConfigured || !userId || typeof window === 'undefined') return;
    const maybeAutoSync = () => {
      if (typeof document !== 'undefined' && document.visibilityState === 'hidden') return;
      if (Date.now() - lastAutoSyncMsRef.current < 15_000) return;
      void syncFromCloud({ silent: true });
    };
    const onVisibility = () => maybeAutoSync();
    const onOnline = () => {
      lastAutoSyncMsRef.current = 0;
      maybeAutoSync();
    };
    if (typeof document !== 'undefined') {
      document.addEventListener('visibilitychange', onVisibility);
    }
    window.addEventListener('online', onOnline);
    return () => {
      if (typeof document !== 'undefined') {
        document.removeEventListener('visibilitychange', onVisibility);
      }
      window.removeEventListener('online', onOnline);
    };
  }, [isConfigured, userId, syncFromCloud]);

  const syncProgressToCloud = useCallback(
    async (items: WordProgress[]) => {
      const supabase = getSupabaseClient();
      if (!supabase || !isConfigured || !user || items.length === 0) return;
      const rows = items
        .map((p) => {
          const cardId = cloudCardIdByWordId.current.get(p.wordId);
          if (cardId === undefined) return null;
          return {
            user_id: user.id,
            card_id: cardId,
            group_index: p.groupIndex,
            position: p.position,
            studied: p.studied,
            in_review_list: p.inReviewList,
            is_favorite: p.isFavorite,
            is_stuck: p.isStuck,
            times_correct: p.timesCorrect,
            times_wrong: p.timesWrong,
            srs_state: p.srsState,
            ease_factor: p.easeFactor,
            interval_days: p.intervalDays,
            repetitions: p.repetitions,
            lapses: p.lapses,
            next_review_at: p.nextReviewAt,
            last_reviewed_at: p.lastReviewedAt,
          };
        })
        .filter((r): r is NonNullable<typeof r> => r !== null);

      if (rows.length > 0) {
        await supabase.from('user_progress').upsert(rows, { onConflict: 'user_id,card_id' });
      }
    },
    [isConfigured, user],
  );

  const syncStateToCloud = useCallback(
    async (nextState: StudyProgressState) => {
      const supabase = getSupabaseClient();
      if (!supabase || !isConfigured || !user) return;
      await supabase.from('user_state').upsert(
        {
          user_id: user.id,
          next_group: nextState.nextGroup,
          studies_since_review: nextState.studiesSinceReview,
          pending_groups: nextState.pendingGroups,
          completed_studies: nextState.completedStudies,
          total_answered: nextState.totalAnswered,
          total_correct: nextState.totalCorrect,
          group_count: nextState.groupCount,
          last_daily_review: nextState.lastDailyReview,
          study_size: nextState.studySize,
        },
        { onConflict: 'user_id' },
      );
    },
    [isConfigured, user],
  );

  const allWords = useMemo<WordWithProgress[]>(() => {
    const combined = [...systemWords, ...userWords];
    return combined.map((w) => ({
      ...w,
      progress: progressMap[w.id] ?? defaultWordProgress(w.id),
    }));
  }, [systemWords, userWords, progressMap]);

  const wordById = useMemo(() => {
    const map = new Map<number, WordWithProgress>();
    for (const w of allWords) map.set(w.id, w);
    return map;
  }, [allWords]);

  const studiedWords = useMemo(() => allWords.filter((w) => w.progress.studied), [allWords]);
  const reviewListWords = useMemo(() => allWords.filter((w) => w.progress.inReviewList), [allWords]);
  const favoriteWords = useMemo(() => allWords.filter((w) => w.progress.isFavorite), [allWords]);
  const stuckWords = useMemo(() => allWords.filter((w) => w.progress.isStuck), [allWords]);
  const dueSrsWords = useMemo(() => {
    const now = new Date();
    return allWords
      .filter((w) => isSrsDue(w.progress, now))
      .sort((a, b) => {
        const ta = a.progress.nextReviewAt ? new Date(a.progress.nextReviewAt).getTime() : 0;
        const tb = b.progress.nextReviewAt ? new Date(b.progress.nextReviewAt).getTime() : 0;
        return ta - tb;
      });
  }, [allWords]);

  const today = todayIsoDate();
  const gate = useMemo(
    () => computeGate(studyState, studiedWords.length, today, false),
    [studyState, studiedWords.length, today],
  );
  const typeGate = useMemo(
    () => computeGate(studyState, studiedWords.length, today, true),
    [studyState, studiedWords.length, today],
  );
  const gateMessage = useMemo(() => gateReason(gate), [gate]);

  const stats = useMemo<AppStats>(() => {
    const studiedCount = studiedWords.length;
    const learnedCount = studiedWords.filter((w) => !w.progress.inReviewList).length;
    const masteredCount = allWords.filter((w) => w.progress.srsState === 'mastered').length;
    const accuracyPercent =
      studyState.totalAnswered === 0
        ? 0
        : Math.round((studyState.totalCorrect * 100) / studyState.totalAnswered);

    return {
      totalWords: allWords.length,
      studiedCount,
      learnedCount,
      dueSrsCount: dueSrsWords.length,
      masteredCount,
      reviewListCount: reviewListWords.length,
      favoriteCount: favoriteWords.length,
      stuckCount: stuckWords.length,
      completedStudies: studyState.completedStudies,
      totalAnswered: studyState.totalAnswered,
      totalCorrect: studyState.totalCorrect,
      accuracyPercent,
    };
  }, [
    allWords,
    studiedWords,
    dueSrsWords.length,
    reviewListWords.length,
    favoriteWords.length,
    stuckWords.length,
    studyState,
  ]);

  const ydsUsageMap = useMemo(() => {
    const map = new Map<string, { examIds: Set<number>; lastAskedAt: number }>();
    for (const exam of ydsExams) {
      const ts = new Date(exam.createdAt).getTime();
      for (const ans of exam.answers) {
        const gid = ans.question.bankGroupId;
        const entry = map.get(gid) ?? { examIds: new Set<number>(), lastAskedAt: 0 };
        entry.examIds.add(exam.id);
        entry.lastAskedAt = Math.max(entry.lastAskedAt, ts);
        map.set(gid, entry);
      }
    }
    const out = new Map<string, YdsItemUsage>();
    for (const [bankGroupId, v] of map.entries()) {
      out.set(bankGroupId, {
        bankGroupId,
        seenCount: v.examIds.size,
        lastAskedAt: v.lastAskedAt,
      });
    }
    return out;
  }, [ydsExams]);

  const getYdsAvailability = useCallback(
    (size: YdsExamSizeKey) => ydsGenerator.availability(size, ydsUsageMap),
    [ydsGenerator, ydsUsageMap],
  );

  const getYdsExamById = useCallback(
    (examId: number) => ydsExams.find((e) => e.id === examId),
    [ydsExams],
  );

  const completedGroups = useMemo<CompletedGroupSummary[]>(() => {
    const counts = new Map<number, number>();
    for (const w of allWords) {
      if (!w.isUser && w.progress.studied && w.progress.groupIndex >= 0) {
        counts.set(w.progress.groupIndex, (counts.get(w.progress.groupIndex) ?? 0) + 1);
      }
    }
    return Array.from(counts.entries())
      .map(([groupIndex, wordCount]) => ({ groupIndex, wordCount }))
      .sort((a, b) => b.groupIndex - a.groupIndex);
  }, [allWords]);

  const getWordById = useCallback((id: number) => wordById.get(id), [wordById]);

  const getNextStudyGroupWords = useCallback(() => {
    const open = sortByFrequency(allWords.filter((w) => !w.isUser && !w.progress.studied));
    return open.slice(0, studyState.studySize).map((w) => wordById.get(w.id)!);
  }, [allWords, studyState.studySize, wordById]);

  const getNextTypeStudyWords = useCallback(
    (pos: Exclude<PartOfSpeech, ''>) => {
      const open = sortByFrequency(
        allWords.filter((w) => !w.isUser && !w.progress.studied && w.partOfSpeech === pos),
      );
      return open.slice(0, studyState.studySize).map((w) => wordById.get(w.id)!);
    },
    [allWords, studyState.studySize, wordById],
  );

  const getNextUserStudyWords = useCallback(
    (studyId: number) => {
      const deck = userStudies.find((d) => d.id === studyId);
      if (!deck) return [];
      const doneSet = new Set(deck.doneWordIds);
      return deck.wordIds
        .filter((id) => !doneSet.has(id))
        .slice(0, studyState.studySize)
        .map((id) => wordById.get(id))
        .filter((w): w is WordWithProgress => Boolean(w));
    },
    [userStudies, studyState.studySize, wordById],
  );

  const getStudyRetakeWords = useCallback(
    ({ groupIndex, studyId }: { groupIndex?: number; studyId?: number }) => {
      if (typeof groupIndex === 'number' && groupIndex >= 0) {
        return allWords
          .filter((w) => !w.isUser && w.progress.studied && w.progress.groupIndex === groupIndex)
          .sort((a, b) => a.progress.position - b.progress.position);
      }
      if (typeof studyId === 'number' && studyId > 0) {
        const deck = userStudies.find((d) => d.id === studyId);
        if (!deck) return [];
        const ids = deck.doneWordIds.length > 0 ? deck.doneWordIds : deck.wordIds;
        return ids
          .map((id) => wordById.get(id))
          .filter((w): w is WordWithProgress => Boolean(w));
      }
      return [];
    },
    [allWords, userStudies, wordById],
  );

  const createUserStudy = useCallback(
    async (name: string, wordIds: number[]): Promise<UserStudyDeck | null> => {
      const uniqueIds = Array.from(new Set(wordIds));
      if (uniqueIds.length === 0) return null;
      const cleanName = name.trim() || 'Benim Çalışmam';
      const createdAt = new Date().toISOString();
      let id = Date.now();
      let cloudDeckId: number | undefined;

      const supabase = getSupabaseClient();
      if (supabase && isConfigured && user) {
        const { data: created } = await supabase
          .from('decks')
          .insert({
            user_id: user.id,
            name: cleanName,
            description: 'Benim Çalışmam özel destesi',
            deck_type: 'custom',
            is_system: false,
          })
          .select('id')
          .single();

        if (created) {
          id = created.id;
          cloudDeckId = created.id;
          const cardLinks = uniqueIds
            .map((wid, pos) => {
              const cid = cloudCardIdByWordId.current.get(wid);
              return cid !== undefined
                ? { deck_id: created.id, card_id: cid, user_id: user.id, position: pos, done: false }
                : null;
            })
            .filter((x): x is NonNullable<typeof x> => x !== null);
          if (cardLinks.length > 0) {
            await supabase.from('deck_cards').upsert(cardLinks, { onConflict: 'deck_id,card_id' });
          }
        }
      }

      const deck: UserStudyDeck = {
        id,
        cloudDeckId,
        name: cleanName,
        createdAt,
        wordIds: uniqueIds,
        doneWordIds: [],
      };
      const nextStudies = [deck, ...userStudies];
      setUserStudies(nextStudies);
      await persistLocal(progressMap, studyState, userWords, ydsExams, nextStudies);
      return deck;
    },
    [isConfigured, user, userStudies, persistLocal, progressMap, studyState, userWords, ydsExams],
  );

  const deleteUserStudy = useCallback(
    async (studyId: number) => {
      const target = userStudies.find((d) => d.id === studyId);
      const nextStudies = userStudies.filter((d) => d.id !== studyId);
      setUserStudies(nextStudies);
      await persistLocal(progressMap, studyState, userWords, ydsExams, nextStudies);

      const supabase = getSupabaseClient();
      if (supabase && isConfigured && user && target?.cloudDeckId) {
        await supabase.from('decks').delete().eq('id', target.cloudDeckId).eq('user_id', user.id);
      }
    },
    [userStudies, persistLocal, progressMap, studyState, userWords, ydsExams, isConfigured, user],
  );

  const getOpenCountByType = useCallback(
    (pos: Exclude<PartOfSpeech, ''>) =>
      allWords.filter((w) => !w.isUser && !w.progress.studied && w.partOfSpeech === pos).length,
    [allWords],
  );

  const getMandatoryReviewWords = useCallback(() => {
    const ids = new Set<number>(studyState.pendingUserWords);
    const pendingSet = new Set(studyState.pendingGroups);
    for (const w of allWords) {
      if (pendingSet.has(w.progress.groupIndex)) ids.add(w.id);
    }
    return Array.from(ids)
      .map((id) => wordById.get(id))
      .filter((w): w is WordWithProgress => Boolean(w));
  }, [allWords, studyState.pendingGroups, studyState.pendingUserWords, wordById]);

  const getDailyReviewWords = useCallback(() => {
    const ids = dailyReviewWordIds(
      studiedWords.map((w) => w.id),
      new Set(studyState.recentExamWords),
    );
    return ids.map((id) => wordById.get(id)).filter((w): w is WordWithProgress => Boolean(w));
  }, [studiedWords, studyState.recentExamWords, wordById]);

  const getGeneralReviewWords = useCallback(
    (limit: number) => {
      const ids = generalReviewOrder(
        studiedWords.map((w) => w.id),
        new Set(reviewListWords.map((w) => w.id)),
        limit,
        new Set(studyState.recentExamWords),
      );
      return ids.map((id) => wordById.get(id)).filter((w): w is WordWithProgress => Boolean(w));
    },
    [studiedWords, reviewListWords, studyState.recentExamWords, wordById],
  );

  const completeQuizSession = useCallback(
    async ({
      kind,
      wordIds,
      answers,
      userStudyId,
    }: {
      kind: QuizKind;
      wordIds: number[];
      answers: Answer[];
      userStudyId?: number;
    }) => {
      const now = new Date();
      const todayStr = todayIsoDate(now);
      const nextProgress = { ...progressMap };
      const touched: WordProgress[] = [];

      const currentReviewIds = new Set(
        Object.values(progressMap)
          .filter((p) => p.inReviewList)
          .map((p) => p.wordId),
      );
      const isStudy = kind === 'STUDY' || kind === 'TYPE_STUDY' || kind === 'USER_STUDY';
      const updatedReviewIds = isStudy
        ? reviewListAfterStudy(currentReviewIds, answers)
        : reviewListAfterReview(currentReviewIds, answers);

      // Kelime başına doğru/yanlış sayısını hesapla ve SM-2 SRS güncelle
      const statsByWord = new Map<number, { ok: number; fail: number }>();
      for (const ans of answers) {
        const s = statsByWord.get(ans.wordId) ?? { ok: 0, fail: 0 };
        if (ans.correct) s.ok++;
        else s.fail++;
        statsByWord.set(ans.wordId, s);
      }

      const assignedGroup = kind === 'STUDY' ? studyState.nextGroup : -1;

      for (let i = 0; i < wordIds.length; i++) {
        const wid = wordIds[i];
        const prev = nextProgress[wid] ?? defaultWordProgress(wid);
        const ws = statsByWord.get(wid) ?? { ok: 0, fail: 0 };
        const rating: SrsRating = ws.fail > 0 ? 'again' : ws.ok >= 3 ? 'good' : 'good';
        const srsUpdate = calculateNextSrs(prev, rating, now);

        const updated: WordProgress = {
          ...prev,
          ...srsUpdate,
          groupIndex: kind === 'STUDY' ? assignedGroup : prev.groupIndex,
          position: kind === 'STUDY' ? i : prev.position,
          studied: isStudy ? true : prev.studied,
          inReviewList: updatedReviewIds.has(wid),
          timesCorrect: prev.timesCorrect + ws.ok,
          timesWrong: prev.timesWrong + ws.fail,
        };
        nextProgress[wid] = updated;
        touched.push(updated);
      }

      const correctCount = answers.filter((a) => a.correct).length;
      const wrongCount = answers.length - correctCount;
      let nextState: StudyProgressState = {
        ...studyState,
        totalAnswered: studyState.totalAnswered + answers.length,
        totalCorrect: studyState.totalCorrect + correctCount,
      };

      let nextStudies = userStudies;
      if (kind === 'STUDY') {
        nextState = {
          ...nextState,
          nextGroup: studyState.nextGroup + 1,
          studiesSinceReview: studyState.studiesSinceReview + 1,
          pendingGroups: [...studyState.pendingGroups, studyState.nextGroup],
          completedStudies: studyState.completedStudies + 1,
          lastDailyReview: studyState.lastDailyReview ?? todayStr,
        };
      } else if (kind === 'TYPE_STUDY' || kind === 'USER_STUDY') {
        nextState = {
          ...nextState,
          studiesSinceReview: studyState.studiesSinceReview + 1,
          pendingUserWords: Array.from(new Set([...studyState.pendingUserWords, ...wordIds])),
          completedStudies: studyState.completedStudies + 1,
          lastDailyReview: studyState.lastDailyReview ?? todayStr,
        };
        if (kind === 'USER_STUDY' && userStudyId !== undefined) {
          nextStudies = userStudies.map((d) =>
            d.id === userStudyId
              ? { ...d, doneWordIds: Array.from(new Set([...d.doneWordIds, ...wordIds])) }
              : d,
          );
          setUserStudies(nextStudies);
          const targetDeck = userStudies.find((d) => d.id === userStudyId);
          const sb = getSupabaseClient();
          if (sb && isConfigured && user && targetDeck?.cloudDeckId) {
            const doneCardIds = wordIds
              .map((wid) => cloudCardIdByWordId.current.get(wid))
              .filter((cid): cid is number => cid !== undefined);
            if (doneCardIds.length > 0) {
              await sb
                .from('deck_cards')
                .update({ done: true })
                .eq('deck_id', targetDeck.cloudDeckId)
                .eq('user_id', user.id)
                .in('card_id', doneCardIds);
            }
          }
        }
      } else if (kind === 'STUDY_RETAKE') {
        // Kilit ve grup sayaçlarını bozmaz (Android STUDY_RETAKE kuralı)
      } else if (kind === 'MANDATORY_REVIEW') {
        nextState = {
          ...nextState,
          studiesSinceReview: 0,
          pendingGroups: [],
          pendingUserWords: [],
        };
      } else if (kind === 'DAILY_REVIEW') {
        nextState = {
          ...nextState,
          lastDailyReview: todayStr,
          recentExamWords: nextRecentExamWords(
            new Set(studyState.recentExamWords),
            wordIds,
            studiedWords.map((w) => w.id),
          ),
        };
      } else if (kind === 'GENERAL_REVIEW' || kind === 'TYPING_EXAM') {
        nextState = {
          ...nextState,
          recentExamWords: nextRecentExamWords(
            new Set(studyState.recentExamWords),
            wordIds,
            studiedWords.map((w) => w.id),
          ),
        };
      }

      setProgressMap(nextProgress);
      setStudyState(nextState);
      await persistLocal(nextProgress, nextState, userWords, ydsExams, nextStudies);

      // Buluta kaydetme işlemi arka planda anında çalışır (arayüzü bekletmez)
      void (async () => {
        try {
          await Promise.all([syncProgressToCloud(touched), syncStateToCloud(nextState)]);
          const supabase = getSupabaseClient();
          if (supabase && isConfigured && user) {
            const wrongCardIds = Array.from(
              new Set(
                answers
                  .filter((a) => !a.correct)
                  .map((a) => cloudCardIdByWordId.current.get(a.wordId))
                  .filter((id): id is number => id !== undefined),
              ),
            );
            await supabase.from('quiz_results').insert({
              user_id: user.id,
              kind,
              correct: correctCount,
              wrong: wrongCount,
              wrong_card_ids: wrongCardIds,
            });
            setLastSyncedAt(new Date().toISOString());
          }
        } catch {
          // Çevrimdışıysa bir sonraki otomatik eşitlemede gönderilir
        }
      })();
    },
    [
      progressMap,
      studyState,
      studiedWords,
      userWords,
      userStudies,
      ydsExams,
      persistLocal,
      syncProgressToCloud,
      syncStateToCloud,
      isConfigured,
      user,
    ],
  );

  const rateSrsCard = useCallback(
    async (wordId: number, rating: SrsRating) => {
      const prev = progressMap[wordId] ?? defaultWordProgress(wordId);
      const srsUpdate = calculateNextSrs(prev, rating, new Date());
      const updated: WordProgress = { ...prev, ...srsUpdate };
      const nextProgress = { ...progressMap, [wordId]: updated };
      const nextState: StudyProgressState = {
        ...studyState,
        totalAnswered: studyState.totalAnswered + 1,
        totalCorrect: studyState.totalCorrect + (rating === 'again' ? 0 : 1),
      };
      setProgressMap(nextProgress);
      setStudyState(nextState);
      await persistLocal(nextProgress, nextState, userWords, ydsExams);
      void Promise.all([syncProgressToCloud([updated]), syncStateToCloud(nextState)])
        .then(() => setLastSyncedAt(new Date().toISOString()))
        .catch(() => {});
    },
    [progressMap, studyState, userWords, ydsExams, persistLocal, syncProgressToCloud, syncStateToCloud],
  );

  const toggleFlag = useCallback(
    async (wordId: number, field: 'isFavorite' | 'isStuck') => {
      const prev = progressMap[wordId] ?? defaultWordProgress(wordId);
      const updated: WordProgress = { ...prev, [field]: !prev[field] };
      const nextProgress = { ...progressMap, [wordId]: updated };
      setProgressMap(nextProgress);
      await persistLocal(nextProgress, studyState, userWords, ydsExams);
      void syncProgressToCloud([updated])
        .then(() => setLastSyncedAt(new Date().toISOString()))
        .catch(() => {});
    },
    [progressMap, studyState, userWords, ydsExams, persistLocal, syncProgressToCloud],
  );

  const toggleFavorite = useCallback((id: number) => toggleFlag(id, 'isFavorite'), [toggleFlag]);
  const toggleStuck = useCallback((id: number) => toggleFlag(id, 'isStuck'), [toggleFlag]);

  const setStudySize = useCallback(
    async (size: 10 | 15 | 20 | 25 | 30) => {
      const nextState: StudyProgressState = {
        ...studyState,
        studySize: size,
        groupCount: Math.ceil(systemWords.length / size),
      };
      setStudyState(nextState);
      await persistLocal(progressMap, nextState, userWords, ydsExams);
      void syncStateToCloud(nextState)
        .then(() => setLastSyncedAt(new Date().toISOString()))
        .catch(() => {});
    },
    [studyState, systemWords.length, progressMap, userWords, ydsExams, persistLocal, syncStateToCloud],
  );

  const addUserWord = useCallback(
    async (input: {
      word: string;
      turkish: string;
      exampleEn?: string;
      exampleTr?: string;
      partOfSpeech?: PartOfSpeech;
    }): Promise<{ ok: boolean; error?: string }> => {
      const cleanWord = input.word.trim();
      const cleanTr = input.turkish.trim();
      if (!cleanWord || !cleanTr) {
        return { ok: false, error: 'İngilizce kelime ve Türkçe anlam zorunludur.' };
      }
      const norm = normalizeWord(cleanWord);
      const duplicate = allWords.find((w) => normalizeWord(w.word) === norm);
      if (duplicate) {
        return { ok: false, error: `"${duplicate.word}" zaten kelime havuzunda mevcut.` };
      }

      const maxUserId = userWords.reduce((m, w) => Math.max(m, w.id), 999_999);
      const nextId = maxUserId + 1;
      const newItem: WordItem = {
        id: nextId,
        word: cleanWord,
        turkish: cleanTr,
        pronunciation: '',
        partOfSpeech: input.partOfSpeech ?? '',
        frequencyRank: 0,
        exampleEn: input.exampleEn?.trim() ?? '',
        exampleTr: input.exampleTr?.trim() ?? '',
        answerForm: cleanWord,
        exampleGlosses: [],
        grammarNote: '',
        usageFunction: '',
        usageReason: '',
        emoji: '📝',
        isUser: true,
      };

      const supabase = getSupabaseClient();
      if (supabase && isConfigured && user) {
        const { data, error } = await supabase
          .from('cards')
          .insert({
            user_id: user.id,
            source_word_id: nextId,
            is_system: false,
            word: newItem.word,
            word_normalized: norm,
            turkish: newItem.turkish,
            part_of_speech: newItem.partOfSpeech,
            example_en: newItem.exampleEn,
            example_tr: newItem.exampleTr,
            answer_form: newItem.answerForm,
            emoji: newItem.emoji,
          })
          .select('id')
          .single();

        if (error) {
          return { ok: false, error: `Buluta kaydedilemedi: ${error.message}` };
        }
        if (data) {
          newItem.cardDbId = data.id;
          cloudCardIdByWordId.current.set(nextId, data.id);
          wordIdByCloudCardId.current.set(data.id, nextId);
        }
      }

      const nextUserWords = [newItem, ...userWords];
      setUserWords(nextUserWords);
      await persistLocal(progressMap, studyState, nextUserWords, ydsExams);
      return { ok: true };
    },
    [allWords, userWords, isConfigured, user, progressMap, studyState, ydsExams, persistLocal],
  );

  const saveYdsExamResult = useCallback(
    async (sizeName: YdsExamSizeKey, answers: YdsAnswer[]): Promise<YdsExamArchiveRecord> => {
      const correctCount = answers.filter((a) => a.selectedIndex === a.question.correctIndex).length;
      const blankCount = answers.filter((a) => a.selectedIndex === -1).length;
      const wrongCount = answers.length - correctCount - blankCount;
      const pct = scorePercent(correctCount, answers.length);
      const createdAt = new Date().toISOString();

      let examId = Date.now();
      const supabase = getSupabaseClient();
      if (supabase && isConfigured && user) {
        const { data: examRow } = await supabase
          .from('yds_exams')
          .insert({
            user_id: user.id,
            size_name: sizeName,
            total_questions: answers.length,
            correct_count: correctCount,
            wrong_count: wrongCount,
            blank_count: blankCount,
            score_percent: pct,
          })
          .select('id')
          .single();

        if (examRow) {
          examId = examRow.id;
          await supabase.from('yds_exam_questions').insert(
            answers.map((a, idx) => ({
              exam_id: examRow.id,
              position: idx,
              user_id: user.id,
              item_id: a.question.id,
              bank_group_id: a.question.bankGroupId,
              section: a.question.section,
              prompt: a.question.prompt,
              options: a.question.options,
              correct_index: a.question.correctIndex,
              selected_index: a.selectedIndex,
              explanation: a.question.explanation,
              passage_title: a.question.passageTitle,
              passage_text: a.question.passageText,
              source_word_id: a.question.wordId,
              asked_at: createdAt,
              metadata: {
                sentence_tr: a.question.sentenceTr ?? '',
                tips: a.question.tips ?? '',
                grammar_topic_ids: a.question.grammarTopicIds ?? [],
                word_ids: a.question.wordIds ?? (a.question.wordId ? [a.question.wordId] : []),
              },
            })),
          );
        }
      }

      const record: YdsExamArchiveRecord = {
        id: examId,
        createdAt,
        sizeName,
        totalQuestions: answers.length,
        correctCount,
        wrongCount,
        blankCount,
        scorePercent: pct,
        answers,
      };
      const nextExams = [record, ...ydsExams];
      setYdsExams(nextExams);
      await persistLocal(progressMap, studyState, userWords, nextExams);
      return record;
    },
    [ydsExams, isConfigured, user, progressMap, studyState, userWords, persistLocal],
  );

  const resetAllProgress = useCallback(async () => {
    const freshState: StudyProgressState = {
      ...defaultStudyState(),
      groupCount: Math.ceil(systemWords.length / 10),
      lastDailyReview: todayIsoDate(),
    };
    setProgressMap({});
    setStudyState(freshState);
    setYdsExams([]);
    await persistLocal({}, freshState, userWords, []);

    const supabase = getSupabaseClient();
    if (supabase && isConfigured && user) {
      await Promise.all([
        supabase.from('user_progress').delete().eq('user_id', user.id),
        supabase.from('quiz_results').delete().eq('user_id', user.id),
        supabase.from('yds_exams').delete().eq('user_id', user.id),
        syncStateToCloud(freshState),
      ]);
    }
  }, [systemWords.length, userWords, persistLocal, isConfigured, user, syncStateToCloud]);

  const exportBackupJsonForAndroid = useCallback((): string => {
    const exportedWords = allWords
      .filter(
        (w) =>
          w.isUser ||
          w.progress.studied ||
          w.progress.inReviewList ||
          w.progress.isFavorite ||
          w.progress.isStuck ||
          w.progress.timesCorrect > 0 ||
          w.progress.timesWrong > 0,
      )
      .map((w) => ({
        id: w.id,
        word: w.word,
        turkish: w.turkish,
        pronunciation: w.pronunciation,
        exampleEn: w.exampleEn,
        exampleTr: w.exampleTr,
        answerForm: w.answerForm,
        exampleGlosses: w.exampleGlosses.map(([en, tr]) => `${en}=${tr}`).join('\n'),
        grammarNote: w.grammarNote,
        partOfSpeech: w.partOfSpeech,
        frequencyRank: w.frequencyRank,
        usageFunction: w.usageFunction,
        usageReason: w.usageReason,
        emoji: w.emoji,
        groupIndex: w.progress.groupIndex,
        position: w.progress.position,
        studied: w.progress.studied,
        inReviewList: w.progress.inReviewList,
        isFavorite: w.progress.isFavorite,
        isStuck: w.progress.isStuck,
        isUser: w.isUser,
        timesCorrect: w.progress.timesCorrect,
        timesWrong: w.progress.timesWrong,
      }));

    const exportedStudies = userStudies.map((d) => ({
      id: d.id,
      name: d.name,
      createdAt: new Date(d.createdAt).getTime(),
    }));
    const exportedStudyWords = userStudies.flatMap((d) => {
      const doneSet = new Set(d.doneWordIds);
      return d.wordIds.map((wid, pos) => ({
        studyId: d.id,
        wordId: wid,
        position: pos,
        done: doneSet.has(wid),
      }));
    });

    return JSON.stringify(
      {
        version: 1,
        exportedAt: new Date().toISOString(),
        words: exportedWords,
        app_state: {
          nextGroup: studyState.nextGroup,
          studiesSinceReview: studyState.studiesSinceReview,
          completedStudies: studyState.completedStudies,
          totalAnswered: studyState.totalAnswered,
          totalCorrect: studyState.totalCorrect,
          lastDailyReview: studyState.lastDailyReview,
          studySize: studyState.studySize,
        },
        user_studies: exportedStudies,
        user_study_words: exportedStudyWords,
      },
      null,
      2,
    );
  }, [allWords, userStudies, studyState]);

  const value = useMemo<AppDataContextValue>(
    () => ({
      ready,
      syncing,
      lastSyncedAt,
      refreshFromCloud,
      allWords,
      state: studyState,
      gate,
      typeGate,
      gateMessage,
      stats,
      dueSrsWords,
      reviewListWords,
      favoriteWords,
      stuckWords,
      studiedWords,
      ydsExams,
      ydsUsageMap,
      userStudies,
      completedGroups,
      getYdsAvailability,
      getYdsExamById,
      getWordById,
      getNextStudyGroupWords,
      getNextTypeStudyWords,
      getNextUserStudyWords,
      getStudyRetakeWords,
      getOpenCountByType,
      getMandatoryReviewWords,
      getDailyReviewWords,
      getGeneralReviewWords,
      createUserStudy,
      deleteUserStudy,
      completeQuizSession,
      rateSrsCard,
      toggleFavorite,
      toggleStuck,
      setStudySize,
      addUserWord,
      saveYdsExamResult,
      resetAllProgress,
      exportBackupJsonForAndroid,
    }),
    [
      ready,
      syncing,
      lastSyncedAt,
      refreshFromCloud,
      allWords,
      studyState,
      gate,
      typeGate,
      gateMessage,
      stats,
      dueSrsWords,
      reviewListWords,
      favoriteWords,
      stuckWords,
      studiedWords,
      ydsExams,
      ydsUsageMap,
      userStudies,
      completedGroups,
      getYdsAvailability,
      getYdsExamById,
      getWordById,
      getNextStudyGroupWords,
      getNextTypeStudyWords,
      getNextUserStudyWords,
      getStudyRetakeWords,
      getOpenCountByType,
      getMandatoryReviewWords,
      getDailyReviewWords,
      getGeneralReviewWords,
      createUserStudy,
      deleteUserStudy,
      completeQuizSession,
      rateSrsCard,
      toggleFavorite,
      toggleStuck,
      setStudySize,
      addUserWord,
      saveYdsExamResult,
      resetAllProgress,
      exportBackupJsonForAndroid,
    ],
  );

  return <AppDataContext.Provider value={value}>{children}</AppDataContext.Provider>;
}

export function useAppData(): AppDataContextValue {
  const ctx = useContext(AppDataContext);
  if (!ctx) throw new Error('useAppData yalnızca AppDataProvider içinde kullanılabilir.');
  return ctx;
}

export { WORD_TYPES };
