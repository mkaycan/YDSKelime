import type { SrsState } from '@/types/database';
import type { WordProgress } from '@/domain/types';

/**
 * SM-2 Aralıklı Tekrar (Spaced Repetition) derecelendirmeleri.
 * - again (1): Unuttum — tekrar sıfırlanır, 1 gün (veya oturum içi) tekrar
 * - hard  (3): Zor — aralık yavaş büyür, kolaylık katsayısı azalır
 * - good  (4): İyi — standart SM-2 artışı (1 -> 6 -> aralık * EF)
 * - easy  (5): Kolay — hızlı artış + kolaylık bonusu
 */
export type SrsRating = 'again' | 'hard' | 'good' | 'easy';

const RATING_QUALITY: Record<SrsRating, number> = {
  again: 1,
  hard: 3,
  good: 4,
  easy: 5,
};

const MIN_EASE = 1.3;
const MAX_INTERVAL_DAYS = 365;
const DAY_MS = 24 * 60 * 60 * 1000;

export function calculateNextSrs(
  current: WordProgress,
  rating: SrsRating,
  now: Date = new Date(),
): Pick<
  WordProgress,
  | 'srsState'
  | 'easeFactor'
  | 'intervalDays'
  | 'repetitions'
  | 'lapses'
  | 'nextReviewAt'
  | 'lastReviewedAt'
  | 'studied'
  | 'inReviewList'
  | 'timesCorrect'
  | 'timesWrong'
> {
  const q = RATING_QUALITY[rating];
  let ef = Number(current.easeFactor) || 2.5;
  let reps = current.repetitions || 0;
  let interval = current.intervalDays || 0;
  let lapses = current.lapses || 0;
  let srsState: SrsState = current.srsState;

  if (rating === 'again') {
    reps = 0;
    interval = 1;
    lapses += 1;
    ef = Math.max(MIN_EASE, Number((ef - 0.2).toFixed(2)));
    srsState = current.studied ? 'relearning' : 'learning';
  } else {
    // Standart SM-2 EF güncellemesi: EF' = EF + (0.1 - (5 - q) * (0.08 + (5 - q) * 0.02))
    const delta = 0.1 - (5 - q) * (0.08 + (5 - q) * 0.02);
    ef = Math.max(MIN_EASE, Number((ef + delta).toFixed(2)));

    if (reps === 0) {
      interval = rating === 'easy' ? 4 : 1;
    } else if (reps === 1) {
      interval = rating === 'hard' ? 3 : rating === 'easy' ? 8 : 6;
    } else {
      const factor = rating === 'hard' ? 1.2 : rating === 'easy' ? ef * 1.3 : ef;
      interval = Math.max(interval + 1, Math.round(interval * factor));
    }
    interval = Math.min(MAX_INTERVAL_DAYS, Math.max(1, interval));
    reps += 1;
    srsState = interval >= 21 && reps >= 4 ? 'mastered' : 'review';
  }

  const nextDate = new Date(now.getTime() + interval * DAY_MS);
  const ok = rating !== 'again';

  return {
    studied: true,
    inReviewList: ok ? false : true,
    timesCorrect: current.timesCorrect + (ok ? 1 : 0),
    timesWrong: current.timesWrong + (ok ? 0 : 1),
    srsState,
    easeFactor: ef,
    intervalDays: interval,
    repetitions: reps,
    lapses,
    nextReviewAt: nextDate.toISOString(),
    lastReviewedAt: now.toISOString(),
  };
}

export function isSrsDue(progress: WordProgress, now: Date = new Date()): boolean {
  if (!progress.studied) return false;
  if (progress.inReviewList) return true;
  if (!progress.nextReviewAt) return true;
  return new Date(progress.nextReviewAt).getTime() <= now.getTime();
}

export function previewIntervals(
  progress: WordProgress,
  now: Date = new Date(),
): Record<SrsRating, string> {
  return {
    again: formatIntervalTr(calculateNextSrs(progress, 'again', now).intervalDays),
    hard: formatIntervalTr(calculateNextSrs(progress, 'hard', now).intervalDays),
    good: formatIntervalTr(calculateNextSrs(progress, 'good', now).intervalDays),
    easy: formatIntervalTr(calculateNextSrs(progress, 'easy', now).intervalDays),
  };
}

export function formatIntervalTr(days: number): string {
  if (days <= 0) return 'Bugün';
  if (days === 1) return '1 gün';
  if (days < 30) return `${days} gün`;
  const months = Math.round(days / 30);
  return `${months} ay`;
}

export function srsStateLabelTr(state: SrsState): string {
  switch (state) {
    case 'new':
      return 'Yeni';
    case 'learning':
      return 'Öğreniliyor';
    case 'relearning':
      return 'Yeniden Öğreniliyor';
    case 'review':
      return 'Tekrar Döngüsünde';
    case 'mastered':
      return 'Ustalaşıldı';
  }
}
