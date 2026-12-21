import { shuffle } from '@/domain/studyRules';

export type YdsSection = 'CLOZE' | 'PREP_CONJ' | 'TRANSLATION' | 'RESTATEMENT' | 'PASSAGE';

export const YDS_SECTION_LABELS: Record<YdsSection, { label: string; shortLabel: string }> = {
  CLOZE: { label: 'Cümlede Boşluk Doldurma', shortLabel: 'Boşluk Doldurma' },
  PREP_CONJ: { label: 'Edat ve Bağlaç', shortLabel: 'Edat / Bağlaç' },
  TRANSLATION: { label: 'Çeviri', shortLabel: 'Çeviri' },
  RESTATEMENT: { label: 'En Yakın Anlamlı Cümle', shortLabel: 'Yakın Anlam' },
  PASSAGE: { label: 'Paragraf Anlama', shortLabel: 'Paragraf' },
};

export type YdsExamSizeKey = 'MINI' | 'MEDIUM' | 'FULL';

export interface YdsExamSizeMeta {
  key: YdsExamSizeKey;
  label: string;
  subtitle: string;
  perSection: number;
  passageCount: number;
}

export const YDS_EXAM_SIZES: YdsExamSizeMeta[] = [
  { key: 'MINI', label: 'Mini Deneme', subtitle: '15 soru • 5 bölüm', perSection: 3, passageCount: 1 },
  { key: 'MEDIUM', label: 'Orta Deneme', subtitle: '26 soru • 5 bölüm', perSection: 5, passageCount: 2 },
  { key: 'FULL', label: 'Tam Deneme', subtitle: '41 soru • 5 bölüm', perSection: 8, passageCount: 3 },
];

export const YDS_MIN_STUDIED_WORDS = 5;
export const YDS_OPTION_LETTERS = ['A', 'B', 'C', 'D', 'E'] as const;
export const YDS_BLANK_OPTION = -1;

export interface YdsBankItem {
  id: string;
  prompt: string;
  options: string[];
  correct_index: number;
  explanation: string;
  word_ids?: number[];
}

export interface YdsPassage {
  id: string;
  title: string;
  text: string;
  word_ids?: number[];
  questions: YdsBankItem[];
}

export interface YdsBank {
  cloze: YdsBankItem[];
  prep_conj: YdsBankItem[];
  translation: YdsBankItem[];
  restatement: YdsBankItem[];
  passages: YdsPassage[];
}

export interface YdsItemUsage {
  bankGroupId: string;
  seenCount: number;
  lastAskedAt: number;
}

export interface YdsQuestion {
  id: string;
  bankGroupId: string;
  section: YdsSection;
  prompt: string;
  options: string[];
  correctIndex: number;
  explanation: string;
  passageTitle: string | null;
  passageText: string | null;
  wordId: number | null;
}

export interface YdsAnswer {
  question: YdsQuestion;
  selectedIndex: number;
}

export interface YdsExamArchiveRecord {
  id: number;
  createdAt: string;
  sizeName: YdsExamSizeKey;
  totalQuestions: number;
  correctCount: number;
  wrongCount: number;
  blankCount: number;
  scorePercent: number;
  answers: YdsAnswer[];
}

export interface YdsAvailability {
  totalQuestions: number;
  freshQuestions: number;
  hasEnoughFresh: boolean;
  completelyExhausted: boolean;
}

export function scorePercent(correct: number, total: number): number {
  return total <= 0 ? 0 : Math.floor((correct * 100) / total);
}

function shuffleOptions(
  options: string[],
  correctIndex: number,
  rng: () => number,
): { options: string[]; correctIndex: number } {
  const indexed = shuffle(
    options.map((text, idx) => ({ idx, text })),
    rng,
  );
  return {
    options: indexed.map((i) => i.text),
    correctIndex: indexed.findIndex((i) => i.idx === correctIndex),
  };
}

export class YdsExamGenerator {
  constructor(
    private readonly bank: YdsBank,
    private readonly rng: () => number = Math.random,
  ) {}

  totalQuestionCount(): number {
    return (
      this.bank.cloze.length +
      this.bank.prep_conj.length +
      this.bank.translation.length +
      this.bank.restatement.length +
      this.bank.passages.reduce((sum, p) => sum + p.questions.length, 0)
    );
  }

