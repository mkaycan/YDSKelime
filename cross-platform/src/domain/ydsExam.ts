import { shuffle } from '@/domain/studyRules';

export type YdsSection =
  | 'CLOZE'
  | 'PREP_CONJ'
  | 'CLOZE_TEST'
  | 'TRANSLATION'
  | 'RESTATEMENT'
  | 'PASSAGE';

export const YDS_SECTION_ORDER: YdsSection[] = [
  'CLOZE',
  'PREP_CONJ',
  'CLOZE_TEST',
  'TRANSLATION',
  'RESTATEMENT',
  'PASSAGE',
];

export const YDS_SECTION_LABELS: Record<YdsSection, { label: string; shortLabel: string }> = {
  CLOZE: { label: 'Cümlede Boşluk Doldurma', shortLabel: 'Boşluk Doldurma' },
  PREP_CONJ: { label: 'Edat ve Bağlaç', shortLabel: 'Edat / Bağlaç' },
  CLOZE_TEST: { label: 'Cloze Test (Paragraf Boşluk)', shortLabel: 'Cloze Test' },
  TRANSLATION: { label: 'Çeviri', shortLabel: 'Çeviri' },
  RESTATEMENT: { label: 'En Yakın Anlamlı Cümle', shortLabel: 'Yakın Anlam' },
  PASSAGE: { label: 'Paragraf Anlama', shortLabel: 'Paragraf' },
};

export type YdsExamSizeKey = 'MINI' | 'MEDIUM' | 'FULL';

export interface YdsExamSizeMeta {
  key: YdsExamSizeKey;
  label: string;
  subtitle: string;
  totalTarget: number;
  clozeCount: number;
  prepConjCount: number;
  clozeTestCount: number;
  translationCount: number;
  restatementCount: number;
  passageCount: number;
}

/**
 * Android v5.0/v5.1 ile birebir aynı 20 / 40 / 80 soru dağılımı:
 * - Mini (20): 4 + 3 + 3 + 4 + 3 + 3 (1 paragraf) = 20
 * - Orta (40): 9 + 7 + 4 + 8 + 6 + 6 (2 paragraf) = 40
 * - Tam  (80): 18 + 14 + 10 (2x5) + 14 + 12 + 12 (4 paragraf) = 80
 */
export const YDS_EXAM_SIZES: YdsExamSizeMeta[] = [
  {
    key: 'MINI',
    label: 'Mini Deneme',
    subtitle: '20 soru • 6 bölüm',
    totalTarget: 20,
    clozeCount: 4,
    prepConjCount: 3,
    clozeTestCount: 3,
    translationCount: 4,
    restatementCount: 3,
    passageCount: 1,
  },
  {
    key: 'MEDIUM',
    label: 'Orta Deneme',
    subtitle: '40 soru • 6 bölüm',
    totalTarget: 40,
    clozeCount: 9,
    prepConjCount: 7,
    clozeTestCount: 4,
    translationCount: 8,
    restatementCount: 6,
    passageCount: 2,
  },
  {
    key: 'FULL',
    label: 'Tam Deneme',
    subtitle: '80 soru • 6 bölüm',
    totalTarget: 80,
    clozeCount: 18,
    prepConjCount: 14,
    clozeTestCount: 10,
    translationCount: 14,
    restatementCount: 12,
    passageCount: 4,
  },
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
  sentence_tr?: string;
  tips?: string;
  grammar_topic_ids?: string[];
  word_ids?: number[];
}

export interface YdsClozeBlankItem extends YdsBankItem {
  blank_number: number;
  answer: string;
}

export interface YdsClozePassage {
  id: string;
  title: string;
  text: string;
  text_tr?: string;
  word_ids?: number[];
  questions: YdsClozeBlankItem[];
}

export interface YdsPassage {
  id: string;
  title: string;
  text: string;
  text_tr?: string;
  word_ids?: number[];
  questions: YdsBankItem[];
}

export interface YdsBank {
  cloze: YdsBankItem[];
  prep_conj: YdsBankItem[];
  cloze_passages?: YdsClozePassage[];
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
  sentenceTr?: string;
  tips?: string;
  grammarTopicIds?: string[];
  wordIds?: number[];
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

/**
 * 3 veya 4 boşluklu Cloze Test oturumlarında sorulmayan boşlukları kendi doğru
 * cevabıyla doldurarak paragrafın akıcılığını korur.
 */
function renderClozeText(
  rawText: string,
  allBlanks: YdsClozeBlankItem[],
  activeBlankNums: Set<number>,
): string {
  let rendered = rawText;
  for (const b of allBlanks) {
    if (!activeBlankNums.has(b.blank_number)) {
      const token = `(${b.blank_number}) _____`;
      rendered = rendered.split(token).join(b.answer);
    }
  }
  return rendered;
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
    const clozePassages = this.bank.cloze_passages ?? [];
    return (
      this.bank.cloze.length +
      this.bank.prep_conj.length +
      clozePassages.reduce((sum, p) => sum + p.questions.length, 0) +
      this.bank.translation.length +
      this.bank.restatement.length +
      this.bank.passages.reduce((sum, p) => sum + p.questions.length, 0)
    );
  }

