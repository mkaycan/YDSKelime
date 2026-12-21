export const MAX_HINTS_FOR_LEARNED = 1;

export interface TypingOutcome {
  spelledCorrectly: boolean;
  learned: boolean;
}

export function normalizeWord(word: string): string {
  return word
    .replace(/\u2019/g, "'")
    .replace(/\u02BC/g, "'")
    .trim()
    .replace(/\s+/g, ' ')
    .toLowerCase();
}

function isLetterChar(ch: string): boolean {
  return /\p{L}/u.test(ch);
}

/**
 * Cümle içinde hedef kelime formunun tam kelime sınırlarıyla eşleştiği [start, end) aralığı.
 */
export function rangeOfForm(
  sentence: string,
  form: string,
  ignoreCase: boolean = false,
): [number, number] | null {
  if (!form.trim()) return null;
  const hay = ignoreCase ? sentence.toLowerCase() : sentence;
  const needle = ignoreCase ? form.toLowerCase() : form;
  let idx = hay.indexOf(needle, 0);
  while (idx >= 0) {
    const end = idx + needle.length;
    const okLeft = idx === 0 || !isLetterChar(sentence[idx - 1]);
    const okRight = end === sentence.length || !isLetterChar(sentence[end]);
    if (okLeft && okRight) return [idx, end];
    idx = hay.indexOf(needle, idx + 1);
  }
  return null;
}

export function acceptedAnswers(word: string): string[] {
  const base = word.replace(/\u2019/g, "'").replace(/\u02BC/g, "'").trim();
  const noParen = base.replace(/\s*\([^)]*\)/g, '').trim();
  const primary = noParen.split(',')[0].split('…')[0].trim();

  const out = new Set<string>();
  const slashMatch = primary.match(/(\S+)\/(\S+)/);
  if (slashMatch && slashMatch.index !== undefined) {
    const before = primary.slice(0, slashMatch.index);
    const after = primary.slice(slashMatch.index + slashMatch[0].length);
    out.add(before + slashMatch[1] + after);
    out.add(before + slashMatch[2] + after);
  } else {
    out.add(primary);
  }

  if (base.includes('(') && !base.includes('/')) {
    out.add(base.replace(/[()]/g, ''));
  }
  if (base.includes('…')) {
    out.add(base.replace(/…/g, ' '));
  }

  for (const item of Array.from(out)) {
    if (item.includes('sth.')) out.add(item.replace(/sth\./g, 'something'));
    else if (item.includes('.')) out.add(item.replace(/\./g, ''));
  }

  const cleaned = Array.from(out)
    .map((s) => s.replace(/\s+/g, ' ').trim())
    .filter((s) => s.length > 0);
  return cleaned.length > 0 ? Array.from(new Set(cleaned)) : [word];
}

export function evaluateTyped(accepted: string[], typed: string, hints: number): TypingOutcome {
  const key = normalizeWord(typed);
  const ok = key.length > 0 && accepted.some((a) => normalizeWord(a) === key);
  return {
    spelledCorrectly: ok,
    learned: ok && hints <= MAX_HINTS_FOR_LEARNED,
  };
}

export function letterCount(answer: string): number {
  let n = 0;
  for (const ch of answer) {
    if (isLetterChar(ch)) n++;
  }
  return n;
}

export function maskAnswer(answer: string, hints: number): string {
  let opened = 0;
  return Array.from(answer)
    .map((ch) => {
      if (ch === ' ') return '  ';
      if (!isLetterChar(ch)) return ch;
      if (opened < hints) {
        opened++;
        return ch;
      }
      return '_';
    })
    .join(' ');
}