  availability(sizeKey: YdsExamSizeKey, usage: Map<string, YdsItemUsage>): YdsAvailability {
    const size = YDS_EXAM_SIZES.find((s) => s.key === sizeKey) ?? YDS_EXAM_SIZES[0];
    const isFresh = (id: string) => (usage.get(id)?.seenCount ?? 0) === 0;
    const fCloze = this.bank.cloze.filter((i) => isFresh(i.id)).length;
    const fPrep = this.bank.prep_conj.filter((i) => isFresh(i.id)).length;
    const fTrans = this.bank.translation.filter((i) => isFresh(i.id)).length;
    const fRest = this.bank.restatement.filter((i) => isFresh(i.id)).length;
    const freshPassages = this.bank.passages.filter((p) => isFresh(p.id));
    const fPassQs = freshPassages.reduce((sum, p) => sum + p.questions.length, 0);
    const totalFresh = fCloze + fPrep + fTrans + fRest + fPassQs;
    const hasEnoughFresh =
      fCloze >= size.perSection &&
      fPrep >= size.perSection &&
      fTrans >= size.perSection &&
      fRest >= size.perSection &&
      freshPassages.length >= size.passageCount;

    return {
      totalQuestions: this.totalQuestionCount(),
      freshQuestions: totalFresh,
      hasEnoughFresh,
      completelyExhausted: totalFresh === 0,
    };
  }

  generate(
    studiedWordIds: Set<number>,
    sizeKey: YdsExamSizeKey,
    usage: Map<string, YdsItemUsage> = new Map(),
    allowRecycle: boolean = false,
  ): { questions: YdsQuestion[]; usedRecycledItems: boolean } {
    if (studiedWordIds.size < YDS_MIN_STUDIED_WORDS) {
      return { questions: [], usedRecycledItems: false };
    }
    const size = YDS_EXAM_SIZES.find((s) => s.key === sizeKey) ?? YDS_EXAM_SIZES[0];
    const out: YdsQuestion[] = [];
    let recycled = false;

    const pickSection = (items: YdsBankItem[], section: YdsSection, count: number) => {
      const picked = this.selectByUsage(items, studiedWordIds, usage, count, allowRecycle);
      for (const { item, isRecycled } of picked) {
        if (isRecycled) recycled = true;
        const { options, correctIndex } = shuffleOptions(item.options, item.correct_index, this.rng);
        out.push({
          id: item.id,
          bankGroupId: item.id,
          section,
          prompt: item.prompt,
          options,
          correctIndex,
          explanation: item.explanation,
          passageTitle: null,
          passageText: null,
          wordId: item.word_ids?.[0] ?? null,
        });
      }
    };

    pickSection(this.bank.cloze, 'CLOZE', size.perSection);
    pickSection(this.bank.prep_conj, 'PREP_CONJ', size.perSection);
    pickSection(this.bank.translation, 'TRANSLATION', size.perSection);
    pickSection(this.bank.restatement, 'RESTATEMENT', size.perSection);

    const pickedPassages = this.selectByUsage(
      this.bank.passages,
      studiedWordIds,
      usage,
      size.passageCount,
      allowRecycle,
    );
    for (const { item: passage, isRecycled } of pickedPassages) {
      if (isRecycled) recycled = true;
      for (const q of passage.questions) {
        const { options, correctIndex } = shuffleOptions(q.options, q.correct_index, this.rng);
        out.push({
          id: q.id,
          bankGroupId: passage.id,
          section: 'PASSAGE',
          prompt: q.prompt,
          options,
          correctIndex,
          explanation: q.explanation,
          passageTitle: passage.title,
          passageText: passage.text,
          wordId: q.word_ids?.[0] ?? passage.word_ids?.[0] ?? null,
        });
      }
    }

    return { questions: out, usedRecycledItems: recycled };
  }

  private selectByUsage<T extends { id: string; word_ids?: number[] }>(
    items: T[],
    studiedIds: Set<number>,
    usage: Map<string, YdsItemUsage>,
    count: number,
    allowRecycle: boolean,
  ): { item: T; isRecycled: boolean }[] {
    const overlap = (item: T) => (item.word_ids ?? []).filter((id) => studiedIds.has(id)).length;
    const fresh = shuffle(
      items.filter((i) => (usage.get(i.id)?.seenCount ?? 0) === 0),
      this.rng,
    ).sort((a, b) => overlap(b) - overlap(a));

    const picked: { item: T; isRecycled: boolean }[] = fresh
      .slice(0, count)
      .map((item) => ({ item, isRecycled: false }));

    if (picked.length < count && allowRecycle) {
      const seen = shuffle(
        items.filter((i) => (usage.get(i.id)?.seenCount ?? 0) > 0),
        this.rng,
      ).sort((a, b) => {
        const ua = usage.get(a.id);
        const ub = usage.get(b.id);
        const countDiff = (ua?.seenCount ?? 0) - (ub?.seenCount ?? 0);
        if (countDiff !== 0) return countDiff;
        const timeDiff = (ua?.lastAskedAt ?? 0) - (ub?.lastAskedAt ?? 0);
        if (timeDiff !== 0) return timeDiff;
        return overlap(b) - overlap(a);
      });
      for (const item of seen) {
        if (picked.length >= count) break;
        picked.push({ item, isRecycled: true });
      }
    }
    return picked;
  }
}
