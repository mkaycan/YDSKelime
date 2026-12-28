import AsyncStorage from '@react-native-async-storage/async-storage';
import { Stack, useFocusEffect, useRouter, type Href } from 'expo-router';
import React, { useCallback, useMemo, useState } from 'react';
import {
  FlatList,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { useAppTheme } from '@/context/ThemeContext';
import {
  getGrammarCategories,
  getGrammarTopics,
  type GrammarTopic,
} from '@/domain/grammar';
import { getGrammarQuizzes } from '@/lib/catalog';
import { getActionColor } from '@/theme/colors';

const GRAMMAR_DONE_KEY = '@ydskelime/grammar_done_v1';

export default function GrammarListScreen() {
  const router = useRouter();
  const { palette } = useAppTheme();
  const grammarColor = getActionColor('GRAMMAR', palette.isDark);
  const examColor = getActionColor('EXAM', palette.isDark);

  const topics = useMemo(() => getGrammarTopics(), []);
  const categories = useMemo(() => getGrammarCategories(), []);
  const quizzes = useMemo(() => getGrammarQuizzes(), []);
  const totalEntries = useMemo(
    () => topics.reduce((sum, t) => sum + t.entries.length, 0),
    [topics],
  );

  const [query, setQuery] = useState('');
  const [selectedCategory, setSelectedCategory] = useState('Tümü');
  const [doneIds, setDoneIds] = useState<string[]>([]);

  useFocusEffect(
    useCallback(() => {
      let active = true;
      AsyncStorage.getItem(GRAMMAR_DONE_KEY)
        .then((raw) => {
          if (!active || !raw) return;
          const parsed = JSON.parse(raw);
          if (Array.isArray(parsed)) setDoneIds(parsed);
        })
        .catch(() => {});
      return () => {
        active = false;
      };
    }, []),
  );

  const doneSet = useMemo(() => new Set(doneIds), [doneIds]);

  const categoryHasQuiz = useMemo(() => {
    if (selectedCategory === 'Tümü') return false;
    return quizzes.some((q) => q.category === selectedCategory);
  }, [selectedCategory, quizzes]);

  const filtered = useMemo(() => {
    const q = query.trim().toLocaleLowerCase('tr-TR');
    return topics.filter((t) => {
      if (selectedCategory !== 'Tümü' && t.category !== selectedCategory) return false;
      if (!q) return true;
      return (
        t.title.toLocaleLowerCase('tr-TR').includes(q) ||
        t.subtitle.toLocaleLowerCase('tr-TR').includes(q) ||
        t.category.toLocaleLowerCase('tr-TR').includes(q) ||
        t.summary.toLocaleLowerCase('tr-TR').includes(q) ||
        t.explanation.toLocaleLowerCase('tr-TR').includes(q) ||
        t.entries.some(
          (e) =>
            e.term.toLocaleLowerCase('tr-TR').includes(q) ||
            e.function.toLocaleLowerCase('tr-TR').includes(q),
        )
      );
    });
  }, [topics, query, selectedCategory]);

  const renderTopic = ({ item }: { item: GrammarTopic }) => {
    const totalExamples = item.intermediateExamples.length + item.ydsExamples.length;
    const orderStr = String(item.order).padStart(2, '0');
    const isDone = doneSet.has(item.id);
    return (
      <Pressable
        onPress={() =>
          router.push(`/grammar/${encodeURIComponent(item.id)}` as Href)
        }
        style={({ pressed }) => [
          styles.topicCard,
          {
            backgroundColor: palette.surface,
            borderColor: isDone ? palette.correctGreen : palette.border,
            opacity: pressed ? 0.9 : 1,
          },
        ]}
      >
        <View style={styles.topicTopRow}>
          <View style={styles.leftBadges}>
            <View
              style={[
                styles.orderBadge,
                { backgroundColor: grammarColor.container },
              ]}
            >
              <Text style={[styles.orderText, { color: grammarColor.content }]}>
                {orderStr}
              </Text>
            </View>
            {isDone ? (
              <View
                style={[
                  styles.doneBadge,
                  { backgroundColor: palette.highlightBg },
                ]}
              >
                <Text style={[styles.doneText, { color: palette.correctGreen }]}>
                  ✓ Tamamlandı
                </Text>
              </View>
            ) : null}
          </View>
          <View
            style={[
              styles.catBadge,
              { backgroundColor: palette.surfaceVariant },
            ]}
          >
            <Text style={[styles.catBadgeText, { color: palette.textMuted }]}>
              {item.category}
            </Text>
          </View>
        </View>

        <Text style={[styles.topicTitle, { color: palette.text }]}>
          {item.title}
        </Text>
        {item.subtitle ? (
          <Text style={[styles.topicSubtitle, { color: palette.textMuted }]}>
            {item.subtitle}
          </Text>
        ) : null}

        <View style={styles.metaRow}>
          <Text style={[styles.metaItem, { color: palette.highlightBorder }]}>
            {totalExamples} örnek
          </Text>
          {item.entries.length > 0 ? (
            <Text style={[styles.metaItem, { color: palette.primary }]}>
              {item.entries.length} tekil tanım
            </Text>
          ) : null}
          <Text style={[styles.metaItem, { color: palette.tacticHeader }]}>
            ★ {item.tactics.length} taktik
          </Text>
        </View>
      </Pressable>
    );
  };

  return (
    <>
      <Stack.Screen options={{ title: 'YDS Gramer' }} />
      <FlatList
        data={filtered}
        keyExtractor={(item) => item.id}
        renderItem={renderTopic}
        style={{ flex: 1, backgroundColor: palette.background }}
        contentContainerStyle={styles.container}
        keyboardShouldPersistTaps="handled"
        ListHeaderComponent={
          <View style={styles.headerWrap}>
            <View
              style={[
                styles.introCard,
                {
                  backgroundColor: palette.highlightBg,
                  borderColor: palette.highlightBorder,
                },
              ]}
            >
              <Text style={[styles.introTitle, { color: palette.highlightBorder }]}>
                İlerlemeli Çift Yüzlü Gramer Kartları ({doneIds.length}/{topics.length})
              </Text>
              <Text style={[styles.introDesc, { color: palette.text }]}>
                {topics.length} alt başlıklı YDS gramer kartı ({Math.max(0, categories.length - 1)}{' '}
                ana başlık) · Çift yüzlü çalışma, {totalEntries} tekil bağlaç/edat tanımı ve
                kategori bazlı 5 şıklı YDS gramer quizleri.
              </Text>
            </View>

            <View style={styles.searchRow}>
              <TextInput
                value={query}
                onChangeText={setQuery}
                placeholder="Konu, bağlaç veya edat ara (ör. although, despite, passive)"
                placeholderTextColor={palette.textMuted}
                style={[
                  styles.searchInput,
                  {
                    color: palette.text,
                    backgroundColor: palette.surface,
                    borderColor: palette.border,
                  },
                ]}
              />
              {query.length > 0 ? (
                <Pressable
                  onPress={() => setQuery('')}
                  style={[
                    styles.clearBtn,
                    { backgroundColor: palette.surfaceVariant, borderColor: palette.border },
                  ]}
                >
                  <Text style={[styles.clearBtnText, { color: palette.text }]}>✕</Text>
                </Pressable>
              ) : null}
            </View>

            <ScrollView
              horizontal
              showsHorizontalScrollIndicator={false}
              contentContainerStyle={styles.chipRow}
            >
              {categories.map((cat) => {
                const active = selectedCategory === cat;
                return (
                  <Pressable
                    key={cat}
                    onPress={() => setSelectedCategory(cat)}
                    style={[
                      styles.chip,
                      {
                        backgroundColor: active
                          ? grammarColor.container
                          : palette.surface,
                        borderColor: active
                          ? grammarColor.container
                          : palette.border,
                      },
                    ]}
                  >
                    <Text
                      style={[
                        styles.chipText,
                        { color: active ? grammarColor.content : palette.text },
                      ]}
                    >
                      {cat}
                    </Text>
                  </Pressable>
                );
              })}
            </ScrollView>

            {categoryHasQuiz ? (
              <Pressable
                onPress={() =>
                  router.push({
                    pathname: '/grammar/quiz' as Href & string,
                    params: { category: selectedCategory },
                  } as unknown as Href)
                }
                style={[styles.quizBanner, { backgroundColor: examColor.container }]}
              >
                <Text style={[styles.quizBannerText, { color: examColor.content }]}>
                  📝 {selectedCategory} — 5 Şıklı Gramer Quizini Başlat →
                </Text>
              </Pressable>
            ) : null}
          </View>
        }
        ListEmptyComponent={
          <View
            style={[
              styles.emptyCard,
              { backgroundColor: palette.surface, borderColor: palette.border },
            ]}
          >
            <Text style={[styles.emptyTitle, { color: palette.text }]}>
              Eşleşen gramer konusu bulunamadı.
            </Text>
            <Text style={[styles.emptyDesc, { color: palette.textMuted }]}>
              Arama metnini veya kategori filtresini temizleyerek tüm konuları görebilirsin.
            </Text>
          </View>
        }
      />
    </>
  );
}

const styles = StyleSheet.create({
  container: { padding: 16, gap: 12 },
  headerWrap: { gap: 12, marginBottom: 4 },
  introCard: { borderWidth: 1, borderRadius: 16, padding: 16, gap: 6 },
  introTitle: { fontSize: 16, fontWeight: '800' },
  introDesc: { fontSize: 13, lineHeight: 20 },
  searchRow: { flexDirection: 'row', gap: 8, alignItems: 'center' },
  searchInput: {
    flex: 1,
    borderWidth: 1,
    borderRadius: 12,
    paddingHorizontal: 14,
    paddingVertical: 11,
    fontSize: 14,
  },
  clearBtn: {
    borderWidth: 1,
    borderRadius: 10,
    width: 40,
    height: 40,
    alignItems: 'center',
    justifyContent: 'center',
  },
  clearBtnText: { fontSize: 16, fontWeight: '700' },
  chipRow: { gap: 8, paddingVertical: 2 },
  chip: {
    borderWidth: 1,
    borderRadius: 999,
    paddingHorizontal: 13,
    paddingVertical: 7,
  },
  chipText: { fontSize: 13, fontWeight: '700' },
  quizBanner: { borderRadius: 12, paddingHorizontal: 14, paddingVertical: 12, alignItems: 'center' },
  quizBannerText: { fontSize: 13, fontWeight: '800' },
  topicCard: {
    borderWidth: 1,
    borderRadius: 16,
    padding: 16,
    gap: 8,
  },
  topicTopRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    gap: 8,
  },
  leftBadges: { flexDirection: 'row', alignItems: 'center', gap: 6 },
  orderBadge: {
    borderRadius: 8,
    paddingHorizontal: 10,
    paddingVertical: 4,
  },
  orderText: { fontSize: 12, fontWeight: '800' },
  doneBadge: { borderRadius: 8, paddingHorizontal: 8, paddingVertical: 4 },
  doneText: { fontSize: 11, fontWeight: '800' },
  catBadge: {
    borderRadius: 8,
    paddingHorizontal: 10,
    paddingVertical: 4,
  },
  catBadgeText: { fontSize: 12, fontWeight: '600' },
  topicTitle: { fontSize: 16, fontWeight: '800', lineHeight: 22 },
  topicSubtitle: { fontSize: 13, lineHeight: 19 },
  metaRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 12, marginTop: 2 },
  metaItem: { fontSize: 12, fontWeight: '700' },
  emptyCard: { borderWidth: 1, borderRadius: 16, padding: 20, gap: 6 },
  emptyTitle: { fontSize: 15, fontWeight: '700' },
  emptyDesc: { fontSize: 13, lineHeight: 19 },
});
