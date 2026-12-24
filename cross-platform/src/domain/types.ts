import type { PartOfSpeech, SrsState } from '@/types/database';

export interface WordTypeMeta {
  code: Exclude<PartOfSpeech, ''>;
  label: string;
  emoji: string;
}

export const WORD_TYPES: WordTypeMeta[] = [
  { code: 'noun', label: 'İsim', emoji: '🏷️' },
  { code: 'verb', label: 'Fiil', emoji: '⚡' },
  { code: 'adj', label: 'Sıfat', emoji: '🎨' },
  { code: 'adv', label: 'Zarf', emoji: '🧭' },
  { code: 'prep', label: 'Edat', emoji: '🔗' },
  { code: 'conj', label: 'Bağlaç', emoji: '🔀' },
  { code: 'phrasal', label: 'Deyim / Kalıp', emoji: '💬' },
];

export function wordTypeLabel(code: string): string {
  return WORD_TYPES.find((t) => t.code === code)?.label ?? '';
}

export interface WordItem {
  id: number;
  cardDbId?: number;
  word: string;
  turkish: string;
  pronunciation: string;
  partOfSpeech: PartOfSpeech;
  frequencyRank: number;
  exampleEn: string;
  exampleTr: string;
  answerForm: string;
  exampleGlosses: [string, string][];
  grammarNote: string;
  usageFunction: string;
  usageReason: string;
  synonyms?: string[];
  emoji: string | null;
  isUser: boolean;
}

export interface WordProgress {
  wordId: number;
  groupIndex: number;
  position: number;
  studied: boolean;
  inReviewList: boolean;
  isFavorite: boolean;
  isStuck: boolean;
  timesCorrect: number;
  timesWrong: number;
  srsState: SrsState;
  easeFactor: number;
  intervalDays: number;
  repetitions: number;
  lapses: number;
  nextReviewAt: string | null;
  lastReviewedAt: string | null;
}

export interface WordWithProgress extends WordItem {
  progress: WordProgress;
}

export interface StudyProgressState {
  nextGroup: number;
  studiesSinceReview: number;
  pendingGroups: number[];
  pendingUserWords: number[];
  completedStudies: number;
  totalAnswered: number;
  totalCorrect: number;
  groupCount: number;
  lastDailyReview: string | null;
  studySize: 10 | 15 | 20 | 25 | 30;
  recentExamWords: number[];
}

export type StudyGate = 'DAILY_REVIEW' | 'MANDATORY_REVIEW' | 'ALL_STUDIED' | 'OPEN';

export type QuestionType = 'EN_TO_TR' | 'TR_TO_EN' | 'FILL_BLANK' | 'TYPING' | 'LISTENING';

export interface Question {
  wordId: number;
  type: QuestionType;
  prompt: string;
  note: string | null;
  options: string[];
  correctIndex: number;
  accepted: string[];
}

export interface Answer {
  wordId: number;
  type: QuestionType;
  correct: boolean;
}

export type QuizKind =
  | 'STUDY'
  | 'MANDATORY_REVIEW'
  | 'REVIEW_LIST'
  | 'GENERAL_REVIEW'
  | 'DAILY_REVIEW'
  | 'STUCK_LIST'
  | 'FAVORITE_LIST'
  | 'TYPING_EXAM'
  | 'TYPE_STUDY'
  | 'USER_STUDY'
  | 'STUDY_RETAKE';

export interface UserStudyDeck {
  id: number;
  cloudDeckId?: number;
  name: string;
  createdAt: string;
  wordIds: number[];
  doneWordIds: number[];
}

export interface CompletedGroupSummary {
  groupIndex: number;
  wordCount: number;
}

export function defaultWordProgress(wordId: number): WordProgress {
  return {
    wordId,
    groupIndex: -1,
    position: 0,
    studied: false,
    inReviewList: false,
    isFavorite: false,
    isStuck: false,
    timesCorrect: 0,
    timesWrong: 0,
    srsState: 'new',
    easeFactor: 2.5,
    intervalDays: 0,
    repetitions: 0,
    lapses: 0,
    nextReviewAt: null,
    lastReviewedAt: null,
  };
}

export function defaultStudyState(): StudyProgressState {
  return {
    nextGroup: 0,
    studiesSinceReview: 0,
    pendingGroups: [],
    pendingUserWords: [],
    completedStudies: 0,
    totalAnswered: 0,
    totalCorrect: 0,
    groupCount: 0,
    lastDailyReview: null,
    studySize: 10,
    recentExamWords: [],
  };
}
