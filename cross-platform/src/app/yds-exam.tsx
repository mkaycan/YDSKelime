import { Stack, useLocalSearchParams, useRouter, type Href } from 'expo-router';
import React, { useMemo, useRef, useState } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { useAppData } from '@/context/AppDataContext';
import { useAppTheme } from '@/context/ThemeContext';
import { getGrammarTopicById } from '@/domain/grammar';
import { shuffle } from '@/domain/studyRules';
import {
  scorePercent,
  YDS_BLANK_OPTION,
  YDS_EXAM_SIZES,
  YDS_OPTION_LETTERS,
  YDS_SECTION_LABELS,
  YDS_SECTION_ORDER,
  YdsExamGenerator,
  type YdsAnswer,
  type YdsExamSizeKey,
  type YdsQuestion,
} from '@/domain/ydsExam';
import { getYdsBank } from '@/lib/catalog';
import { getActionColor } from '@/theme/colors';

type FilterKind = 'ALL' | 'WRONG' | 'BLANK' | 'CORRECT';

export default function YdsExamScreen() {
  const router = useRouter();
  const params = useLocalSearchParams<{ size?: string; recycle?: string; replay?: string }>();
  const { palette } = useAppTheme();
  const { studiedWords, ydsUsageMap, saveYdsExamResult, getYdsExamById, getWordById } =
    useAppData();

  const sizeKey = (params.size as YdsExamSizeKey) || 'MINI';
  const allowRecycle = params.recycle === '1';
  const replayId = Number(params.replay) > 0 ? Number(params.replay) : undefined;
  const sizeMeta = YDS_EXAM_SIZES.find((s) => s.key === sizeKey) ?? YDS_EXAM_SIZES[0];

  const questionsRef = useRef<YdsQuestion[] | null>(null);
  if (questionsRef.current === null) {
    const replayRecord = replayId ? getYdsExamById(replayId) : undefined;
    if (replayRecord && replayRecord.answers.length > 0) {
      questionsRef.current = replayRecord.answers.map((a) => {
        const indexed = shuffle(a.question.options.map((text, idx) => ({ idx, text })));
        return {
          ...a.question,
          options: indexed.map((i) => i.text),
          correctIndex: indexed.findIndex((i) => i.idx === a.question.correctIndex),
        };
      });
    } else {
      const gen = new YdsExamGenerator(getYdsBank());
      const studiedIds = new Set(studiedWords.map((w) => w.id));
      questionsRef.current = gen.generate(studiedIds, sizeKey, ydsUsageMap, allowRecycle).questions;
    }
  }
  const questions = questionsRef.current;

  const [started, setStarted] = useState(false);
  const [index, setIndex] = useState(0);
  const [selections, setSelections] = useState<Record<number, number>>({});
  const [finishedAnswers, setFinishedAnswers] = useState<YdsAnswer[] | null>(null);
  const [reviewFilter, setReviewFilter] = useState<FilterKind>('ALL');

  const examColor = getActionColor('EXAM', palette.isDark);
  const studyColor = getActionColor('NEW_STUDY', palette.isDark);
  const wrongColor = getActionColor('WRONG', palette.isDark);
  const grammarColor = getActionColor('GRAMMAR', palette.isDark);

  const current = questions[index];
  const selected = selections[index] ?? YDS_BLANK_OPTION;

  const sectionBreakdown = useMemo(() => {
    const counts = new Map<string, number>();
    for (const q of questions) {
      counts.set(q.section, (counts.get(q.section) ?? 0) + 1);
    }
    return YDS_SECTION_ORDER.map((sec) => ({
      section: sec,
      label: YDS_SECTION_LABELS[sec].label,
      count: counts.get(sec) ?? 0,
    })).filter((row) => row.count > 0);
  }, [questions]);

  const summary = useMemo(() => {
    if (!finishedAnswers) return null;
    const correct = finishedAnswers.filter(
      (a) => a.selectedIndex === a.question.correctIndex,
    ).length;
    const blank = finishedAnswers.filter((a) => a.selectedIndex === YDS_BLANK_OPTION).length;
    const wrong = finishedAnswers.length - correct - blank;
    return {
      correct,
      wrong,
      blank,
      pct: scorePercent(correct, finishedAnswers.length),
    };
  }, [finishedAnswers]);

  const filteredReview = useMemo(() => {
    if (!finishedAnswers) return [];
    return finishedAnswers
      .map((ans, idx) => ({ ans, idx }))
      .filter(({ ans }) => {
        const ok = ans.selectedIndex === ans.question.correctIndex;
        const blank = ans.selectedIndex === YDS_BLANK_OPTION;
        if (reviewFilter === 'CORRECT') return ok;
        if (reviewFilter === 'BLANK') return blank;
        if (reviewFilter === 'WRONG') return !ok && !blank;
        return true;
      });
  }, [finishedAnswers, reviewFilter]);

  const handleFinish = async () => {
    const answers: YdsAnswer[] = questions.map((q, i) => ({
      question: q,
      selectedIndex: selections[i] ?? YDS_BLANK_OPTION,
    }));
    setFinishedAnswers(answers);
    await saveYdsExamResult(sizeKey, answers);
  };

  if (questions.length === 0) {
    return (
      <>
        <Stack.Screen options={{ title: 'YDS Deneme Sınavı' }} />
        <View style={[styles.empty, { backgroundColor: palette.background }]}>
          <Text style={[styles.emptyText, { color: palette.text }]}>
            Deneme oluşturulamadı. Önce en az 5 kelime çalışın.
          </Text>
          <Pressable
            onPress={() => router.back()}
            style={[styles.primaryBtn, { backgroundColor: studyColor.container }]}
          >
            <Text style={[styles.primaryBtnText, { color: studyColor.content }]}>Geri Dön</Text>
          </Pressable>
        </View>
      </>
    );
  }

  // Başlangıç Özet Ekranı (Konu ve Soru Dağılımı)
  if (!started && !finishedAnswers) {
    return (
      <>
        <Stack.Screen options={{ title: `${sizeMeta.label} Önizleme` }} />
        <ScrollView
          contentContainerStyle={styles.container}
          style={{ flex: 1, backgroundColor: palette.background }}
        >
          <View
            style={[
              styles.card,
              { backgroundColor: palette.highlightBg, borderColor: palette.highlightBorder },
            ]}
          >
            <Text style={[styles.sectionTag, { color: palette.highlightBorder }]}>
              Sınav Önizleme
            </Text>
            <Text style={[styles.previewTitle, { color: palette.text }]}>
              {sizeMeta.label} ({questions.length} Soru)
            </Text>
            <Text style={[styles.previewDesc, { color: palette.textMuted }]}>
              Sınav sırasında doğru/yanlış veya çözüm gösterilmez. Sınavı bitirdiğinde tüm
              soruların çözümlerini, tam Türkçe çevirilerini, püf noktalarını ve ilgili kelime/gramer
              kartlarını topluca inceleyebilirsin.
            </Text>
          </View>

          <View
            style={[
              styles.card,
              { backgroundColor: palette.surface, borderColor: palette.border },
            ]}
          >
            <Text style={[styles.breakdownTitle, { color: palette.text }]}>
              Konu ve Soru Dağılımı
            </Text>
            {sectionBreakdown.map((row) => (
              <View
                key={row.section}
                style={[
                  styles.breakdownRow,
                  { backgroundColor: palette.surfaceVariant, borderColor: palette.border },
                ]}
              >
                <Text style={[styles.breakdownLabel, { color: palette.text }]}>{row.label}</Text>
                <View style={[styles.countPill, { backgroundColor: palette.highlightBg }]}>
                  <Text style={[styles.countPillText, { color: palette.highlightBorder }]}>
                    {row.count} soru
                  </Text>
                </View>
              </View>
            ))}
          </View>

          <Pressable
            onPress={() => setStarted(true)}
            style={[styles.primaryBtn, { backgroundColor: examColor.container }]}
          >
            <Text style={[styles.primaryBtnText, { color: examColor.content }]}>
              Sınavı Başlat →
            </Text>
          </Pressable>
        </ScrollView>
      </>
    );
  }

  // Toplu Çözüm İncelemesi (Sınav bitince)
  if (finishedAnswers && summary) {
    return (
      <>
        <Stack.Screen options={{ title: 'Toplu Çözüm İncelemesi' }} />
        <ScrollView
          contentContainerStyle={styles.container}
          style={{ flex: 1, backgroundColor: palette.background }}
        >
          <View
            style={[
              styles.card,
              { backgroundColor: palette.surface, borderColor: palette.border },
            ]}
          >
            <Text style={[styles.scoreHeadline, { color: palette.primary }]}>%{summary.pct}</Text>
            <Text style={[styles.scoreSub, { color: palette.textMuted }]}>
              Doğru: {summary.correct} • Yanlış: {summary.wrong} • Boş: {summary.blank}
            </Text>
            <Pressable
              onPress={() => router.replace('/exams')}
              style={[styles.primaryBtn, { backgroundColor: studyColor.container }]}
            >
              <Text style={[styles.primaryBtnText, { color: studyColor.content }]}>
                Sınavlar Merkezine Dön
              </Text>
            </Pressable>
          </View>

          {/* Filtre Çipleri */}
          <View style={styles.chipRow}>
            {(
              [
                ['ALL', `Tümü (${finishedAnswers.length})`],
                ['WRONG', `Yanlış (${summary.wrong})`],
                ['BLANK', `Boş (${summary.blank})`],
                ['CORRECT', `Doğru (${summary.correct})`],
              ] as [FilterKind, string][]
            ).map(([key, label]) => {
              const active = reviewFilter === key;
              return (
                <Pressable
                  key={key}
                  onPress={() => setReviewFilter(key)}
                  style={[
                    styles.filterChip,
                    {
                      backgroundColor: active ? palette.primary : palette.surface,
                      borderColor: active ? palette.primary : palette.border,
                    },
                  ]}
                >
                  <Text
                    style={[
                      styles.filterChipText,
                      { color: active ? palette.onPrimary : palette.text },
                    ]}
                  >
                    {label}
                  </Text>
                </Pressable>
              );
            })}
          </View>

          {filteredReview.map(({ ans, idx }) => {
            const q = ans.question;
            const isCorrect = ans.selectedIndex === q.correctIndex;
            const isBlank = ans.selectedIndex === YDS_BLANK_OPTION;
            const borderColor = isCorrect
              ? palette.correctGreen
              : isBlank
                ? palette.border
                : wrongColor.container;
            const linkedWordIds = Array.from(
              new Set([...(q.wordIds ?? []), ...(q.wordId ? [q.wordId] : [])]),
            );
            const linkedGrammarIds = Array.from(new Set(q.grammarTopicIds ?? []));

            return (
              <View
                key={`${q.id}-${idx}`}
                style={[styles.card, { backgroundColor: palette.surface, borderColor }]}
              >
                <Text style={[styles.sectionTag, { color: palette.primary }]}>
                  Soru {idx + 1} • {YDS_SECTION_LABELS[q.section].label}
                </Text>
                {q.passageText ? (
                  <View
                    style={[
                      styles.passageMini,
                      { backgroundColor: palette.surfaceVariant, borderColor: palette.border },
                    ]}
                  >
                    {q.passageTitle ? (
                      <Text style={[styles.passageTitle, { color: palette.text }]}>
                        {q.passageTitle}
                      </Text>
                    ) : null}
                    <Text style={[styles.passageMiniText, { color: palette.textMuted }]}>
                      {q.passageText}
                    </Text>
                  </View>
                ) : null}
                <Text style={[styles.prompt, { color: palette.text }]}>{q.prompt}</Text>
                <Text style={[styles.reviewLine, { color: palette.correctGreen }]}>
                  ✓ Doğru: {YDS_OPTION_LETTERS[q.correctIndex]}) {q.options[q.correctIndex]}
                </Text>
                {!isCorrect && (
                  <Text
                    style={[
                      styles.reviewLine,
                      { color: isBlank ? palette.textMuted : wrongColor.container },
                    ]}
                  >
                    {isBlank
                      ? '○ Boş bırakıldı'
                      : `✗ Senin cevabın: ${YDS_OPTION_LETTERS[ans.selectedIndex]}) ${q.options[ans.selectedIndex]}`}
                  </Text>
                )}

                {q.sentenceTr ? (
                  <View
                    style={[
                      styles.infoBox,
                      { backgroundColor: palette.surfaceVariant, borderColor: palette.border },
                    ]}
                  >
                    <Text style={[styles.infoLabel, { color: palette.textMuted }]}>
                      Tam Türkçe Çeviri
                    </Text>
                    <Text style={[styles.infoBody, { color: palette.text }]}>{q.sentenceTr}</Text>
                  </View>
                ) : null}

                {q.explanation ? (
                  <Text style={[styles.explanation, { color: palette.text }]}>{q.explanation}</Text>
                ) : null}

                {q.tips ? (
                  <View
                    style={[
                      styles.infoBox,
                      { backgroundColor: palette.tacticBg, borderColor: palette.tacticBorder },
                    ]}
                  >
                    <Text style={[styles.infoLabel, { color: palette.tacticHeader }]}>
                      ★ Püf Noktası / İpucu
                    </Text>
                    <Text style={[styles.infoBody, { color: palette.tacticText }]}>{q.tips}</Text>
                  </View>
                ) : null}

                {(linkedWordIds.length > 0 || linkedGrammarIds.length > 0) && (
                  <View style={styles.linkRow}>
                    {linkedWordIds.map((wid) => {
                      const w = getWordById(wid);
                      if (!w) return null;
                      return (
                        <Pressable
                          key={`w-${wid}`}
                          onPress={() => router.push(`/word/${wid}` as Href)}
                          style={[
                            styles.linkChip,
                            {
                              backgroundColor: palette.highlightBg,
                              borderColor: palette.highlightBorder,
                            },
                          ]}
                        >
                          <Text style={[styles.linkChipText, { color: palette.highlightBorder }]}>
                            Kelime: {w.word} →
                          </Text>
                        </Pressable>
                      );
                    })}
                    {linkedGrammarIds.map((gid) => {
                      const g = getGrammarTopicById(gid);
                      if (!g) return null;
                      return (
                        <Pressable
                          key={`g-${gid}`}
                          onPress={() => router.push(`/grammar/${encodeURIComponent(gid)}` as Href)}
                          style={[
                            styles.linkChip,
                            {
                              backgroundColor: grammarColor.container,
                              borderColor: grammarColor.container,
                            },
                          ]}
                        >
                          <Text style={[styles.linkChipText, { color: grammarColor.content }]}>
                            Gramer: {g.title} →
                          </Text>
                        </Pressable>
                      );
                    })}
                  </View>
                )}
              </View>
            );
          })}
        </ScrollView>
      </>
    );
  }

  return (
    <>
      <Stack.Screen options={{ title: `YDS Deneme (${index + 1}/${questions.length})` }} />
      <ScrollView
        contentContainerStyle={styles.container}
        style={{ flex: 1, backgroundColor: palette.background }}
      >
        <Text style={[styles.sectionTag, { color: examColor.container }]}>
          {YDS_SECTION_LABELS[current.section].label} • Soru {index + 1} / {questions.length}
        </Text>

        {current.passageText ? (
          <View
            style={[
              styles.passageCard,
              { backgroundColor: palette.surfaceVariant, borderColor: palette.border },
            ]}
          >
            {current.passageTitle ? (
              <Text style={[styles.passageTitle, { color: palette.text }]}>
                {current.passageTitle}
              </Text>
            ) : null}
            <Text style={[styles.passageText, { color: palette.text }]}>
              {current.passageText}
            </Text>
          </View>
        ) : null}

        <View
          style={[
            styles.card,
            { backgroundColor: palette.surface, borderColor: palette.border },
          ]}
        >
          <Text style={[styles.prompt, { color: palette.text }]}>{current.prompt}</Text>
        </View>

        <View style={styles.options}>
          {current.options.map((opt, optIdx) => {
            const active = selected === optIdx;
            return (
              <Pressable
                key={optIdx}
                onPress={() => setSelections((prev) => ({ ...prev, [index]: optIdx }))}
                style={[
                  styles.optionBtn,
                  {
                    backgroundColor: active ? palette.highlightBg : palette.surface,
                    borderColor: active ? palette.highlightBorder : palette.border,
                    borderWidth: active ? 2 : 1,
                  },
                ]}
              >
                <Text
                  style={[
                    styles.optionText,
                    { color: active ? palette.highlightBorder : palette.text },
                  ]}
                >
                  {YDS_OPTION_LETTERS[optIdx]}) {opt}
                </Text>
              </Pressable>
            );
          })}
        </View>

        <Pressable
          onPress={() => setSelections((prev) => ({ ...prev, [index]: YDS_BLANK_OPTION }))}
          style={[
            styles.blankBtn,
            { backgroundColor: palette.surfaceVariant, borderColor: palette.border },
          ]}
        >
          <Text style={[styles.blankText, { color: palette.textMuted }]}>
            {selected === YDS_BLANK_OPTION ? '○ Boş Bırakıldı' : 'Boş Bırak'}
          </Text>
        </Pressable>

        <View style={styles.navRow}>
          <Pressable
            disabled={index === 0}
            onPress={() => setIndex((i) => Math.max(0, i - 1))}
            style={[
              styles.navBtn,
              {
                backgroundColor: palette.surface,
                borderColor: palette.border,
                opacity: index === 0 ? 0.45 : 1,
              },
            ]}
          >
            <Text style={[styles.navBtnText, { color: palette.text }]}>← Önceki</Text>
          </Pressable>

          {index < questions.length - 1 ? (
            <Pressable
              onPress={() => setIndex((i) => i + 1)}
              style={[styles.navBtnPrimary, { backgroundColor: studyColor.container }]}
            >
              <Text style={[styles.navBtnText, { color: studyColor.content }]}>Sonraki →</Text>
            </Pressable>
          ) : (
            <Pressable
              onPress={() => void handleFinish()}
              style={[styles.navBtnPrimary, { backgroundColor: examColor.container }]}
            >
              <Text style={[styles.navBtnText, { color: examColor.content }]}>
                Sınavı Bitir ✓
              </Text>
            </Pressable>
          )}
        </View>
      </ScrollView>
    </>
  );
}

