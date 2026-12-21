import { normalizeWord } from '@/domain/typingRules';
import type { WordWithProgress } from '@/domain/types';

export interface WordSearchFilter {
  studied: boolean | null;
  favorite: boolean;
  stuck: boolean;
  wrong: boolean;
}

export const DEFAULT_WORD_FILTER: WordSearchFilter = {
  studied: null,
  favorite: false,
  stuck: false,
  wrong: false,
};

/**
 * Android WordSearch.kt ile birebir Türkçe uyumlu arama anahtarı:
 * İ, I ve ı aynı harf sayılır ("IMPROVE" ve "KIZGIN" her klavyede bulunur).
 */
export function searchKey(text: string): string {
  return normalizeWord(text.replace(/İ/g, 'i').replace(/I/g, 'i').replace(/ı/g, 'i'));
}

export function filterAndSearchWords(
  words: WordWithProgress[],
  query: string,
  filter: WordSearchFilter = DEFAULT_WORD_FILTER,
): WordWithProgress[] {
  const q = searchKey(query);
  const matched: { word: WordWithProgress; rank: number; en: string }[] = [];

  for (const w of words) {
    if (filter.studied !== null && w.progress.studied !== filter.studied) continue;
    if (filter.favorite && !w.progress.isFavorite) continue;
    if (filter.stuck && !w.progress.isStuck) continue;
    if (filter.wrong && !w.progress.inReviewList) continue;

    const en = searchKey(w.word);
    const tr = searchKey(w.turkish);
    if (q && !en.includes(q) && !tr.includes(q)) continue;

    const rank = !q ? 0 : en.startsWith(q) ? 0 : tr.startsWith(q) ? 1 : 2;
    matched.push({ word: w, rank, en });
  }

  matched.sort((a, b) => {
    if (a.rank !== b.rank) return a.rank - b.rank;
    const cmp = a.en.localeCompare(b.en);
    return cmp !== 0 ? cmp : a.word.id - b.word.id;
  });

  return matched.map((m) => m.word);
}