  availability(sizeKey: YdsExamSizeKey, usage: Map<string, YdsItemUsage>): YdsAvailability {
    const size = YDS_EXAM_SIZES.find((s) => s.key === sizeKey) ?? YDS_EXAM_SIZES[0];
    const isFresh = (id: string) => (usage.get(id)?.seenCount ?? 0) === 0;
    const clozePassages = this.bank.cloze_passages ?? [];

    const fCloze = this.bank.cloze.filter((i) => isFresh(i.id)).length;
    const fPrep = this.bank.prep_conj.filter((i) => isFresh(i.id)).length;
    const freshClozePassages = clozePassages.filter((p) => isFresh(p.id));
    const fClozeTestQs = freshClozePassages.reduce((sum, p) => sum + p.questions.length, 0);
    const fTrans = this.bank.translation.filter((i) => isFresh(i.id)).length;
    const fRest = this.bank.restatement.filter((i) => isFresh(i.id)).length;
    const freshPassages = this.bank.passages.filter((p) => isFresh(p.id));
    const fPassQs = freshPassages.reduce((sum, p) => sum + p.questions.length, 0);

    const totalFresh = fCloze + fPrep + fClozeTestQs + fTrans + fRest + fPassQs;
    const neededClozePassages = Math.ceil(size.clozeTestCount / 5);
    const hasEnoughFresh =
      fCloze >= size.clozeCount &&
      fPrep >= size.prepConjCount &&
      freshClozePassages.length >= neededClozePassages &&
      fTrans >= size.translationCount &&
      fRest >= size.restatementCount &&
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
          sentenceTr: item.sentence_tr ?? '',
          tips: item.tips ?? '',
          grammarTopicIds: item.grammar_topic_ids ?? [],
          wordIds: item.word_ids ?? [],
          passageTitle: null,
          passageText: null,
          wordId: item.word_ids?.[0] ?? null,
        });
      }
    };

    pickSection(this.bank.cloze, 'CLOZE', size.clozeCount);
    pickSection(this.bank.prep_conj, 'PREP_CONJ', size.prepConjCount);

    // Cloze Test (aynı paragrafa bağlı 3, 4 veya 2x5=10 boşluk)
    const clozePassages = this.bank.cloze_passages ?? [];
    if (clozePassages.length > 0 && size.clozeTestCount > 0) {
      const passagesNeeded = Math.ceil(size.clozeTestCount / 5);
      const pickedCloze = this.selectByUsage(
        clozePassages,
        studiedWordIds,
        usage,
        passagesNeeded,
        allowRecycle,
      );
      let remainingBlanks = size.clozeTestCount;
      for (const { item: cp, isRecycled } of pickedCloze) {
        if (remainingBlanks <= 0) break;
        if (isRecycled) recycled = true;
        const takeCount = Math.min(remainingBlanks, cp.questions.length);
        const chosenBlanks = cp.questions.slice(0, takeCount);
        const activeNums = new Set(chosenBlanks.map((b) => b.blank_number));
        const renderedText = renderClozeText(cp.text, cp.questions, activeNums);
        for (const b of chosenBlanks) {
          const { options, correctIndex } = shuffleOptions(b.options, b.correct_index, this.rng);
          const wIds = (b.word_ids && b.word_ids.length > 0 ? b.word_ids : cp.word_ids) ?? [];
          out.push({
            id: b.id,
            bankGroupId: cp.id,
            section: 'CLOZE_TEST',
            prompt: b.prompt,
            options,
            correctIndex,
            explanation: b.explanation,
            sentenceTr: b.sentence_tr || cp.text_tr || '',
            tips: b.tips ?? '',
            grammarTopicIds: b.grammar_topic_ids ?? [],
            wordIds: wIds,
            passageTitle: cp.title,
            passageText: renderedText,
            wordId: wIds[0] ?? null,
          });
        }
        remainingBlanks -= takeCount;
      }
    }

    pickSection(this.bank.translation, 'TRANSLATION', size.translationCount);
    pickSection(this.bank.restatement, 'RESTATEMENT', size.restatementCount);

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
        const wIds = (q.word_ids && q.word_ids.length > 0 ? q.word_ids : passage.word_ids) ?? [];
        out.push({
          id: q.id,
          bankGroupId: passage.id,
          section: 'PASSAGE',
          prompt: q.prompt,
          options,
          correctIndex,
          explanation: q.explanation,
          sentenceTr: q.sentence_tr || passage.text_tr || '',
          tips: q.tips ?? '',
          grammarTopicIds: q.grammar_topic_ids ?? [],
          wordIds: wIds,
          passageTitle: passage.title,
          passageText: passage.text,
          wordId: wIds[0] ?? null,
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
