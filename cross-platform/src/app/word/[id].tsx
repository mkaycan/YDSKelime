import { Stack, useLocalSearchParams, useRouter } from 'expo-router';
import React from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { WordCardView } from '@/components/WordCardView';
import { useAppData } from '@/context/AppDataContext';
import { useAppTheme } from '@/context/ThemeContext';
import { getActionColor } from '@/theme/colors';

export default function WordDetailScreen() {
  const router = useRouter();
  const { id } = useLocalSearchParams<{ id?: string }>();
  const { palette } = useAppTheme();
  const { getWordById, toggleFavorite, toggleStuck } = useAppData();

  const wordId = Number(id);
  const word = Number.isFinite(wordId) ? getWordById(wordId) : undefined;
  const studyColor = getActionColor('NEW_STUDY', palette.isDark);

  return (
    <>
      <Stack.Screen options={{ title: word?.word ?? 'Kelime Kartı' }} />
      <ScrollView
        contentContainerStyle={styles.container}
        style={{ flex: 1, backgroundColor: palette.background }}
      >
        {!word ? (
          <View style={styles.empty}>
            <Text style={[styles.emptyText, { color: palette.text }]}>Kelime bulunamadı.</Text>
            <Pressable
              onPress={() => router.back()}
              style={[styles.btn, { backgroundColor: studyColor.container }]}
            >
              <Text style={[styles.btnText, { color: studyColor.content }]}>Geri Dön</Text>
            </Pressable>
          </View>
        ) : (
          <WordCardView
            word={word}
            onToggleFavorite={() => void toggleFavorite(word.id)}
            onToggleStuck={() => void toggleStuck(word.id)}
          />
        )}
      </ScrollView>
    </>
  );
}

const styles = StyleSheet.create({
  container: { padding: 18, gap: 14 },
  empty: { padding: 24, alignItems: 'center', gap: 12 },
  emptyText: { fontSize: 16, fontWeight: '700' },
  btn: { borderRadius: 12, paddingHorizontal: 18, paddingVertical: 12 },
  btnText: { fontSize: 14, fontWeight: '700' },
});
