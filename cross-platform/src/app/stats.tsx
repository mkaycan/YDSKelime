import { Stack } from 'expo-router';
import React from 'react';
import { ScrollView, StyleSheet, Text, View } from 'react-native';
import { useAppData } from '@/context/AppDataContext';
import { useAppTheme } from '@/context/ThemeContext';

export default function StatsScreen() {
  const { palette } = useAppTheme();
  const { stats, ydsExams } = useAppData();

  const progressPct =
    stats.totalWords > 0 ? Math.round((stats.studiedCount * 100) / stats.totalWords) : 0;

  return (
    <>
      <Stack.Screen options={{ title: 'İstatistikler' }} />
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
          <Text style={[styles.cardTitle, { color: palette.text }]}>Genel Kelime İlerlemesi</Text>
          <Text style={[styles.bigPct, { color: palette.primary }]}>%{progressPct}</Text>
          <View style={[styles.track, { backgroundColor: palette.surfaceVariant }]}>
            <View
              style={[
                styles.fill,
                { width: `${progressPct}%`, backgroundColor: palette.primary },
              ]}
            />
          </View>
          <Text style={[styles.sub, { color: palette.textMuted }]}>
            {stats.studiedCount} / {stats.totalWords} kelime çalışıldı • {stats.learnedCount}{' '}
            öğrenildi • {stats.masteredCount} ustalaşıldı
          </Text>
        </View>

        <View style={styles.grid}>
          <MetricTile label="Tamamlanan Çalışma" value={stats.completedStudies} palette={palette} />
          <MetricTile label="Doğruluk Oranı" value={`%${stats.accuracyPercent}`} palette={palette} />
          <MetricTile label="SRS Bekleyen" value={stats.dueSrsCount} palette={palette} />
          <MetricTile label="Yanlış Listesi" value={stats.reviewListCount} palette={palette} />
          <MetricTile label="Favoriler" value={stats.favoriteCount} palette={palette} />
          <MetricTile label="Takılanlar" value={stats.stuckCount} palette={palette} />
          <MetricTile label="Toplam Cevap" value={stats.totalAnswered} palette={palette} />
          <MetricTile label="YDS Deneme" value={ydsExams.length} palette={palette} />
        </View>
      </ScrollView>
    </>
  );
}

function MetricTile({
  label,
  value,
  palette,
}: {
  label: string;
  value: string | number;
  palette: ReturnType<typeof useAppTheme>['palette'];
}) {
  return (
    <View
      style={[
        styles.tile,
        { backgroundColor: palette.surface, borderColor: palette.border },
      ]}
    >
      <Text style={[styles.tileVal, { color: palette.text }]}>{value}</Text>
      <Text style={[styles.tileLbl, { color: palette.textMuted }]}>{label}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { padding: 18, gap: 14 },
  card: { borderWidth: 1, borderRadius: 16, padding: 18, gap: 10 },
  cardTitle: { fontSize: 16, fontWeight: '700' },
  bigPct: { fontSize: 34, fontWeight: '900' },
  track: { height: 10, borderRadius: 999, overflow: 'hidden' },
  fill: { height: '100%', borderRadius: 999 },
  sub: { fontSize: 13, lineHeight: 19 },
  grid: { flexDirection: 'row', flexWrap: 'wrap', justifyContent: 'space-between', rowGap: 10 },
  tile: {
    width: '48.5%',
    borderWidth: 1,
    borderRadius: 14,
    padding: 14,
    gap: 4,
  },
  tileVal: { fontSize: 22, fontWeight: '800' },
  tileLbl: { fontSize: 12, fontWeight: '600' },
});
