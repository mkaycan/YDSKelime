import rawGrammarQuizzes from '@/data/grammar_quizzes.json';
import rawWords from '@/data/words.json';
import rawYdsBank from '@/data/yds_exam.json';
import { normalizeWord } from '@/domain/typingRules';
import type { WordItem } from '@/domain/types';
import type { YdsBank } from '@/domain/ydsExam';
import type { PartOfSpeech } from '@/types/database';

interface RawWordJson {
  id: number;
  word: string;
  turkish: string;
  part_of_speech?: string;
  pronunciation_tr?: string;
  frequency_rank?: number;
  example_en?: string;
  example_tr?: string;
  answer_form?: string;
  emoji?: string | null;
  example_glosses?: string[][];
  grammar_note?: string;
  usage_function?: string;
  usage_reason?: string;
  synonyms?: string | string[];
}

export interface GrammarQuizQuestion {
  id: string;
  category: string;
  grammarTopicId: string;
  prompt: string;
  sentenceTr: string;
  options: string[];
  correctIndex: number;
  explanation: string;
  tips: string;
}

interface RawGrammarQuizJson {
  version?: number;
  questions?: Array<{
    id: string;
    category: string;
    grammar_topic_id?: string;
    prompt: string;
    sentence_tr?: string;
    options: string[];
    correct_index: number;
    explanation?: string;
    tips?: string;
  }>;
}

const VALID_POS = new Set<string>(['noun', 'verb', 'adj', 'adv', 'prep', 'conj', 'phrasal']);

let cachedWords: WordItem[] | null = null;
let cachedWordIdIndex: Map<string, number> | null = null;
let cachedGrammarQuizzes: GrammarQuizQuestion[] | null = null;

export function getSystemWords(): WordItem[] {
  if (cachedWords) return cachedWords;
  cachedWords = (rawWords as RawWordJson[]).map((w) => {
    const pos =
      w.part_of_speech && VALID_POS.has(w.part_of_speech)
        ? (w.part_of_speech as PartOfSpeech)
        : '';
    return {
      id: w.id,
      word: w.word,
      turkish: w.turkish,
      pronunciation: w.pronunciation_tr ?? '',
      partOfSpeech: pos,
      frequencyRank: w.frequency_rank ?? 0,
      exampleEn: w.example_en ?? '',
      exampleTr: w.example_tr ?? '',
      answerForm: w.answer_form || w.word,
      exampleGlosses: Array.isArray(w.example_glosses)
        ? w.example_glosses
            .filter((g) => Array.isArray(g) && g.length >= 2)
            .map((g) => [g[0], g[1]] as [string, string])
        : [],
      grammarNote: w.grammar_note ?? '',
      usageFunction: w.usage_function ?? '',
      usageReason: w.usage_reason ?? '',
      synonyms: Array.isArray(w.synonyms)
        ? w.synonyms.map((s) => s.trim()).filter(Boolean)
        : typeof w.synonyms === 'string'
          ? w.synonyms
              .split(',')
              .map((s) => s.trim())
              .filter(Boolean)
          : [],
      emoji: w.emoji ?? null,
      isUser: false,
    };
  });
  return cachedWords;
}

/**
 * Eş anlamlı kelimeleri O(1) sürede veritabanı kimliğine bağlamak için
 * önbellekli normalize edilmiş kelime -> id haritası.
 */
export function getWordIdIndex(): Map<string, number> {
  if (cachedWordIdIndex) return cachedWordIdIndex;
  const map = new Map<string, number>();
  for (const w of getSystemWords()) {
    const key = normalizeWord(w.word);
    if (key && !map.has(key)) {
      map.set(key, w.id);
    }
  }
  cachedWordIdIndex = map;
  return map;
}

export function getYdsBank(): YdsBank {
  return rawYdsBank as YdsBank;
}

export function getGrammarQuizzes(): GrammarQuizQuestion[] {
  if (cachedGrammarQuizzes) return cachedGrammarQuizzes;
  const raw = rawGrammarQuizzes as RawGrammarQuizJson;
  const list = Array.isArray(raw?.questions) ? raw.questions : [];
  cachedGrammarQuizzes = list.map((q) => ({
    id: q.id,
    category: q.category,
    grammarTopicId: q.grammar_topic_id ?? '',
    prompt: q.prompt,
    sentenceTr: q.sentence_tr ?? '',
    options: Array.isArray(q.options) ? q.options : [],
    correctIndex: q.correct_index ?? 0,
    explanation: q.explanation ?? '',
    tips: q.tips ?? '',
  }));
  return cachedGrammarQuizzes;
}
