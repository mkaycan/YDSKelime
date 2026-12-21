import { Stack, useLocalSearchParams, useRouter } from 'expo-router';
import React, { useMemo, useRef, useState } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { useAppData } from '@/context/AppDataContext';
import { useAppTheme } from '@/context/ThemeContext';
import { shuffle } from '@/domain/studyRules';
import {
  scorePercent,
  YDS_BLANK_OPTION,
  YDS_OPTION_LETTERS,
  YDS_SECTION_LABELS,
  YdsExamGenerator,
  type YdsAnswer,
  type YdsExamSizeKey,
  type YdsQuestion,
} from '@/domain/ydsExam';
import { getYdsBank } from '@/lib/catalog';
import { getActionColor } from '@/theme/colors';

export default function YdsExamScreen() {
  const router = useRouter();
  const params = useLocalSearchParams<{ size?: string; recycle?: string; replay?: string }>();
  const { palette } = useAppTheme();
  const { studiedWords, ydsUsageMap, saveYdsExamResult, getYdsExamById } = useAppData();

  const sizeKey = (params.size as YdsExamSizeKey) || 'MINI';
  const allowRecycle = params.recycle === '1';
  const replayId = Number(params.replay) > 0 ? Number(params.replay) : undefined;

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

  const [index, setIndex] = useState(0);
  const [selections, setSelections] = useState<Record<number, number>>({});
  const [finishedAnswers, setFinishedAnswers] = useState<YdsAnswer[] | null>(null);

  const examColor = getActionColor('EXAM', palette.isDark);
  const studyColor = getActionColor('NEW_STUDY', palette.isDark);
  const wrongColor = getActionColor('WRONG', palette.isDark);

  const current = questions[index];
  const selected = selections[index] ?? YDS_BLANK_OPTION;

  const summary = useMemo(() => {
    if (!finishedAnswers) return null;
    const correct = finishedAnswers.filter((a) => a.selectedIndex === a.question.correctIndex).length;
    const blank = finishedAnswers.filter((a) => a.selectedIndex === YDS_BLANK_OPTION).length;
    const wrong = finishedAnswers.length - correct - blank;
    return {
      correct,
      wrong,
      blank,
      pct: scorePercent(correct, finishedAnswers.length),
    };
  }, [finishedAnswers]);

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

  if (finishedAnswers && summary) {
    return (
      <>
        <Stack.Screen options={{ title: 'YDS Deneme Sonucu' }} />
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

          {finishedAnswers.map((ans, i) => {
            const isCorrect = ans.selectedIndex === ans.question.correctIndex;
            const isBlank = ans.selectedIndex === YDS_BLANK_OPTION;
            const borderColor = isCorrect
              ? palette.correctGreen
              : isBlank
                ? palette.border
                : wrongColor.container;
            return (
              <View
                key={`${ans.question.id}-${i}`}
                style={[styles.card, { backgroundColor: palette.surface, borderColor }]}
              >
                <Text style={[styles.sectionTag, { color: palette.primary }]}>
                  Soru {i + 1} • {YDS_SECTION_LABELS[ans.question.section].shortLabel}
                </Text>
                <Text style={[styles.prompt, { color: palette.text }]}>{ans.question.prompt}</Text>
                <Text style={[styles.reviewLine, { color: palette.correctGreen }]}>
                  Doğru: {YDS_OPTION_LETTERS[ans.question.correctIndex]}){' '}
                  {ans.question.options[ans.question.correctIndex]}
                </Text>
                {!isCorrect && (
                  <Text
                    style={[
                      styles.reviewLine,
                      { color: isBlank ? palette.textMuted : wrongColor.container },
                    ]}
                  >
                    Senin cevabın:{' '}
                    {isBlank
                      ? 'Boş bırakıldı'
                      : `${YDS_OPTION_LETTERS[ans.selectedIndex]}) ${ans.question.options[ans.selectedIndex]}`}
                  </Text>
                )}
                {ans.question.explanation ? (
                  <Text style={[styles.explanation, { color: palette.textMuted }]}>
                    {ans.question.explanation}
                  </Text>
                ) : null}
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
            <Text style={[styles.passageText, { color: palette.text }]}>{current.passageText}</Text>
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
                    backgroundColor: active ? examColor.container : palette.surface,
                    borderColor: active ? examColor.container : palette.border,
                  },
                ]}
              >
                <Text
                  style={[
                    styles.optionText,
                    { color: active ? examColor.content : palette.text },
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
  container: { padding: 18, gap: 12 },
  empty: { flex: 1, padding: 24, alignItems: 'center', justifyContent: 'center', gap: 14 },
  emptyText: { fontSize: 16, textAlign: 'center' },
  sectionTag: { fontSize: 12, fontWeight: '800', textTransform: 'uppercase', letterSpacing: 0.5 },
  passageCard: { borderWidth: 1, borderRadius: 14, padding: 14, gap: 6 },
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
  reviewLine: { fontSize: 14, fontWeight: '700' },
  explanation: { fontSize: 13, lineHeight: 19 },
});
