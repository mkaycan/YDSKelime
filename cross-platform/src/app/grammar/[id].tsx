import AsyncStorage from '@react-native-async-storage/async-storage';
import { Stack, useLocalSearchParams, useRouter, type Href } from 'expo-router';
import React, { useEffect, useMemo, useState } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { useAppTheme } from '@/context/ThemeContext';
import {
  getGrammarTopicById,
  getGrammarTopics,
  type GrammarEntry,
  type GrammarExample,
} from '@/domain/grammar';
import { getGrammarQuizzes } from '@/lib/catalog';
import { useSpeaker } from '@/lib/speaker';
import { getActionColor } from '@/theme/colors';

const GRAMMAR_DONE_KEY = '@ydskelime/grammar_done_v1';

/**
 * Çift Yüzlü (Flip) YDS Gramer Çalışma Kartı (Android v5.0/v5.1 ile uyumlu):
 *  - Ön Yüz: Hafızada Kalıcı Özet, Hızlı Formüller, Detaylı Anlatım, Taktikler & ÖSYM Tuzakları
 *  - Arka Yüz: Orta Seviye Örnek Cümleler, YDS Formatında Örnek Cümleler (+ Tekil Bağlaç/Edat Tanımları)
 */
export default function GrammarDetailScreen() {
  const router = useRouter();
  const { id } = useLocalSearchParams<{ id?: string }>();
  const { palette } = useAppTheme();
  const { speak } = useSpeaker();
  const grammarColor = getActionColor('GRAMMAR', palette.isDark);
  const examColor = getActionColor('EXAM', palette.isDark);
  const wrongColor = getActionColor('WRONG', palette.isDark);

  const allTopics = useMemo(() => getGrammarTopics(), []);
  const topic = useMemo(() => getGrammarTopicById(id), [id]);
  const quizzes = useMemo(() => getGrammarQuizzes(), []);

  const [face, setFace] = useState<'FRONT' | 'BACK'>('FRONT');
  const [doneIds, setDoneIds] = useState<string[]>([]);

  useEffect(() => {
    setFace('FRONT');
    AsyncStorage.getItem(GRAMMAR_DONE_KEY)
      .then((raw) => {
        if (!raw) return;
        const parsed = JSON.parse(raw);
        if (Array.isArray(parsed)) setDoneIds(parsed);
      })
      .catch(() => {});
  }, [id]);

  if (!topic) {
    return (
      <>
        <Stack.Screen options={{ title: 'Gramer Kartı' }} />
        <View style={[styles.emptyWrap, { backgroundColor: palette.background }]}>
          <Text style={[styles.emptyText, { color: palette.text }]}>
            Gramer konusu bulunamadı.
          </Text>
          <Pressable
            onPress={() => router.replace('/grammar' as Href)}
            style={[styles.backBtn, { backgroundColor: grammarColor.container }]}
          >
            <Text style={[styles.backBtnText, { color: grammarColor.content }]}>
              Gramer Listesine Git
            </Text>
          </Pressable>
        </View>
      </>
    );
  }

  const orderStr = String(topic.order).padStart(2, '0');
  const isDone = doneIds.includes(topic.id);
  const topicIdx = allTopics.findIndex((t) => t.id === topic.id);
  const nextTopic = topicIdx >= 0 && topicIdx + 1 < allTopics.length ? allTopics[topicIdx + 1] : null;
  const sameCategoryTopics = allTopics.filter((t) => t.category === topic.category);
  const categoryDoneCount = sameCategoryTopics.filter((t) => doneIds.includes(t.id)).length;
  const hasCategoryQuiz = quizzes.some((q) => q.category === topic.category);

  const markCompleteAndAdvance = async () => {
    const nextDone = isDone ? doneIds : [...doneIds, topic.id];
    setDoneIds(nextDone);
    try {
      await AsyncStorage.setItem(GRAMMAR_DONE_KEY, JSON.stringify(nextDone));
    } catch {
      // Depolama hatası akışı durdurmaz
    }
    const allInCategoryDone = sameCategoryTopics.every((t) => nextDone.includes(t.id));
    if (allInCategoryDone && hasCategoryQuiz) {
      router.push({
        pathname: '/grammar/quiz' as Href & string,
        params: { category: topic.category },
      } as unknown as Href);
    } else if (nextTopic) {
      router.replace(`/grammar/${encodeURIComponent(nextTopic.id)}` as Href);
    }
  };

  const entriesHeading =
    topic.category === 'Prepositions'
      ? `Tekil Edat Tanımları (${topic.entries.length})`
      : `Tekil Bağlaç Tanımları (${topic.entries.length})`;

  const renderExampleCard = (ex: GrammarExample, idx: number, badge: string) => (
    <View
      key={`${badge}-${idx}`}
      style={[
        styles.card,
        { backgroundColor: palette.surface, borderColor: palette.border },
      ]}
    >
      <View style={styles.rowBetween}>
        <View style={[styles.smallBadge, { backgroundColor: palette.highlightBg }]}>
          <Text style={[styles.smallBadgeText, { color: palette.highlightBorder }]}>
            {badge} · Örnek {idx + 1}
          </Text>
        </View>
        <Pressable
          onPress={() => speak(ex.en)}
          style={[
            styles.speakBtn,
            { backgroundColor: palette.surfaceVariant, borderColor: palette.border },
          ]}
        >
          <Text style={[styles.speakText, { color: palette.primary }]}>🔊 Dinle</Text>
        </Pressable>
      </View>

      <Text style={[styles.exampleEn, { color: palette.text }]}>{ex.en}</Text>
      {ex.tr ? (
        <Text style={[styles.exampleTr, { color: palette.textMuted }]}>{ex.tr}</Text>
      ) : null}
      {ex.focus ? (
        <View
          style={[
            styles.focusBox,
            { backgroundColor: palette.tacticBg, borderColor: palette.tacticBorder },
          ]}
        >
          <Text style={[styles.focusText, { color: palette.tacticText }]}>
            Odak: {ex.focus}
          </Text>
        </View>
      ) : null}
    </View>
  );

  const renderEntryCard = (entry: GrammarEntry, idx: number) => (
    <View
      key={`entry-${idx}-${entry.term}`}
      style={[
        styles.card,
        { backgroundColor: palette.surface, borderColor: palette.border },
      ]}
    >
      <View style={styles.rowBetween}>
        <View style={[styles.termBadge, { backgroundColor: palette.highlightBg }]}>
          <Text style={[styles.termBadgeText, { color: palette.highlightBorder }]}>
            {idx + 1}. {entry.term}
          </Text>
        </View>
        {entry.exampleEn ? (
          <Pressable
            onPress={() => speak(entry.exampleEn)}
            style={[
              styles.speakBtn,
              { backgroundColor: palette.surfaceVariant, borderColor: palette.border },
            ]}
          >
            <Text style={[styles.speakText, { color: palette.primary }]}>🔊 Dinle</Text>
          </Pressable>
        ) : null}
      </View>

      <Text style={[styles.entryFn, { color: palette.text }]}>
        Anlam / İşlev: {entry.function}
      </Text>
      {entry.structure ? (
        <View
          style={[
            styles.structureBox,
            { backgroundColor: palette.surfaceVariant, borderColor: palette.border },
          ]}
        >
          <Text style={[styles.structureText, { color: palette.text }]}>
            Yapı: {entry.structure}
          </Text>
        </View>
      ) : null}
      {entry.exampleEn ? (
        <Text style={[styles.exampleEn, { color: palette.text }]}>{entry.exampleEn}</Text>
      ) : null}
      {entry.exampleTr ? (
        <Text style={[styles.exampleTr, { color: palette.textMuted }]}>{entry.exampleTr}</Text>
      ) : null}
    </View>
  );

  return (
    <>
      <Stack.Screen options={{ title: topic.title }} />
      <ScrollView
        style={{ flex: 1, backgroundColor: palette.background }}
        contentContainerStyle={styles.container}
      >
        {/* Başlık Kartı */}
        <View
          style={[
            styles.heroCard,
            { backgroundColor: palette.highlightBg, borderColor: palette.highlightBorder },
          ]}
        >
          <View style={styles.rowBetween}>
            <View style={[styles.heroBadge, { backgroundColor: grammarColor.container }]}>
              <Text style={[styles.heroBadgeText, { color: grammarColor.content }]}>
                {orderStr} · {topic.category} ({categoryDoneCount}/{sameCategoryTopics.length})
              </Text>
            </View>
            {isDone ? (
              <Text style={[styles.doneStatus, { color: palette.correctGreen }]}>
                ✓ Tamamlandı
              </Text>
            ) : null}
          </View>
          <Text style={[styles.heroTitle, { color: palette.text }]}>{topic.title}</Text>
          {topic.subtitle ? (
            <Text style={[styles.heroSubtitle, { color: palette.textMuted }]}>
              {topic.subtitle}
            </Text>
          ) : null}
        </View>

        {/* Çift Yüzlü (Flip) Sekme Anahtarı */}
        <View
          style={[
            styles.flipBar,
            { backgroundColor: palette.surfaceVariant, borderColor: palette.border },
          ]}
        >
          <Pressable
            onPress={() => setFace('FRONT')}
            style={[
              styles.flipTab,
              face === 'FRONT' && { backgroundColor: palette.primary },
            ]}
          >
            <Text
              style={[
                styles.flipTabText,
                { color: face === 'FRONT' ? palette.onPrimary : palette.text },
              ]}
            >
              Ön Yüz: Anlatım & Taktikler
            </Text>
          </Pressable>
          <Pressable
            onPress={() => setFace('BACK')}
            style={[
              styles.flipTab,
              face === 'BACK' && { backgroundColor: palette.primary },
            ]}
          >
            <Text
              style={[
                styles.flipTabText,
                { color: face === 'BACK' ? palette.onPrimary : palette.text },
              ]}
            >
              Arka Yüz: Örnekler ({topic.intermediateExamples.length + topic.ydsExamples.length})
            </Text>
          </Pressable>
        </View>

        {face === 'FRONT' ? (
          <>
            {/* 1. Hafızada Kalıcı Özet */}
            <View
              style={[
                styles.card,
                { backgroundColor: palette.surface, borderColor: palette.border },
              ]}
            >
              <Text style={[styles.sectionHeading, { color: palette.highlightBorder }]}>
                Hafızada Kalıcı Özet
              </Text>
              <Text style={[styles.bodyLarge, { color: palette.text }]}>{topic.summary}</Text>
            </View>

            {/* 2. Hızlı Formüller ve Kalıplar */}
            <View
              style={[
                styles.card,
                { backgroundColor: palette.surface, borderColor: palette.border },
              ]}
            >
              <Text style={[styles.sectionHeading, { color: palette.highlightBorder }]}>
                Hızlı Formüller ve Kalıplar
              </Text>
              {topic.keyPatterns.map((p, idx) => (
                <View
                  key={`pat-${idx}`}
                  style={[
                    styles.patternRow,
                    idx > 0 && { borderTopWidth: 1, borderTopColor: palette.border, paddingTop: 10 },
                  ]}
                >
                  <View
                    style={[
                      styles.patternPill,
                      { backgroundColor: palette.surfaceVariant, borderColor: palette.border },
                    ]}
                  >
                    <Text style={[styles.patternCode, { color: palette.text }]}>
                      {p.pattern}
                    </Text>
                  </View>
                  <Text style={[styles.body, { color: palette.textMuted }]}>{p.meaning}</Text>
                </View>
              ))}
            </View>

            {/* 3. Detaylı Konu Anlatımı ve Önemli Vurgular */}
            <View
              style={[
                styles.card,
                { backgroundColor: palette.surface, borderColor: palette.border },
              ]}
            >
              <Text style={[styles.sectionHeading, { color: palette.highlightBorder }]}>
                Detaylı Konu Anlatımı ve Önemli Vurgular
              </Text>
              {topic.explanation ? (
                <Text style={[styles.body, { color: palette.text }]}>{topic.explanation}</Text>
              ) : null}
              {topic.keyHighlights.length > 0 ? (
                <View
                  style={[
                    styles.highlightBox,
                    { backgroundColor: palette.surfaceVariant, borderColor: palette.border },
                  ]}
                >
                  <Text style={[styles.highlightTitle, { color: palette.text }]}>
                    Önemli Vurgular
                  </Text>
                  {topic.keyHighlights.map((h, idx) => (
                    <Text key={`hl-${idx}`} style={[styles.body, { color: palette.text }]}>
                      • {h}
                    </Text>
                  ))}
                </View>
              ) : null}
            </View>

            {/* 4. Taktikler ve ÖSYM Tuzakları */}
            <View
              style={[
                styles.tacticBox,
                { backgroundColor: palette.tacticBg, borderColor: palette.tacticBorder },
              ]}
            >
              <View style={styles.tacticHeaderRow}>
                <View style={[styles.tacticIconBox, { backgroundColor: palette.tacticBadgeBg }]}>
                  <Text style={[styles.tacticIcon, { color: palette.tacticHeader }]}>★</Text>
                </View>
                <Text style={[styles.tacticHeading, { color: palette.tacticHeader }]}>
                  Taktikler ve ÖSYM Tuzakları
                </Text>
              </View>

              {topic.tactics.map((tac, idx) => (
                <View key={`tac-${idx}`} style={styles.tacticRow}>
                  <View style={[styles.tacticNum, { backgroundColor: palette.tacticBadgeBg }]}>
                    <Text style={[styles.tacticNumText, { color: palette.tacticHeader }]}>
                      {idx + 1}
                    </Text>
                  </View>
                  <Text style={[styles.tacticBody, { color: palette.tacticText }]}>{tac}</Text>
                </View>
              ))}
            </View>

            {topic.commonTraps.length > 0 ? (
              <View
                style={[
                  styles.trapBox,
                  { backgroundColor: palette.trapBg, borderColor: palette.trapBorder },
                ]}
              >
                <Text style={[styles.trapTitle, { color: wrongColor.container }]}>
                  ⚠ ÖSYM Tuzaklarına Dikkat
                </Text>
                {topic.commonTraps.map((trap, idx) => (
                  <Text key={`trap-${idx}`} style={[styles.body, { color: palette.text }]}>
                    • {trap}
                  </Text>
                ))}
              </View>
            ) : null}

            <Pressable
              onPress={() => setFace('BACK')}
              style={[styles.actionBtn, { backgroundColor: palette.primary }]}
            >
              <Text style={[styles.actionBtnText, { color: palette.onPrimary }]}>
                Örnekleri Gör (Kartı Çevir) ↻
              </Text>
            </Pressable>
          </>
        ) : (
          <>
            {/* Arka Yüz: Orta Seviye + YDS Örnekleri + Tekil Bağlaç/Edat Tanımları */}
            <Text style={[styles.groupTitle, { color: palette.text }]}>
              Orta Seviye Örnek Cümleler
            </Text>
            {topic.intermediateExamples.map((ex, idx) =>
              renderExampleCard(ex, idx, 'Orta Seviye'),
            )}

            <Text style={[styles.groupTitle, { color: palette.text }]}>
              YDS Formatında Örnek Cümleler
            </Text>
            {topic.ydsExamples.map((ex, idx) => renderExampleCard(ex, idx, 'YDS Formatı'))}

            {topic.entries.length > 0 ? (
              <>
                <Text style={[styles.groupTitle, { color: palette.text }]}>
                  {entriesHeading}
                </Text>
                {topic.entries.map((entry, idx) => renderEntryCard(entry, idx))}
              </>
            ) : null}

            <View style={styles.bottomActions}>
              <Pressable
                onPress={() => setFace('FRONT')}
                style={[
                  styles.secondaryBtn,
                  { backgroundColor: palette.surface, borderColor: palette.border },
                ]}
              >
                <Text style={[styles.secondaryBtnText, { color: palette.text }]}>
                  ← Ön Yüze Dön
                </Text>
              </Pressable>

              <Pressable
                onPress={() => void markCompleteAndAdvance()}
                style={[styles.primaryFinishBtn, { backgroundColor: grammarColor.container }]}
              >
                <Text style={[styles.actionBtnText, { color: grammarColor.content }]}>
                  {isDone
                    ? nextTopic
                      ? 'Sonraki Kart →'
                      : 'Tamamlandı ✓'
                    : 'Tamamla ve İlerle ✓'}
                </Text>
              </Pressable>
            </View>
          </>
        )}

        {hasCategoryQuiz ? (
          <Pressable
            onPress={() =>
              router.push({
                pathname: '/grammar/quiz' as Href & string,
                params: { category: topic.category },
              } as unknown as Href)
            }
            style={[styles.quizBtn, { backgroundColor: examColor.container }]}
          >
            <Text style={[styles.actionBtnText, { color: examColor.content }]}>
              📝 {topic.category} 5 Şıklı Gramer Quizi →
            </Text>
          </Pressable>
        ) : null}
      </ScrollView>
    </>
  );
}

