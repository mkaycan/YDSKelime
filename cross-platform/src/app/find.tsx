import { Stack, useRouter } from 'expo-router';
import React, { useMemo, useState } from 'react';
import {
  FlatList,
  Pressable,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { useAppData } from '@/context/AppDataContext';
import { useAppTheme } from '@/context/ThemeContext';
import {
  DEFAULT_WORD_FILTER,
  filterAndSearchWords,
  type WordSearchFilter,
} from '@/domain/wordSearch';
import { wordTypeLabel, type WordWithProgress } from '@/domain/types';
import { getActionColor } from '@/theme/colors';

export default function FindWordsScreen() {
  const router = useRouter();
  const { palette } = useAppTheme();
  const { allWords, createUserStudy } = useAppData();

  const studyColor = getActionColor('NEW_STUDY', palette.isDark);
  const findColor = getActionColor('FIND', palette.isDark);

  const [query, setQuery] = useState('');
  const [filter, setFilter] = useState<WordSearchFilter>(DEFAULT_WORD_FILTER);
  const [selectedIds, setSelectedIds] = useState<number[]>([]);
  const [deckName, setDeckName] = useState('');
  const [creating, setCreating] = useState(false);

  const results = useMemo(
    () => filterAndSearchWords(allWords, query, filter),
    [allWords, query, filter],
  );

  const selectedSet = useMemo(() => new Set(selectedIds), [selectedIds]);

  const toggleSelect = (id: number) => {
    setSelectedIds((prev) =>
      prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id],
    );
  };

  const handleCreateStudy = async () => {
    if (selectedIds.length === 0 || creating) return;
    setCreating(true);
    const created = await createUserStudy(
      deckName.trim() || `Seçili Çalışma (${selectedIds.length})`,
      selectedIds,
    );
    setCreating(false);
    if (created) {
      setSelectedIds([]);
      setDeckName('');
      router.push('/my-studies');
    }
  };

  return (
    <>
      <Stack.Screen options={{ title: 'Kelime Bul' }} />
      <View style={[styles.root, { backgroundColor: palette.background }]}>
        <View style={styles.controls}>
          <TextInput
            value={query}
            onChangeText={setQuery}
            placeholder="İngilizce veya Türkçe kelime ara..."
            placeholderTextColor={palette.textMuted}
            autoCapitalize="none"
            style={[
              styles.searchInput,
              {
                color: palette.text,
                backgroundColor: palette.surface,
                borderColor: palette.border,
              },
            ]}
          />

          <View style={styles.chipRow}>
            <FilterChip
              label="Tümü"
              active={filter.studied === null}
              palette={palette}
              onPress={() => setFilter((f) => ({ ...f, studied: null }))}
            />
            <FilterChip
              label="Çalışılan"
              active={filter.studied === true}
              palette={palette}
              onPress={() => setFilter((f) => ({ ...f, studied: true }))}
            />
            <FilterChip
              label="Yeni"
              active={filter.studied === false}
              palette={palette}
              onPress={() => setFilter((f) => ({ ...f, studied: false }))}
            />
            <FilterChip
              label="★ Favori"
              active={filter.favorite}
              palette={palette}
              onPress={() => setFilter((f) => ({ ...f, favorite: !f.favorite }))}
            />
            <FilterChip
              label="⚑ Takılan"
              active={filter.stuck}
              palette={palette}
              onPress={() => setFilter((f) => ({ ...f, stuck: !f.stuck }))}
            />
            <FilterChip
              label="✗ Yanlış"
              active={filter.wrong}
              palette={palette}
              onPress={() => setFilter((f) => ({ ...f, wrong: !f.wrong }))}
            />
          </View>

          <Text style={[styles.countText, { color: palette.textMuted }]}>
            {results.length} kelime bulundu • Kartı görmek için dokun, seçmek için + kullan
          </Text>
        </View>

        {selectedIds.length > 0 && (
          <View
            style={[
              styles.selectionBar,
              { backgroundColor: palette.highlightBg, borderColor: palette.highlightBorder },
            ]}
          >
            <TextInput
              value={deckName}
              onChangeText={setDeckName}
              placeholder={`Çalışma adı (örn. YDS Seçkisi - ${selectedIds.length} kelime)`}
              placeholderTextColor={palette.textMuted}
              style={[
                styles.deckInput,
                {
                  color: palette.text,
                  backgroundColor: palette.surface,
                  borderColor: palette.border,
                },
              ]}
            />
            <View style={styles.selActions}>
              <Pressable
                onPress={() => setSelectedIds([])}
                style={[styles.clearBtn, { borderColor: palette.border }]}
              >
                <Text style={[styles.clearBtnText, { color: palette.textMuted }]}>Temizle</Text>
              </Pressable>
              <Pressable
                disabled={creating}
                onPress={() => void handleCreateStudy()}
                style={[styles.createBtn, { backgroundColor: studyColor.container }]}
              >
                <Text style={[styles.createBtnText, { color: studyColor.content }]}>
                  Benim Çalışmam Oluştur ({selectedIds.length}) →
                </Text>
              </Pressable>
            </View>
          </View>
        )}

        <FlatList<WordWithProgress>
          data={results.slice(0, 200)}
          keyExtractor={(item) => String(item.id)}
          contentContainerStyle={styles.listContent}
          renderItem={({ item }) => {
            const isSelected = selectedSet.has(item.id);
            const pos = wordTypeLabel(item.partOfSpeech);
            return (
              <View
                style={[
                  styles.row,
                  {
                    backgroundColor: palette.surface,
                    borderColor: isSelected ? palette.highlightBorder : palette.border,
                  },
                ]}
              >
                <Pressable
                  onPress={() => router.push(`/word/${item.id}`)}
                  style={styles.rowMain}
                >
                  <View style={styles.wordTop}>
                    <Text style={[styles.word, { color: palette.text }]}>{item.word}</Text>
                    {pos ? (
                      <Text style={[styles.pos, { color: palette.textMuted }]}>• {pos}</Text>
                    ) : null}
                    {item.progress.isFavorite ? <Text style={styles.flag}>★</Text> : null}
                    {item.progress.isStuck ? <Text style={styles.flag}>⚑</Text> : null}
                  </View>
                  <Text style={[styles.tr, { color: palette.textMuted }]} numberOfLines={2}>
                    {item.turkish}
                  </Text>
                </Pressable>

                <Pressable
                  onPress={() => toggleSelect(item.id)}
                  style={[
                    styles.selectBtn,
                    {
                      backgroundColor: isSelected
                        ? studyColor.container
                        : findColor.container,
                    },
                  ]}
                >
                  <Text
                    style={[
                      styles.selectBtnText,
                      { color: isSelected ? studyColor.content : findColor.content },
                    ]}
                  >
                    {isSelected ? '✓' : '+'}
                  </Text>
                </Pressable>
              </View>
            );
          }}
        />
      </View>
    </>
  );
}

