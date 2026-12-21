import { shuffle } from '@/domain/studyRules';
import { acceptedAnswers, evaluateTyped, rangeOfForm, type TypingOutcome } from '@/domain/typingRules';
import type { Answer, Question, QuestionType, WordItem } from '@/domain/types';

export const BLANK = '_____';
const TOP_K = 12;

export const MULTIPLE_CHOICE_TYPES: QuestionType[] = ['EN_TO_TR', 'TR_TO_EN', 'FILL_BLANK'];
export const TYPED_TYPES: QuestionType[] = ['TYPING', 'LISTENING'];

export function isTypedQuestion(type: QuestionType): boolean {
  return type === 'TYPING' || type === 'LISTENING';
}

export function shortTurkish(word: WordItem): string {
  const raw = word.turkish;
  const stripped = raw.includes('(') ? raw.replace(/\s*\([^)]*\)/g, '') : raw;
  const collapsed = stripped.replace(/\s+/g, ' ').trim().replace(/^[,;\s]+|[,;\s]+$/g, '');
  return collapsed.length > 0 ? collapsed : raw;
}

export function blankSentence(word: WordItem): string {
  const range = rangeOfForm(word.exampleEn, word.answerForm || word.word);
  if (!range) return word.exampleEn;
  return word.exampleEn.slice(0, range[0]) + BLANK + word.exampleEn.slice(range[1]);
}

function matchCase(model: string, text: string): string {
  if (!model || !text) return text;
  const first = model[0];
  if (first === first.toUpperCase() && first !== first.toLowerCase()) {
    return text[0].toUpperCase() + text.slice(1);
  }
  return text;
}

function sharedSuffixLength(a: string, b: string, max: number): number {
  let i = a.length - 1;
  let j = b.length - 1;
  let n = 0;
  while (i >= 0 && j >= 0 && n < max && a[i] === b[j]) {
    i--;
    j--;
    n++;
  }
  return n;
}

function isVerbLike(lowerTr: string): boolean {
  return lowerTr
    .split(/[,;)]/)
    .map((p) => p.trim())
    .some((p) => p.endsWith('mak') || p.endsWith('mek'));
}

function extractMeanings(turkish: string): Set<string> {
  const lower = turkish.toLocaleLowerCase('tr-TR');
  const stripped = lower.replace(/\([^)]*\)/g, ' ').replace(/\d+\)/g, ',');
  const out = new Set<string>();
  for (const part of stripped.split(/[,;=]/)) {
    const clean = part.trim();
    if (clean.length > 1) out.add(clean);
  }
  return out;
}

function hasNoOverlap(a: Set<string>, b: Set<string>): boolean {
  if (a.size === 0 || b.size === 0) return true;
  const [small, large] = a.size <= b.size ? [a, b] : [b, a];
  for (const item of small) {
    if (large.has(item)) return false;
  }
  return true;
}

interface WordMeta {
  lowerWord: string;
  hasSpace: boolean;
  shortTr: string;
  shortTrLower: string;
  verbLike: boolean;
  meanings: Set<string>;
}

export class QuizGenerator {
  private readonly metaCache = new Map<number, WordMeta>();

  constructor(
    private readonly pool: WordItem[],
    private readonly rng: () => number = Math.random,
  ) {}

  private meta(w: WordItem): WordMeta {
    let m = this.metaCache.get(w.id);
    if (!m) {
      const lowerWord = w.word.toLowerCase();
      const st = shortTurkish(w);
      const stl = st.toLocaleLowerCase('tr-TR');
      m = {
        lowerWord,
        hasSpace: lowerWord.includes(' '),
        shortTr: st,
        shortTrLower: stl,
        verbLike: isVerbLike(stl),
        meanings: extractMeanings(w.turkish),
      };
      this.metaCache.set(w.id, m);
    }
    return m;
  }

  typesFor(word: WordItem): QuestionType[] {
    const hasBlank = rangeOfForm(word.exampleEn, word.answerForm || word.word) !== null;
    return hasBlank
      ? ['EN_TO_TR', 'TR_TO_EN', 'FILL_BLANK', 'TYPING', 'LISTENING']
      : ['EN_TO_TR', 'TR_TO_EN', 'TYPING', 'LISTENING'];
  }