const styles = StyleSheet.create({
  container: { padding: 16, gap: 12, paddingBottom: 32 },
  emptyWrap: { flex: 1, padding: 24, alignItems: 'center', justifyContent: 'center', gap: 14 },
  emptyText: { fontSize: 16, fontWeight: '700' },
  backBtn: { borderRadius: 12, paddingHorizontal: 18, paddingVertical: 12 },
  backBtnText: { fontSize: 14, fontWeight: '700' },
  heroCard: { borderWidth: 1, borderRadius: 18, padding: 18, gap: 8 },
  heroBadge: { alignSelf: 'flex-start', borderRadius: 8, paddingHorizontal: 10, paddingVertical: 4 },
  heroBadgeText: { fontSize: 12, fontWeight: '800' },
  doneStatus: { fontSize: 12, fontWeight: '800' },
  heroTitle: { fontSize: 22, fontWeight: '800', lineHeight: 28 },
  heroSubtitle: { fontSize: 14, lineHeight: 20, fontWeight: '500' },
  flipBar: {
    flexDirection: 'row',
    borderWidth: 1,
    borderRadius: 12,
    padding: 4,
    gap: 4,
  },
  flipTab: { flex: 1, borderRadius: 9, paddingVertical: 10, alignItems: 'center' },
  flipTabText: { fontSize: 12, fontWeight: '800' },
  card: { borderWidth: 1, borderRadius: 16, padding: 16, gap: 10 },
  sectionHeading: { fontSize: 16, fontWeight: '800' },
  groupTitle: { fontSize: 16, fontWeight: '800', marginTop: 4, paddingHorizontal: 2 },
  bodyLarge: { fontSize: 15, lineHeight: 22 },
  body: { fontSize: 14, lineHeight: 21 },
  patternRow: { gap: 6 },
  patternPill: {
    alignSelf: 'flex-start',
    borderWidth: 1,
    borderRadius: 8,
    paddingHorizontal: 10,
    paddingVertical: 5,
  },
  patternCode: { fontSize: 13, fontWeight: '800' },
  highlightBox: { borderWidth: 1, borderRadius: 12, padding: 14, gap: 6 },
  highlightTitle: { fontSize: 14, fontWeight: '800' },
  rowBetween: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    gap: 8,
  },
  smallBadge: { borderRadius: 8, paddingHorizontal: 10, paddingVertical: 4 },
  smallBadgeText: { fontSize: 12, fontWeight: '800' },
  termBadge: { borderRadius: 8, paddingHorizontal: 10, paddingVertical: 5 },
  termBadgeText: { fontSize: 14, fontWeight: '800' },
  speakBtn: {
    borderWidth: 1,
    borderRadius: 8,
    paddingHorizontal: 10,
    paddingVertical: 5,
  },
  speakText: { fontSize: 12, fontWeight: '700' },
  entryFn: { fontSize: 14, fontWeight: '700', lineHeight: 20 },
  structureBox: { borderWidth: 1, borderRadius: 8, paddingHorizontal: 10, paddingVertical: 6 },
  structureText: { fontSize: 13, fontWeight: '700' },
  exampleEn: { fontSize: 15, fontWeight: '700', lineHeight: 22 },
  exampleTr: { fontSize: 14, fontStyle: 'italic', lineHeight: 20 },
  focusBox: { borderWidth: 1, borderRadius: 10, paddingHorizontal: 12, paddingVertical: 8 },
  focusText: { fontSize: 13, fontWeight: '600', lineHeight: 19 },
  tacticBox: { borderWidth: 2, borderRadius: 16, padding: 18, gap: 12 },
  tacticHeaderRow: { flexDirection: 'row', alignItems: 'center', gap: 10 },
  tacticIconBox: { borderRadius: 8, width: 32, height: 32, alignItems: 'center', justifyContent: 'center' },
  tacticIcon: { fontSize: 18, fontWeight: '800' },
  tacticHeading: { fontSize: 16, fontWeight: '800', flex: 1 },
  tacticRow: { flexDirection: 'row', alignItems: 'flex-start', gap: 10 },
  tacticNum: {
    borderRadius: 6,
    minWidth: 24,
    height: 24,
    alignItems: 'center',
    justifyContent: 'center',
    marginTop: 1,
  },
  tacticNumText: { fontSize: 12, fontWeight: '800' },
  tacticBody: { flex: 1, fontSize: 14, fontWeight: '600', lineHeight: 21 },
  trapBox: { borderWidth: 1.5, borderRadius: 16, padding: 16, gap: 8 },
  trapTitle: { fontSize: 15, fontWeight: '800' },
  bottomActions: { flexDirection: 'row', gap: 10, marginTop: 4 },
  secondaryBtn: {
    flex: 1,
    borderWidth: 1,
    borderRadius: 12,
    paddingVertical: 13,
    alignItems: 'center',
  },
  secondaryBtnText: { fontSize: 14, fontWeight: '700' },
  primaryFinishBtn: { flex: 1.3, borderRadius: 12, paddingVertical: 13, alignItems: 'center' },
  actionBtn: { borderRadius: 12, paddingVertical: 14, alignItems: 'center' },
  quizBtn: { borderRadius: 12, paddingVertical: 13, alignItems: 'center', marginTop: 2 },
  actionBtnText: { fontSize: 14, fontWeight: '800' },
});