function FilterChip({
  label,
  active,
  palette,
  onPress,
}: {
  label: string;
  active: boolean;
  palette: ReturnType<typeof useAppTheme>['palette'];
  onPress: () => void;
}) {
  return (
    <Pressable
      onPress={onPress}
      style={[
        styles.chip,
        {
          backgroundColor: active ? palette.primary : palette.surface,
          borderColor: active ? palette.primary : palette.border,
        },
      ]}
    >
      <Text style={[styles.chipText, { color: active ? palette.onPrimary : palette.text }]}>
        {label}
      </Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  controls: { padding: 16, paddingBottom: 8, gap: 10 },
  searchInput: {
    borderWidth: 1,
    borderRadius: 12,
    paddingHorizontal: 14,
    paddingVertical: 11,
    fontSize: 15,
  },
  chipRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 6 },
  chip: {
    borderWidth: 1,
    borderRadius: 999,
    paddingHorizontal: 11,
    paddingVertical: 6,
  },
  chipText: { fontSize: 12, fontWeight: '700' },
  countText: { fontSize: 12 },
  selectionBar: {
    marginHorizontal: 16,
    marginBottom: 8,
    borderWidth: 1,
    borderRadius: 14,
    padding: 12,
    gap: 8,
  },
  deckInput: {
    borderWidth: 1,
    borderRadius: 10,
    paddingHorizontal: 12,
    paddingVertical: 9,
    fontSize: 14,
  },
  selActions: { flexDirection: 'row', gap: 8 },
  clearBtn: {
    borderWidth: 1,
    borderRadius: 10,
    paddingHorizontal: 12,
    paddingVertical: 10,
    justifyContent: 'center',
  },
  clearBtnText: { fontSize: 12, fontWeight: '700' },
  createBtn: {
    flex: 1,
    borderRadius: 10,
    paddingVertical: 10,
    alignItems: 'center',
  },
  createBtnText: { fontSize: 13, fontWeight: '700' },
  listContent: { padding: 16, paddingTop: 6, gap: 8 },
  row: {
    borderWidth: 1,
    borderRadius: 12,
    padding: 12,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
  },
  rowMain: { flex: 1, gap: 2 },
  wordTop: { flexDirection: 'row', alignItems: 'center', gap: 6, flexWrap: 'wrap' },
  word: { fontSize: 16, fontWeight: '700' },
  pos: { fontSize: 12 },
  flag: { fontSize: 13 },
  tr: { fontSize: 13, lineHeight: 18 },
  selectBtn: {
    width: 36,
    height: 36,
    borderRadius: 10,
    alignItems: 'center',
    justifyContent: 'center',
  },
  selectBtnText: { fontSize: 18, fontWeight: '800' },
});