  questionsForStudy(words: WordItem[]): Question[] {
    const seenIds = new Set<number>();
    const unique = words.filter((w) => {
      if (seenIds.has(w.id)) return false;
      seenIds.add(w.id);
      return true;
    });
    if (unique.length === 0) return [];

    const perWord = unique.map((w) => {
      const mcTypes = this.typesFor(w).filter((t) => !isTypedQuestion(t));
      const typed = TYPED_TYPES[Math.floor(this.rng() * TYPED_TYPES.length)];
      const types = shuffle([...mcTypes, typed], this.rng);
      return types.map((t) => this.question(w, t));
    });

    const maxRounds = Math.max(...perWord.map((list) => list.length));
    const result: Question[] = [];

    for (let round = 0; round < maxRounds; round++) {
      const batch = shuffle(
        perWord.map((list) => list[round]).filter((q): q is Question => Boolean(q)),
        this.rng,
      );
      if (batch.length === 0) continue;
      const prevId = result.length > 0 ? result[result.length - 1].wordId : null;
      if (prevId !== null && batch[0].wordId === prevId) {
        const swapIdx = batch.findIndex((q, i) => i > 0 && q.wordId !== prevId);
        if (swapIdx > 0) {
          [batch[0], batch[swapIdx]] = [batch[swapIdx], batch[0]];
        }
      }
      result.push(...batch);
    }
    return result;
  }

  randomQuestion(
    word: WordItem,
    allowed: QuestionType[] = ['EN_TO_TR', 'TR_TO_EN', 'FILL_BLANK', 'TYPING', 'LISTENING'],
    excludeType?: QuestionType,
  ): Question {
    const candidates = this.typesFor(word).filter((t) => allowed.includes(t));
    const preferred = excludeType ? candidates.filter((t) => t !== excludeType) : candidates;
    const list = preferred.length > 0 ? preferred : candidates;
    const chosen = list[Math.floor(this.rng() * list.length)] ?? 'EN_TO_TR';
    return this.question(word, chosen);
  }

  question(word: WordItem, type: QuestionType): Question {
    if (isTypedQuestion(type)) {
      return {
        wordId: word.id,
        type,
        prompt: shortTurkish(word),
        note: null,
        options: [],
        correctIndex: -1,
        accepted: acceptedAnswers(word.word),
      };
    }

    const distractors = this.pickDistractors(word, type, 3);
    if (type === 'EN_TO_TR') {
      return this.build(
        word,
        type,
        word.word,
        null,
        shortTurkish(word),
        distractors.map((d) => shortTurkish(d)),
      );
    }
    if (type === 'TR_TO_EN') {
      return this.build(
        word,
        type,
        shortTurkish(word),
        null,
        word.word,
        distractors.map((d) => d.word),
      );
    }
    const answer = word.answerForm || word.word;
    return this.build(
      word,
      'FILL_BLANK',
      blankSentence(word),
      word.exampleTr || null,
      answer,
      distractors.map((d) => matchCase(answer, d.word)),
    );
  }

  private build(
    word: WordItem,
    type: QuestionType,
    prompt: string,
    note: string | null,
    correct: string,
    wrong: string[],
  ): Question {
    const options = shuffle([...wrong, correct], this.rng);
    return {
      wordId: word.id,
      type,
      prompt,
      note,
      options,
      correctIndex: options.indexOf(correct),
      accepted: [],
    };
  }

  private optionTextLower(w: WordItem, type: QuestionType): string {
    return type === 'EN_TO_TR' ? this.meta(w).shortTrLower : w.word.toLocaleLowerCase('tr-TR');
  }

