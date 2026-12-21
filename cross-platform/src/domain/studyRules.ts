import type { Answer, StudyGate, StudyProgressState } from '@/domain/types';

export const STUDIES_BEFORE_REVIEW = 3;
export const DAILY_REVIEW_SIZE = 10;
export const STUDY_SIZES: (10 | 15 | 20 | 25 | 30)[] = [10, 15, 20, 25, 30];

export function todayIsoDate(now: Date = new Date()): string {
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, '0');
  const d = String(now.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function dailyReviewRequired(
  today: string,
  lastDone: string | null,
  studiedCount: number,
): boolean {
  return studiedCount > 0 && lastDone !== today;
}

export function mandatoryReviewRequired(p: StudyProgressState): boolean {
  return p.studiesSinceReview >= STUDIES_BEFORE_REVIEW;
}

export function computeGate(
  p: StudyProgressState,
  studiedCount: number,
  today: string,
  isTypeOrUserStudy: boolean = false,
): StudyGate {
  if (dailyReviewRequired(today, p.lastDailyReview, studiedCount)) {
    return 'DAILY_REVIEW';
  }
  if (mandatoryReviewRequired(p)) {
    return 'MANDATORY_REVIEW';
  }
  if (!isTypeOrUserStudy && p.groupCount > 0 && p.nextGroup >= p.groupCount) {
    return 'ALL_STUDIED';
  }
  return 'OPEN';
}

export function gateReason(gate: StudyGate): string | null {
  switch (gate) {
    case 'DAILY_REVIEW':
      return `Günün ilk çalışmasından önce, daha önce çalıştığın kelimelerden rastgele en fazla ${DAILY_REVIEW_SIZE} kelimelik hızlı tekrarı bitirmelisin. Diğer bölümler açık.`;
    case 'MANDATORY_REVIEW':
      return `Art arda ${STUDIES_BEFORE_REVIEW} çalışma tamamladın. Yeni çalışmaya geçmeden önce bu çalışmaların tüm kelimeleri için zorunlu tekrar quizini bitirmelisin.`;
    case 'ALL_STUDIED':
      return 'Tüm kelimeleri çalıştın. Tekrar Merkezi veya Sınavlar ile devam edebilirsin.';
    case 'OPEN':
      return null;
  }
}

export function notLearnedIds(answers: Answer[]): Set<number> {
  return new Set(answers.filter((a) => !a.correct).map((a) => a.wordId));
}

export function reviewListAfterStudy(current: Set<number>, answers: Answer[]): Set<number> {
  const next = new Set(current);
  for (const id of notLearnedIds(answers)) {
    next.add(id);
  }
  return next;
}

export function reviewListAfterReview(current: Set<number>, answers: Answer[]): Set<number> {
  const correct = new Set(answers.filter((a) => a.correct).map((a) => a.wordId));
  const wrongOnly = new Set(
    answers.filter((a) => !a.correct && !correct.has(a.wordId)).map((a) => a.wordId),
  );
  const next = new Set(current);
  for (const id of correct) next.delete(id);
  for (const id of wrongOnly) next.add(id);
  return next;
}

export function shuffle<T>(items: T[], rng: () => number = Math.random): T[] {
  const arr = [...items];
  for (let i = arr.length - 1; i > 0; i--) {
    const j = Math.floor(rng() * (i + 1));
    [arr[i], arr[j]] = [arr[j], arr[i]];
  }
  return arr;
}

export function dailyReviewWordIds(
  studied: number[],
  recentlyAsked: Set<number> = new Set(),
  rng: () => number = Math.random,
): number[] {
  const unique = Array.from(new Set(studied));
  const fresh = unique.filter((id) => !recentlyAsked.has(id));
  const seen = unique.filter((id) => recentlyAsked.has(id));
  return [...shuffle(fresh, rng), ...shuffle(seen, rng)].slice(0, DAILY_REVIEW_SIZE);
}

export function generalReviewOrder(
  studied: number[],
  reviewList: Set<number>,
  limit: number | null,
  recentlyAsked: Set<number> = new Set(),
  rng: () => number = Math.random,
): number[] {
  const unique = Array.from(new Set(studied));
  const review = unique.filter((id) => reviewList.has(id));
  const rest = unique.filter((id) => !reviewList.has(id));

  const reviewFresh = review.filter((id) => !recentlyAsked.has(id));
  const reviewSeen = review.filter((id) => recentlyAsked.has(id));
  const restFresh = rest.filter((id) => !recentlyAsked.has(id));
  const restSeen = rest.filter((id) => recentlyAsked.has(id));

  const all = [
    ...shuffle(reviewFresh, rng),
    ...shuffle(reviewSeen, rng),
    ...shuffle(restFresh, rng),
    ...shuffle(restSeen, rng),
  ];
  return limit === null ? all : all.slice(0, limit);
}

export function nextRecentExamWords(
  previous: Set<number>,
  asked: number[],
  pool: number[],
): number[] {
  const poolSet = new Set(pool);
  if (poolSet.size === 0) return [];
  const combined = new Set<number>();
  for (const id of previous) if (poolSet.has(id)) combined.add(id);
  for (const id of asked) if (poolSet.has(id)) combined.add(id);
  if (combined.size < poolSet.size) return Array.from(combined);
  const askedSet = new Set(asked.filter((id) => poolSet.has(id)));
  return askedSet.size >= poolSet.size ? [] : Array.from(askedSet);
}
