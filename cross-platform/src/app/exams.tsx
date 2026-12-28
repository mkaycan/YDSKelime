import { Stack, useRouter } from 'expo-router';
import React from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { useAppData } from '@/context/AppDataContext';
import { useAppTheme } from '@/context/ThemeContext';
import { YDS_EXAM_SIZES, YDS_MIN_STUDIED_WORDS } from '@/domain/ydsExam';
import { getActionColor } from '@/theme/colors';

export default function ExamsHubScreen() {
  const router = useRouter();
  const { palette } = useAppTheme();
  const { studiedWords, ydsExams, completedGroups, userStudies, getYdsAvailability } = useAppData();

  const examColor = getActionColor('EXAM', palette.isDark);
  const studyColor = getActionColor('NEW_STUDY', palette.isDark);
  const reviewColor = getActionColor('REVIEW', palette.isDark);

  const canTakeYds = studiedWords.length >= YDS_MIN_STUDIED_WORDS;

  return (
    <>
      <Stack.Screen options={{ title: 'Sınavlar' }} />
      <ScrollView
        contentContainerStyle={styles.container}
        style={{ flex: 1, backgroundColor: palette.background }}
      >
        {/* Bağımsız 5 Şıklı YDS Deneme Sınavı */}
        <View
          style={[
            styles.card,
            { backgroundColor: palette.surface, borderColor: palette.border },
          ]}
        >
          <Text style={[styles.cardTitle, { color: palette.text }]}>
            5 Şıklı YDS Deneme Sınavı
          </Text>
          <Text style={[styles.cardDesc, { color: palette.textMuted }]}>
            {canTakeYds
              ? 'Çalışma kartlarından tamamen bağımsız 175 özgün soru havuzu (Boşluk, Edat/Bağlaç, Cloze Test, Çeviri, Yakın Anlam, Paragraf). 20 / 40 / 80 soru.'
              : `YDS Deneme Sınavı en az ${YDS_MIN_STUDIED_WORDS} kelime çalıştıktan sonra açılır (şu an: ${studiedWords.length}/${YDS_MIN_STUDIED_WORDS}).`}
          </Text>

          {YDS_EXAM_SIZES.map((s) => {
            const avail = getYdsAvailability(s.key);
            const needsRecycle = !avail.hasEnoughFresh;
            return (
              <Pressable
                key={s.key}
                disabled={!canTakeYds}
                onPress={() =>
                  router.push({
                    pathname: '/yds-exam',
                    params: { size: s.key, recycle: needsRecycle ? '1' : '0' },
                  })
                }
                style={[
                  styles.examOption,
                  {
                    backgroundColor: examColor.container,
                    opacity: !canTakeYds ? 0.45 : 1,
                  },
                ]}
              >
                <View style={styles.optionLeft}>
                  <Text style={[styles.optionTitle, { color: examColor.content }]}>
                    {s.label}
                  </Text>
                  <Text style={[styles.optionSub, { color: examColor.content }]}>
                    {s.subtitle} • {avail.freshQuestions} görülmemiş soru
                    {needsRecycle ? ' (eski sorulardan tamamlanır)' : ''}
                  </Text>
                </View>
                <Text style={[styles.arrow, { color: examColor.content }]}>→</Text>
              </Pressable>
            );
          })}
        </View>

        {/* Yazma Sınavı */}
        <View
          style={[
            styles.card,
            { backgroundColor: palette.surface, borderColor: palette.border },
          ]}
        >
          <Text style={[styles.cardTitle, { color: palette.text }]}>Yazma Sınavı</Text>
          <Text style={[styles.cardDesc, { color: palette.textMuted }]}>
            {studiedWords.length > 0
              ? 'Türkçesi verilen veya seslendirilen kelimenin İngilizcesini klavyeyle yaz.'
              : 'Yazma Sınavı için önce en az 1 kelime çalışmalısın.'}
          </Text>
          <View style={styles.chipRow}>
            {[10, 20, 30].map((n) => (
              <Pressable
                key={n}
                disabled={studiedWords.length === 0}
                onPress={() =>
                  router.push({
                    pathname: '/session',
                    params: { kind: 'TYPING_EXAM', limit: String(n) },
                  })
                }
                style={[
                  styles.chipBtn,
                  {
                    backgroundColor: studyColor.container,
                    opacity: studiedWords.length === 0 ? 0.45 : 1,
                  },
                ]}
              >
                <Text style={[styles.chipBtnText, { color: studyColor.content }]}>{n} Soru</Text>
              </Pressable>
            ))}
          </View>
        </View>

        {/* Geçmiş YDS Denemeleri */}
        <View
          style={[
            styles.card,
            { backgroundColor: palette.surface, borderColor: palette.border },
          ]}
        >
          <Text style={[styles.cardTitle, { color: palette.text }]}>
            Geçmiş YDS Denemeleri ({ydsExams.length})
          </Text>
          {ydsExams.length === 0 ? (
            <Text style={[styles.cardDesc, { color: palette.textMuted }]}>
              Henüz tamamlanmış YDS deneme sınavı yok.
            </Text>
          ) : (
            ydsExams.slice(0, 15).map((ex) => (
              <View
                key={ex.id}
                style={[
                  styles.historyRow,
                  { backgroundColor: palette.surfaceVariant, borderColor: palette.border },
                ]}
              >
                <Pressable
                  onPress={() => router.push({ pathname: '/yds-review', params: { id: String(ex.id) } })}
                  style={styles.optionLeft}
                >
                  <Text style={[styles.historyTitle, { color: palette.text }]}>
                    {ex.sizeName} • %{ex.scorePercent} — İncele →
                  </Text>
                  <Text style={[styles.historySub, { color: palette.textMuted }]}>
                    {new Date(ex.createdAt).toLocaleDateString('tr-TR')} • ✓{ex.correctCount} ✗
                    {ex.wrongCount} ○{ex.blankCount}
                  </Text>
                </Pressable>
                <Pressable
                  onPress={() =>
                    router.push({
                      pathname: '/yds-exam',
                      params: { size: ex.sizeName, replay: String(ex.id) },
                    })
                  }
                  style={[styles.scoreBadge, { backgroundColor: reviewColor.container }]}
                >
                  <Text style={[styles.scoreBadgeText, { color: reviewColor.content }]}>
                    ↻ Yeniden
                  </Text>
                </Pressable>
              </View>
            ))
          )}
        </View>

        {/* Tamamlanan Çalışma Sınavlarını Tekrar Çöz (STUDY_RETAKE) */}
        <View
          style={[
            styles.card,
            { backgroundColor: palette.surface, borderColor: palette.border },
          ]}
        >
          <Text style={[styles.cardTitle, { color: palette.text }]}>
            Tamamlanan Çalışma Sınavlarını Tekrar Çöz
          </Text>
          <Text style={[styles.cardDesc, { color: palette.textMuted }]}>
            Önceki çalışma gruplarını veya özel destelerini kilit sayaçlarını bozmadan tekrar çözebilirsin.
          </Text>
          {completedGroups.length === 0 && userStudies.every((d) => d.doneWordIds.length === 0) ? (
            <Text style={[styles.cardDesc, { color: palette.textMuted }]}>
              Henüz tamamlanmış bir çalışma grubu yok.
            </Text>
          ) : (
            <>
              {completedGroups.slice(0, 10).map((g) => (
                <Pressable
                  key={`grp-${g.groupIndex}`}
                  onPress={() =>
                    router.push({
                      pathname: '/session',
                      params: { kind: 'STUDY_RETAKE', group: String(g.groupIndex) },
                    })
                  }
                  style={[
                    styles.historyRow,
                    { backgroundColor: palette.surfaceVariant, borderColor: palette.border },
                  ]}
                >
                  <View style={styles.optionLeft}>
                    <Text style={[styles.historyTitle, { color: palette.text }]}>
                      Çalışma Grubu {g.groupIndex + 1}
                    </Text>
                    <Text style={[styles.historySub, { color: palette.textMuted }]}>
                      {g.wordCount} kelime • 4 soruluk tam quiz
                    </Text>
                  </View>
                  <Text style={[styles.historyTitle, { color: palette.primary }]}>Tekrar Çöz →</Text>
                </Pressable>
              ))}
              {userStudies
                .filter((d) => d.doneWordIds.length > 0)
                .map((d) => (
                  <Pressable
                    key={`usr-${d.id}`}
                    onPress={() =>
                      router.push({
                        pathname: '/session',
                        params: { kind: 'STUDY_RETAKE', study: String(d.id) },
                      })
                    }
                    style={[
                      styles.historyRow,
                      { backgroundColor: palette.surfaceVariant, borderColor: palette.border },
                    ]}
                  >
                    <View style={styles.optionLeft}>
                      <Text style={[styles.historyTitle, { color: palette.text }]}>
                        {d.name} (Benim Çalışmam)
                      </Text>
                      <Text style={[styles.historySub, { color: palette.textMuted }]}>
                        {d.doneWordIds.length} tamamlanmış kelime
                      </Text>
                    </View>
                    <Text style={[styles.historyTitle, { color: palette.primary }]}>Tekrar Çöz →</Text>
                  </Pressable>
                ))}
            </>
          )}
        </View>
      </ScrollView>
    </>
  );
}

const styles = StyleSheet.create({
  container: { padding: 18, gap: 14 },
  card: { borderWidth: 1, borderRadius: 16, padding: 16, gap: 10 },
  cardTitle: { fontSize: 17, fontWeight: '800' },
  cardDesc: { fontSize: 13, lineHeight: 19 },
  examOption: {
    borderRadius: 12,
    padding: 14,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 8,
  },
  optionLeft: { flex: 1, gap: 2 },
  optionTitle: { fontSize: 15, fontWeight: '700' },
  optionSub: { fontSize: 12, opacity: 0.92 },
  arrow: { fontSize: 18, fontWeight: '800' },
  chipRow: { flexDirection: 'row', gap: 8 },
  chipBtn: { flex: 1, borderRadius: 10, paddingVertical: 11, alignItems: 'center' },
  chipBtnText: { fontSize: 13, fontWeight: '700' },
  historyRow: {
    borderWidth: 1,
    borderRadius: 12,
    padding: 12,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  historyTitle: { fontSize: 14, fontWeight: '700' },
  historySub: { fontSize: 12 },
  scoreBadge: { borderRadius: 8, paddingHorizontal: 10, paddingVertical: 6 },
  scoreBadgeText: { fontSize: 12, fontWeight: '800' },
});
