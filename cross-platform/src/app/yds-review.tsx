import { Stack, useLocalSearchParams, useRouter, type Href } from 'expo-router';
import React, { useMemo, useState } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { useAppData } from '@/context/AppDataContext';
import { useAppTheme } from '@/context/ThemeContext';
import { getGrammarTopicById } from '@/domain/grammar';
import {
  YDS_BLANK_OPTION,
  YDS_OPTION_LETTERS,
  YDS_SECTION_LABELS,
  YDS_SECTION_ORDER,
} from '@/domain/ydsExam';
import { getActionColor } from '@/theme/colors';

type FilterKind = 'ALL' | 'WRONG' | 'BLANK' | 'CORRECT';

export default function YdsExamReviewScreen() {
  const router = useRouter();
  const params = useLocalSearchParams<{ id?: string }>();
  const { palette } = useAppTheme();
  const { getYdsExamById, getWordById } = useAppData();

  const examId = Number(params.id);
  const record = Number.isFinite(examId) ? getYdsExamById(examId) : undefined;
  const [filter, setFilter] = useState<FilterKind>('ALL');

  const examColor = getActionColor('EXAM', palette.isDark);
  const wrongColor = getActionColor('WRONG', palette.isDark);
  const grammarColor = getActionColor('GRAMMAR', palette.isDark);

  const sections = useMemo(() => {
    if (!record) return [];
    return YDS_SECTION_ORDER.map((sec) => {
      const list = record.answers.filter((a) => a.question.section === sec);
      if (list.length === 0) return null;
      const ok = list.filter((a) => a.selectedIndex === a.question.correctIndex).length;
      const blank = list.filter((a) => a.selectedIndex === YDS_BLANK_OPTION).length;
      return { sec, total: list.length, ok, wrong: list.length - ok - blank, blank };
    }).filter((x): x is NonNullable<typeof x> => x !== null);
  }, [record]);

  const filteredAnswers = useMemo(() => {
    if (!record) return [];
    return record.answers
      .map((ans, idx) => ({ ans, idx }))
      .filter(({ ans }) => {
        const ok = ans.selectedIndex === ans.question.correctIndex;
        const blank = ans.selectedIndex === YDS_BLANK_OPTION;
        if (filter === 'CORRECT') return ok;
        if (filter === 'BLANK') return blank;
        if (filter === 'WRONG') return !ok && !blank;
        return true;
      });
  }, [record, filter]);

  if (!record) {
    return (
      <>
        <Stack.Screen options={{ title: 'Deneme İnceleme' }} />
        <View style={[styles.empty, { backgroundColor: palette.background }]}>
          <Text style={[styles.emptyText, { color: palette.text }]}>
            Kayıtlı deneme bulunamadı.
          </Text>
        </View>
      </>
    );
  }

  return (
    <>
      <Stack.Screen options={{ title: `Deneme İnceleme (%${record.scorePercent})` }} />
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
          <View style={styles.rowBetween}>
            <View>
              <Text style={[styles.score, { color: palette.primary }]}>
                %{record.scorePercent}
              </Text>
              <Text style={[styles.sub, { color: palette.textMuted }]}>
                {new Date(record.createdAt).toLocaleString('tr-TR')} • {record.sizeName}
              </Text>
            </View>
            <Pressable
              onPress={() =>
                router.push({
                  pathname: '/yds-exam',
                  params: { size: record.sizeName, replay: String(record.id) },
                })
              }
              style={[styles.replayBtn, { backgroundColor: examColor.container }]}
            >
              <Text style={[styles.replayText, { color: examColor.content }]}>
                Yeniden Çöz ↻
              </Text>
            </Pressable>
          </View>

          <Text style={[styles.counts, { color: palette.text }]}>
            Doğru: {record.correctCount} • Yanlış: {record.wrongCount} • Boş: {record.blankCount}
          </Text>

          {/* 6 Bölüm Dağılımı */}
          <View style={styles.secGrid}>
            {sections.map((s) => (
              <View
                key={s.sec}
                style={[styles.secRow, { backgroundColor: palette.surfaceVariant }]}
              >
                <Text style={[styles.secName, { color: palette.text }]}>
                  {YDS_SECTION_LABELS[s.sec].shortLabel}
                </Text>
                <Text style={[styles.secStat, { color: palette.textMuted }]}>
                  ✓{s.ok} ✗{s.wrong} ○{s.blank} / {s.total}
                </Text>
              </View>
            ))}
          </View>
        </View>

        {/* Filtre Çipleri */}
        <View style={styles.chipRow}>
          {(
            [
              ['ALL', `Tümü (${record.answers.length})`],
              ['WRONG', `Yanlış (${record.wrongCount})`],
              ['BLANK', `Boş (${record.blankCount})`],
              ['CORRECT', `Doğru (${record.correctCount})`],
            ] as [FilterKind, string][]
          ).map(([key, label]) => {
            const active = filter === key;
            return (
              <Pressable
                key={key}
                onPress={() => setFilter(key)}
                style={[
                  styles.chip,
                  {
                    backgroundColor: active ? palette.primary : palette.surface,
                    borderColor: active ? palette.primary : palette.border,
                  },
                ]}
              >
                <Text
                  style={[styles.chipText, { color: active ? palette.onPrimary : palette.text }]}
                >
                  {label}
                </Text>
              </Pressable>
            );
          })}
        </View>

        {filteredAnswers.map(({ ans, idx }) => {
          const q = ans.question;
          const ok = ans.selectedIndex === q.correctIndex;
          const blank = ans.selectedIndex === YDS_BLANK_OPTION;
          const border = ok
            ? palette.correctGreen
            : blank
              ? palette.border
              : wrongColor.container;
          const linkedWordIds = Array.from(
            new Set([...(q.wordIds ?? []), ...(q.wordId ? [q.wordId] : [])]),
          );
          const linkedGrammarIds = Array.from(new Set(q.grammarTopicIds ?? []));

          return (
            <View
              key={`${q.id}-${idx}`}
              style={[styles.card, { backgroundColor: palette.surface, borderColor: border }]}
            >
              <Text style={[styles.tag, { color: palette.primary }]}>
                Soru {idx + 1} • {YDS_SECTION_LABELS[q.section].label}
              </Text>
              {q.passageText ? (
                <Text style={[styles.passage, { color: palette.textMuted }]}>
                  {q.passageText}
                </Text>
              ) : null}
              <Text style={[styles.prompt, { color: palette.text }]}>{q.prompt}</Text>
              {q.options.map((opt, oIdx) => {
                const isRight = oIdx === q.correctIndex;
                const isChosen = oIdx === ans.selectedIndex;
                const color = isRight
                  ? palette.correctGreen
                  : isChosen
                    ? wrongColor.container
                    : palette.textMuted;
                return (
                  <Text
                    key={oIdx}
                    style={[
                      styles.optLine,
                      { color, fontWeight: isRight || isChosen ? '700' : '400' },
                    ]}
                  >
                    {YDS_OPTION_LETTERS[oIdx]}) {opt}
                    {isRight ? ' ✓' : isChosen ? ' ✗' : ''}
                  </Text>
                );
              })}
              {blank && (
                <Text style={[styles.optLine, { color: palette.textMuted, fontWeight: '700' }]}>
                  ○ Boş bırakıldı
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
                <Text style={[styles.exp, { color: palette.text }]}>{q.explanation}</Text>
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

const styles = StyleSheet.create({
  container: { padding: 18, gap: 12, paddingBottom: 32 },
  empty: { flex: 1, padding: 24, alignItems: 'center', justifyContent: 'center' },
  emptyText: { fontSize: 16, fontWeight: '700' },
  card: { borderWidth: 1, borderRadius: 14, padding: 15, gap: 8 },
  rowBetween: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: 8 },
  score: { fontSize: 32, fontWeight: '900' },
  sub: { fontSize: 12 },
  counts: { fontSize: 14, fontWeight: '700' },
  replayBtn: { borderRadius: 10, paddingHorizontal: 14, paddingVertical: 10 },
  replayText: { fontSize: 13, fontWeight: '700' },
  secGrid: { gap: 6 },
  secRow: {
    borderRadius: 8,
    paddingHorizontal: 10,
    paddingVertical: 7,
    flexDirection: 'row',
    justifyContent: 'space-between',
  },
  secName: { fontSize: 13, fontWeight: '700' },
  secStat: { fontSize: 12, fontWeight: '600' },
  chipRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 6 },
  chip: { borderWidth: 1, borderRadius: 999, paddingHorizontal: 11, paddingVertical: 6 },
  chipText: { fontSize: 12, fontWeight: '700' },
  tag: { fontSize: 12, fontWeight: '800', textTransform: 'uppercase' },
  passage: { fontSize: 13, lineHeight: 19, fontStyle: 'italic' },
  prompt: { fontSize: 15, fontWeight: '700', lineHeight: 22 },
  optLine: { fontSize: 13, lineHeight: 19 },
  exp: { fontSize: 13, lineHeight: 19, marginTop: 2 },
  infoBox: { borderWidth: 1, borderRadius: 10, padding: 10, gap: 4 },
  infoLabel: { fontSize: 12, fontWeight: '800' },
  infoBody: { fontSize: 13, lineHeight: 19 },
  linkRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 6, marginTop: 4 },
  linkChip: { borderWidth: 1, borderRadius: 999, paddingHorizontal: 10, paddingVertical: 5 },
  linkChipText: { fontSize: 12, fontWeight: '700' },
});