const styles = StyleSheet.create({
  container: { padding: 18, gap: 12, paddingBottom: 32 },
  empty: { flex: 1, padding: 24, alignItems: 'center', justifyContent: 'center', gap: 14 },
  emptyText: { fontSize: 16, textAlign: 'center' },
  sectionTag: { fontSize: 12, fontWeight: '800', textTransform: 'uppercase', letterSpacing: 0.5 },
  previewTitle: { fontSize: 22, fontWeight: '800' },
  previewDesc: { fontSize: 14, lineHeight: 20 },
  breakdownTitle: { fontSize: 16, fontWeight: '800' },
  breakdownRow: {
    borderWidth: 1,
    borderRadius: 10,
    paddingHorizontal: 12,
    paddingVertical: 10,
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  breakdownLabel: { fontSize: 14, fontWeight: '600', flex: 1 },
  countPill: { borderRadius: 999, paddingHorizontal: 10, paddingVertical: 4 },
  countPillText: { fontSize: 12, fontWeight: '800' },
  passageCard: { borderWidth: 1, borderRadius: 14, padding: 14, gap: 6 },
  passageMini: { borderWidth: 1, borderRadius: 10, padding: 10, gap: 4 },
  passageMiniText: { fontSize: 13, lineHeight: 19 },
  passageTitle: { fontSize: 15, fontWeight: '800' },
  passageText: { fontSize: 14, lineHeight: 21 },
  card: { borderWidth: 1, borderRadius: 14, padding: 16, gap: 8 },
  prompt: { fontSize: 16, fontWeight: '600', lineHeight: 23 },
  options: { gap: 8 },
  optionBtn: { borderWidth: 1, borderRadius: 12, padding: 14 },
  optionText: { fontSize: 15, fontWeight: '600', lineHeight: 21 },
  blankBtn: { borderWidth: 1, borderRadius: 10, paddingVertical: 10, alignItems: 'center' },
  blankText: { fontSize: 13, fontWeight: '600' },
  navRow: { flexDirection: 'row', gap: 10, marginTop: 4 },
  navBtn: {
    flex: 1,
    borderWidth: 1,
    borderRadius: 12,
    paddingVertical: 14,
    alignItems: 'center',
  },
  navBtnPrimary: { flex: 1.3, borderRadius: 12, paddingVertical: 14, alignItems: 'center' },
  navBtnText: { fontSize: 15, fontWeight: '700' },
  scoreHeadline: { fontSize: 38, fontWeight: '900', textAlign: 'center' },
  scoreSub: { fontSize: 14, fontWeight: '600', textAlign: 'center' },
  primaryBtn: { borderRadius: 12, paddingVertical: 14, paddingHorizontal: 18, alignItems: 'center' },
  primaryBtnText: { fontSize: 15, fontWeight: '700' },
  chipRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 6 },
  filterChip: { borderWidth: 1, borderRadius: 999, paddingHorizontal: 11, paddingVertical: 6 },
  filterChipText: { fontSize: 12, fontWeight: '700' },
  reviewLine: { fontSize: 14, fontWeight: '700' },
  explanation: { fontSize: 13, lineHeight: 19 },
  infoBox: { borderWidth: 1, borderRadius: 10, padding: 10, gap: 4 },
  infoLabel: { fontSize: 12, fontWeight: '800' },
  infoBody: { fontSize: 13, lineHeight: 19 },
  linkRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 6, marginTop: 4 },
  linkChip: { borderWidth: 1, borderRadius: 999, paddingHorizontal: 10, paddingVertical: 5 },
  linkChipText: { fontSize: 12, fontWeight: '700' },
});
