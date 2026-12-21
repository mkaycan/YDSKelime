import { Stack, useRouter } from 'expo-router';
import React from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { useAppData } from '@/context/AppDataContext';
import { useAppTheme } from '@/context/ThemeContext';
import { gateReason } from '@/domain/studyRules';
import { getActionColor } from '@/theme/colors';

export default function MyStudiesScreen() {
  const router = useRouter();
  const { palette } = useAppTheme();
  const { userStudies, typeGate, deleteUserStudy } = useAppData();

  const studyColor = getActionColor('NEW_STUDY', palette.isDark);
  const examColor = getActionColor('EXAM', palette.isDark);
  const findColor = getActionColor('FIND', palette.isDark);
  const wrongColor = getActionColor('WRONG', palette.isDark);

  const lockedMsg = gateReason(typeGate);

  return (
    <>
      <Stack.Screen options={{ title: 'Benim Çalışmam' }} />
      <ScrollView
        contentContainerStyle={styles.container}
        style={{ flex: 1, backgroundColor: palette.background }}
      >
        <View style={styles.header}>
          <Text style={[styles.desc, { color: palette.textMuted }]}>
            Kelime Bul ekranından seçtiğin kelimelerle kendine özel çalışma desteleri oluşturabilir,
            çalışma boyutunda gruplar hâlinde çalışıp tekrar çözebilirsin.
          </Text>
          <Pressable
            onPress={() => router.push('/find')}
            style={[styles.newBtn, { backgroundColor: findColor.container }]}
          >
            <Text style={[styles.newBtnText, { color: findColor.content }]}>
              + Kelime Seç ve Yeni Çalışma Oluştur
            </Text>
          </Pressable>
        </View>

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

        {userStudies.length === 0 ? (
          <View
            style={[
              styles.emptyCard,
              { backgroundColor: palette.surface, borderColor: palette.border },
            ]}
          >
            <Text style={[styles.emptyTitle, { color: palette.text }]}>
              Henüz özel çalışma desten yok
            </Text>
            <Text style={[styles.desc, { color: palette.textMuted }]}>
              Yukarıdaki düğmeyle Kelime Bul ekranına gidip istediğin kelimeleri seçerek ilk özel
              desteni oluşturabilirsin.
            </Text>
          </View>
        ) : (
          userStudies.map((deck) => {
            const total = deck.wordIds.length;
            const done = deck.doneWordIds.length;
            const finished = done >= total && total > 0;
            const pct = total > 0 ? Math.round((done * 100) / total) : 0;

            return (
              <View
                key={deck.id}
                style={[
                  styles.deckCard,
                  { backgroundColor: palette.surface, borderColor: palette.border },
                ]}
              >
                <View style={styles.deckTop}>
                  <View style={styles.deckTitleWrap}>
                    <Text style={[styles.deckTitle, { color: palette.text }]}>{deck.name}</Text>
                    <Text style={[styles.deckSub, { color: palette.textMuted }]}>
                      {done} / {total} kelime tamamlandı (%{pct})
                    </Text>
                  </View>
                  <Pressable onPress={() => void deleteUserStudy(deck.id)}>
                    <Text style={[styles.delText, { color: wrongColor.container }]}>Sil</Text>
                  </Pressable>
                </View>

                <View style={[styles.track, { backgroundColor: palette.surfaceVariant }]}>
                  <View
                    style={[
                      styles.fill,
                      { width: `${pct}%`, backgroundColor: studyColor.container },
                    ]}
                  />
                </View>

                <View style={styles.btnRow}>
                  {!finished ? (
                    <Pressable
                      disabled={typeGate !== 'OPEN'}
                      onPress={() =>
                        router.push({
                          pathname: '/session',
                          params: { kind: 'USER_STUDY', study: String(deck.id) },
                        })
                      }
                      style={[
                        styles.actionBtn,
                        {
                          backgroundColor: studyColor.container,
                          opacity: typeGate !== 'OPEN' ? 0.45 : 1,
                        },
                      ]}
                    >
                      <Text style={[styles.actionBtnText, { color: studyColor.content }]}>
                        Çalışmaya Devam Et →
                      </Text>
                    </Pressable>
                  ) : null}

                  {done > 0 && (
                    <Pressable
                      onPress={() =>
                        router.push({
                          pathname: '/session',
                          params: { kind: 'STUDY_RETAKE', study: String(deck.id) },
                        })
                      }
                      style={[styles.actionBtn, { backgroundColor: examColor.container }]}
                    >
                      <Text style={[styles.actionBtnText, { color: examColor.content }]}>
                        Sınavı Tekrar Çöz
                      </Text>
                    </Pressable>
                  )}
                </View>
              </View>
            );
          })
        )}
      </ScrollView>
    </>
  );
}

const styles = StyleSheet.create({
  container: { padding: 18, gap: 14 },
  header: { gap: 10 },
  desc: { fontSize: 13, lineHeight: 19 },
  newBtn: { borderRadius: 12, paddingVertical: 13, alignItems: 'center' },
  newBtnText: { fontSize: 14, fontWeight: '700' },
  lockBox: { borderWidth: 1.5, borderRadius: 12, padding: 12 },
  lockText: { fontSize: 13, fontWeight: '600', lineHeight: 19 },
  emptyCard: { borderWidth: 1, borderRadius: 16, padding: 18, gap: 6 },
  emptyTitle: { fontSize: 16, fontWeight: '700' },
  deckCard: { borderWidth: 1, borderRadius: 16, padding: 16, gap: 10 },
  deckTop: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'flex-start', gap: 10 },
  deckTitleWrap: { flex: 1, gap: 2 },
  deckTitle: { fontSize: 16, fontWeight: '800' },
  deckSub: { fontSize: 12 },
  delText: { fontSize: 13, fontWeight: '700' },
  track: { height: 8, borderRadius: 999, overflow: 'hidden' },
  fill: { height: '100%', borderRadius: 999 },
  btnRow: { flexDirection: 'row', gap: 8 },
  actionBtn: { flex: 1, borderRadius: 10, paddingVertical: 11, alignItems: 'center' },
  actionBtnText: { fontSize: 13, fontWeight: '700' },
});