  private scoreCandidate(target: WordItem, mt: WordMeta, c: WordItem, type: QuestionType): number {
    const mc = this.meta(c);
    let s = sharedSuffixLength(mt.lowerWord, mc.lowerWord, 4) * 1.0;
    if (mt.lowerWord[0] && mc.lowerWord[0] && mt.lowerWord[0] === mc.lowerWord[0]) s += 1.0;
    s -= Math.abs(mt.lowerWord.length - mc.lowerWord.length) * 0.3;
    s += mt.hasSpace === mc.hasSpace ? 1.5 : -3.0;
    if (target.partOfSpeech && target.partOfSpeech === c.partOfSpeech) s += 2.0;
    if (type === 'EN_TO_TR') {
      s -= Math.abs(mt.shortTr.length - mc.shortTr.length) * 0.05;
      if (mt.verbLike === mc.verbLike) s += 2.0;
    }
    return s;
  }

  private pickDistractors(word: WordItem, type: QuestionType, count: number): WordItem[] {
    const mt = this.meta(word);
    const seen = new Set<string>([this.optionTextLower(word, type)]);
    const topK = Math.max(TOP_K, count * 4);
    const top: { word: WordItem; score: number }[] = [];

    for (const c of this.pool) {
      if (c.id === word.id) continue;
      if (!hasNoOverlap(mt.meanings, this.meta(c).meanings)) continue;
      const sc = this.scoreCandidate(word, mt, c, type) + this.rng() * 1.5;
      if (top.length < topK) {
        top.push({ word: c, score: sc });
      } else {
        let minIdx = 0;
        for (let i = 1; i < top.length; i++) {
          if (top[i].score < top[minIdx].score) minIdx = i;
        }
        if (sc > top[minIdx].score) {
          top[minIdx] = { word: c, score: sc };
        }
      }
    }

    const shuffledTop = shuffle(top, this.rng);
    const result: WordItem[] = [];
    for (const entry of shuffledTop) {
      const key = this.optionTextLower(entry.word, type);
      if (!key.trim() || seen.has(key)) continue;
      seen.add(key);
      result.push(entry.word);
      if (result.length === count) return result;
    }

    for (const c of this.pool) {
      if (c.id === word.id || !hasNoOverlap(mt.meanings, this.meta(c).meanings)) continue;
      const key = this.optionTextLower(c, type);
      if (!key.trim() || seen.has(key)) continue;
      seen.add(key);
      result.push(c);
      if (result.length === count) break;
    }
    return result;
  }
}

export class QuizRun {
  private readonly queue: Question[];
  private readonly answers: Answer[] = [];
  public index = 0;
  public tooManyHints = 0;

  constructor(
    initial: Question[],
    private readonly requeueWrong: boolean = false,
    private readonly requeueFn?: (wordId: number, lastType: QuestionType) => Question,
  ) {
    this.queue = [...initial];
  }

  get total(): number {
    return this.queue.length;
  }

  get isFinished(): boolean {
    return this.index >= this.queue.length;
  }

  get current(): Question | null {
    return this.queue[this.index] ?? null;
  }

  get allAnswers(): Answer[] {
    return this.answers;
  }

  get correctCount(): number {
    return this.answers.filter((a) => a.correct).length;
  }

  get wrongCount(): number {
    return this.answers.filter((a) => !a.correct).length;
  }

  get wrongWordIds(): number[] {
    return Array.from(new Set(this.answers.filter((a) => !a.correct).map((a) => a.wordId)));
  }

  answer(optionIndex: number): boolean {
    const q = this.current;
    if (!q) throw new Error('Quiz bitti');
    return this.record(q, optionIndex === q.correctIndex);
  }

  answerTyped(text: string, hints: number): TypingOutcome {
    const q = this.current;
    if (!q) throw new Error('Quiz bitti');
    const outcome = evaluateTyped(q.accepted, text, hints);
    this.record(q, outcome.learned);
    if (outcome.spelledCorrectly && !outcome.learned) {
      this.tooManyHints++;
    }
    return outcome;
  }

  private record(q: Question, ok: boolean): boolean {
    this.answers.push({ wordId: q.wordId, type: q.type, correct: ok });
    if (!ok && this.requeueWrong && this.requeueFn) {
      this.queue.push(this.requeueFn(q.wordId, q.type));
    }
    return ok;
  }

  next(): void {
    if (!this.isFinished) this.index++;
  }
}
