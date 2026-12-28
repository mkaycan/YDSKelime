import { Stack, useLocalSearchParams, useRouter, type Href } from 'expo-router';
import React, { useMemo, useState } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { useAppTheme } from '@/context/ThemeContext';
import { getGrammarTopicById } from '@/domain/grammar';
import { YDS_OPTION_LETTERS } from '@/domain/ydsExam';
import { getGrammarQuizzes } from '@/lib/catalog';
import { getActionColor } from '@/theme/colors';

export default function GrammarCategoryQuizScreen() {
  const router = useRouter();
  const { category } = useLocalSearchParams<{ category?: string }>();
  const { palette } = useAppTheme();
  const grammarColor = getActionColor('GRAMMAR', palette.isDark);
  const wrongColor = getActionColor('WRONG', palette.isDark);

  const questions = useMemo(() => {
    const all = getGrammarQuizzes();
    if (!category) return all.slice(0, 5);
    return all.filter((q) => q.category === category);
  }, [category]);

  const [index, setIndex] = useState(0);
  const [selected, setSelected] = useState<number | null>(null);
  const [correctCount, setCorrectCount] = useState(0);
  const [finished, setFinished] = useState(false);

  if (questions.length === 0) {
    return (
      <>
        <Stack.Screen options={{ title: 'Gramer Quizi' }} />
        <View style={[styles.empty, { backgroundColor: palette.background }]}>
          <Text style={[styles.emptyText, { color: palette.text }]}>
            Bu başlık için henüz quiz sorusu bulunamadı.
          </Text>
          <Pressable
            onPress={() => router.back()}
            style={[styles.btn, { backgroundColor: grammarColor.container }]}
          >
            <Text style={[styles.btnText, { color: grammarColor.content }]}>Geri Dön</Text>
          </Pressable>
        </View>
      </>
    );
  }

  if (finished) {
    const pct = Math.round((correctCount * 100) / questions.length);
    return (
      <>
        <Stack.Screen options={{ title: `${category ?? 'Gramer'} Quiz Sonucu` }} />
        <View style={[styles.empty, { backgroundColor: palette.background }]}>
          <Text style={[styles.score, { color: palette.primary }]}>%{pct}</Text>
          <Text style={[styles.emptyText, { color: palette.text }]}>
            {category}: {correctCount} / {questions.length} doğru
          </Text>
          <Pressable
            onPress={() => router.replace('/grammar' as Href)}
            style={[styles.btn, { backgroundColor: grammarColor.container }]}
          >
            <Text style={[styles.btnText, { color: grammarColor.content }]}>
              Gramer Listesine Dön
            </Text>
          </Pressable>
        </View>
      </>
    );
  }

  const q = questions[index];
  const answered = selected !== null;
  const linkedTopic = q.grammarTopicId ? getGrammarTopicById(q.grammarTopicId) : undefined;

  const choose = (optIdx: number) => {
    if (answered) return;
    setSelected(optIdx);
    if (optIdx === q.correctIndex) {
      setCorrectCount((c) => c + 1);
    }
  };

  const next = () => {
    if (index + 1 < questions.length) {
      setIndex((i) => i + 1);
      setSelected(null);
    } else {
      setFinished(true);
    }
  };

  return (
    <>
      <Stack.Screen
        options={{ title: `${category ?? 'Gramer'} Quizi (${index + 1}/${questions.length})` }}
      />
      <ScrollView
        style={{ flex: 1, backgroundColor: palette.background }}
        contentContainerStyle={styles.container}
      >
        <Text style={[styles.tag, { color: palette.highlightBorder }]}>
          {q.category} • Soru {index + 1} / {questions.length}
        </Text>

        <View
          style={[
            styles.card,
            { backgroundColor: palette.surface, borderColor: palette.border },
          ]}
        >
          <Text style={[styles.prompt, { color: palette.text }]}>{q.prompt}</Text>
        </View>

        <View style={styles.options}>
          {q.options.map((opt, optIdx) => {
            const isRight = answered && optIdx === q.correctIndex;
            const isWrong = answered && selected === optIdx && optIdx !== q.correctIndex;
            const bg = isRight
              ? palette.highlightBg
              : isWrong
                ? palette.trapBg
                : palette.surface;
            const border = isRight
              ? palette.correctGreen
              : isWrong
                ? wrongColor.container
                : palette.border;
            const txtColor = isRight
              ? palette.correctGreen
              : isWrong
                ? wrongColor.container
                : palette.text;

            return (
              <Pressable
                key={optIdx}
                disabled={answered}
                onPress={() => choose(optIdx)}
                style={[styles.optionBtn, { backgroundColor: bg, borderColor: border }]}
              >
                <Text style={[styles.optionText, { color: txtColor }]}>
                  {YDS_OPTION_LETTERS[optIdx]}) {opt}
                  {isRight ? ' ✓' : isWrong ? ' ✗' : ''}
                </Text>
              </Pressable>
            );
          })}
        </View>

        {answered ? (
          <View
            style={[
              styles.card,
              { backgroundColor: palette.surface, borderColor: palette.border },
            ]}
          >
            {q.sentenceTr ? (
              <Text style={[styles.body, { color: palette.textMuted, fontStyle: 'italic' }]}>
                {q.sentenceTr}
              </Text>
            ) : null}
            {q.explanation ? (
              <Text style={[styles.body, { color: palette.text }]}>{q.explanation}</Text>
            ) : null}
            {q.tips ? (
              <View
                style={[
                  styles.tipBox,
                  { backgroundColor: palette.tacticBg, borderColor: palette.tacticBorder },
                ]}
              >
                <Text style={[styles.tipText, { color: palette.tacticText }]}>★ {q.tips}</Text>
              </View>
            ) : null}
            {linkedTopic ? (
              <Pressable
                onPress={() =>
                  router.push(`/grammar/${encodeURIComponent(linkedTopic.id)}` as Href)
                }
                style={[
                  styles.topicLink,
                  { backgroundColor: palette.highlightBg, borderColor: palette.highlightBorder },
                ]}
              >
                <Text style={[styles.topicLinkText, { color: palette.highlightBorder }]}>
                  İlgili Gramer Kartı: {linkedTopic.title} →
                </Text>
              </Pressable>
            ) : null}

            <Pressable
              onPress={next}
              style={[styles.btn, { backgroundColor: grammarColor.container }]}
            >
              <Text style={[styles.btnText, { color: grammarColor.content }]}>
                {index + 1 < questions.length ? 'Sonraki Soru →' : 'Quizi Bitir ✓'}
              </Text>
            </Pressable>
          </View>
        ) : null}
      </ScrollView>
    </>
  );
}

