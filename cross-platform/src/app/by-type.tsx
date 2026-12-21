import { Stack, useRouter } from 'expo-router';
import React from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { useAppData, WORD_TYPES } from '@/context/AppDataContext';
import { useAppTheme } from '@/context/ThemeContext';
import { gateReason } from '@/domain/studyRules';
import { getActionColor } from '@/theme/colors';

export default function ByTypeScreen() {
  const router = useRouter();
  const { palette } = useAppTheme();
  const { typeGate, getOpenCountByType, state } = useAppData();

  const byTypeColor = getActionColor('BY_TYPE', palette.isDark);
  const wrongColor = getActionColor('WRONG', palette.isDark);
  const lockedMsg = gateReason(typeGate);

  return (
    <>
      <Stack.Screen options={{ title: 'Türüne Göre Çalış' }} />
      <ScrollView
        contentContainerStyle={styles.container}
        style={{ flex: 1, backgroundColor: palette.background }}
      >
        <Text style={[styles.intro, { color: palette.textMuted }]}>
          Seçtiğin sözcük türündeki henüz çalışılmamış kelimeler sıklık sırasına göre (
          {state.studySize} kelimelik oturumlar hâlinde) açılır.
        </Text>

        {lockedMsg && (
          <View
            style={[
              styles.lockBox,
              { backgroundColor: palette.surface, borderColor: wrongColor.container },
            ]}
          >
            <Text style={[styles.lockText, { color: wrongColor.container }]}>{lockedMsg}</Text>
          </View>
        )}

        {WORD_TYPES.map((t) => {
          const openCount = getOpenCountByType(t.code);
          const disabled = typeGate !== 'OPEN' || openCount === 0;
          return (
            <Pressable
              key={t.code}
              disabled={disabled}
              onPress={() =>
                router.push({
                  pathname: '/session',
                  params: { kind: 'TYPE_STUDY', type: t.code },
                })
              }
              style={[
                styles.row,
                {
                  backgroundColor: palette.surface,
                  borderColor: palette.border,
                  opacity: disabled ? 0.5 : 1,
                },
              ]}
            >
              <Text style={styles.emoji}>{t.emoji}</Text>
              <View style={styles.rowBody}>
                <Text style={[styles.label, { color: palette.text }]}>{t.label}</Text>
                <Text style={[styles.sub, { color: palette.textMuted }]}>
                  {openCount > 0
                    ? `${openCount} çalışılmamış kelime`
                    : 'Bu türdeki tüm kelimeler çalışıldı'}
                </Text>
              </View>
              <View style={[styles.badge, { backgroundColor: byTypeColor.container }]}>
                <Text style={[styles.badgeText, { color: byTypeColor.content }]}>Çalış →</Text>
              </View>
            </Pressable>
          );
        })}
      </ScrollView>
    </>
  );
}

const styles = StyleSheet.create({
  container: { padding: 18, gap: 12 },
  intro: { fontSize: 13, lineHeight: 19 },
  lockBox: { borderWidth: 1.5, borderRadius: 12, padding: 12 },
  lockText: { fontSize: 13, fontWeight: '600', lineHeight: 19 },
  row: {
    borderWidth: 1,
    borderRadius: 14,
    padding: 14,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
  },
  emoji: { fontSize: 24 },
  rowBody: { flex: 1, gap: 2 },
  label: { fontSize: 16, fontWeight: '700' },
  sub: { fontSize: 12 },
  badge: { borderRadius: 10, paddingHorizontal: 12, paddingVertical: 8 },
  badgeText: { fontSize: 13, fontWeight: '700' },
});