const styles = StyleSheet.create({
  container: { padding: 18, gap: 12, paddingBottom: 32 },
  empty: { flex: 1, padding: 24, alignItems: 'center', justifyContent: 'center', gap: 14 },
  emptyText: { fontSize: 16, fontWeight: '700', textAlign: 'center' },
  score: { fontSize: 42, fontWeight: '900' },
  tag: { fontSize: 12, fontWeight: '800', textTransform: 'uppercase' },
  card: { borderWidth: 1, borderRadius: 14, padding: 16, gap: 10 },
  prompt: { fontSize: 16, fontWeight: '600', lineHeight: 23 },
  options: { gap: 8 },
  optionBtn: { borderWidth: 1.5, borderRadius: 12, padding: 14 },
  optionText: { fontSize: 15, fontWeight: '600', lineHeight: 21 },
  body: { fontSize: 14, lineHeight: 20 },
  tipBox: { borderWidth: 1, borderRadius: 10, padding: 10 },
  tipText: { fontSize: 13, fontWeight: '600', lineHeight: 19 },
  topicLink: { borderWidth: 1, borderRadius: 10, paddingHorizontal: 12, paddingVertical: 8 },
  topicLinkText: { fontSize: 13, fontWeight: '700' },
  btn: { borderRadius: 12, paddingVertical: 14, paddingHorizontal: 20, alignItems: 'center' },
  btnText: { fontSize: 15, fontWeight: '800' },
});
