import AsyncStorage from '@react-native-async-storage/async-storage';
import { useFocusEffect, useRouter, type Href } from 'expo-router';
import React, { useCallback, useMemo, useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { useAppData } from '@/context/AppDataContext';
import { useAuth } from '@/context/AuthContext';
import { useAppTheme } from '@/context/ThemeContext';
import { getGrammarTopics } from '@/domain/grammar';
import { getActionColor } from '@/theme/colors';

const GRAMMAR_DONE_KEY = '@ydskelime/grammar_done_v1';

export default function HomeScreen() {
  const router = useRouter();
  const { palette } = useAppTheme();
  const { user, isConfigured, signOut } = useAuth();
  const { ready, syncing, lastSyncedAt, state, gate, gateMessage, stats, userStudies } = useAppData();

  const studyColor = getActionColor('NEW_STUDY', palette.isDark);
  const reviewColor = getActionColor('REVIEW', palette.isDark);
  const examColor = getActionColor('EXAM', palette.isDark);
  const byTypeColor = getActionColor('BY_TYPE', palette.isDark);
  const findColor = getActionColor('FIND', palette.isDark);
  const statsColor = getActionColor('STATS', palette.isDark);
  const grammarColor = getActionColor('GRAMMAR', palette.isDark);
  const migrateColor = getActionColor('ADD_WORD', palette.isDark);
  const wrongColor = getActionColor('WRONG', palette.isDark);

  const displayName =
    typeof user?.user_metadata?.display_name === 'string' && user.user_metadata.display_name.trim()
      ? user.user_metadata.display_name.trim()
      : user?.email ?? null;

  const canStartNewStudy = gate === 'OPEN';
  const grammarTopics = useMemo(() => getGrammarTopics(), []);
  const [completedGrammarIds, setCompletedGrammarIds] = useState<string[]>([]);

  useFocusEffect(
    useCallback(() => {
      let active = true;
      AsyncStorage.getItem(GRAMMAR_DONE_KEY)
        .then((raw) => {
          if (!active || !raw) return;
          const parsed = JSON.parse(raw);
          if (Array.isArray(parsed)) setCompletedGrammarIds(parsed);
        })
        .catch(() => {});
      return () => {
        active = false;
      };
    }, []),
  );

  const nextGrammarTopic = useMemo(() => {
    const doneSet = new Set(completedGrammarIds);
    return grammarTopics.find((t) => !doneSet.has(t.id)) ?? grammarTopics[0];
  }, [grammarTopics, completedGrammarIds]);

  if (!ready) {
    return (
      <View style={[styles.center, { backgroundColor: palette.background }]}>
        <ActivityIndicator size="large" color={palette.primary} />
      </View>
    );
  }

  return (
    <ScrollView
      contentContainerStyle={styles.container}
      style={{ flex: 1, backgroundColor: palette.background }}
    >
      {/* Üst Başlık & Hesap */}
      <View style={styles.headerRow}>
        <View style={styles.headerText}>
          <Text style={[styles.title, { color: palette.text }]}>YDS Kelime</Text>
          <Text style={[styles.subtitle, { color: palette.textMuted }]}>
            {displayName
              ? `${displayName}${syncing ? ' • Eşitleniyor...' : lastSyncedAt ? ' • Bulut güncel ✓' : ''}`
              : isConfigured
                ? 'Giriş yapılmadı'
                : 'Yerel çalışma modu (Supabase .env bekleniyor)'}
          </Text>
        </View>
        {user ? (
          <View style={styles.headerActions}>
            <Pressable
              onPress={() => router.push('/profile')}
              style={[
                styles.accountBtn,
                { backgroundColor: palette.highlightBg, borderColor: palette.highlightBorder },
              ]}
            >
              <Text style={[styles.accountBtnText, { color: palette.highlightBorder }]}>
                👤 Profil
              </Text>
            </Pressable>
            <Pressable
              onPress={signOut}
              style={[
                styles.accountBtn,
                { backgroundColor: palette.surfaceVariant, borderColor: palette.border },
              ]}
            >
              <Text style={[styles.accountBtnText, { color: palette.text }]}>Çıkış</Text>
            </Pressable>
          </View>
        ) : (
          <Pressable
            onPress={() => router.push('/(auth)/login')}
            style={[
              styles.accountBtn,
              { backgroundColor: studyColor.container, borderColor: studyColor.container },
            ]}
          >
            <Text style={[styles.accountBtnText, { color: studyColor.content }]}>Giriş Yap</Text>
          </Pressable>
        )}
      </View>

      {/* İlerleme Özet Çubuğu */}
      <View
        style={[
          styles.summaryCard,
          { backgroundColor: palette.surface, borderColor: palette.border },
        ]}
      >
        <View style={styles.summaryRow}>
          <View style={styles.summaryItem}>
            <Text style={[styles.summaryVal, { color: palette.text }]}>{stats.studiedCount}</Text>
            <Text style={[styles.summaryLbl, { color: palette.textMuted }]}>Çalışılan</Text>
          </View>
          <View style={styles.summaryItem}>
            <Text style={[styles.summaryVal, { color: palette.correctGreen }]}>
              {stats.learnedCount}
            </Text>
            <Text style={[styles.summaryLbl, { color: palette.textMuted }]}>Öğrenilen</Text>
          </View>
          <View style={styles.summaryItem}>
            <Text style={[styles.summaryVal, { color: palette.highlightBorder }]}>
              {stats.dueSrsCount}
            </Text>
            <Text style={[styles.summaryLbl, { color: palette.textMuted }]}>SRS Tekrar</Text>
          </View>
          <View style={styles.summaryItem}>
            <Text style={[styles.summaryVal, { color: palette.text }]}>
              %{stats.accuracyPercent}
            </Text>
            <Text style={[styles.summaryLbl, { color: palette.textMuted }]}>Doğruluk</Text>
          </View>
        </View>
      </View>

      {/* Kilit Kapısı Uyarısı (Günlük Hızlı Tekrar veya 3 Çalışma Zorunlu Tekrar) */}
      {gateMessage && (
        <View
          style={[
            styles.gateBanner,
            { backgroundColor: palette.surface, borderColor: wrongColor.container },
          ]}
        >
          <Text style={[styles.gateTitle, { color: wrongColor.container }]}>
            {gate === 'DAILY_REVIEW'
              ? 'Günlük Hızlı Tekrar Gerekli'
              : gate === 'MANDATORY_REVIEW'
                ? '3 Çalışma Sonrası Zorunlu Tekrar'
                : 'Tüm Kelimeler Çalışıldı'}
          </Text>
          <Text style={[styles.gateText, { color: palette.textMuted }]}>{gateMessage}</Text>
          {(gate === 'DAILY_REVIEW' || gate === 'MANDATORY_REVIEW') && (
            <Pressable
              onPress={() =>
                router.push({
                  pathname: '/session',
                  params: { kind: gate },
                })
              }
              style={[styles.gateBtn, { backgroundColor: wrongColor.container }]}
            >
              <Text style={[styles.gateBtnText, { color: wrongColor.content }]}>
                {gate === 'DAILY_REVIEW'
                  ? 'Günlük Hızlı Tekrarı Başlat →'
                  : 'Zorunlu Tekrarı Başlat →'}
              </Text>
            </Pressable>
          )}
        </View>
      )}

      {/* Birincil Çalışma Butonları: Yeni Kelime Çalışması + Yeni Gramer Çalışması */}
      <View style={styles.primaryActions}>
        <Pressable
          disabled={!canStartNewStudy}
          onPress={() => router.push({ pathname: '/session', params: { kind: 'STUDY' } })}
          style={({ pressed }) => [
            styles.primaryStudyBtn,
            {
              backgroundColor: studyColor.container,
              opacity: !canStartNewStudy ? 0.45 : pressed ? 0.88 : 1,
            },
          ]}
        >
          <Text style={[styles.primaryStudyIcon, { color: studyColor.content }]}>📖</Text>
          <View style={styles.tileBottom}>
            <Text style={[styles.tileTitle, { color: studyColor.content }]}>
              Yeni Kelime Çalışması
            </Text>
            <Text style={[styles.tileDesc, { color: studyColor.content }]}>
              {canStartNewStudy
                ? `Grup ${state.nextGroup + 1} • ${state.studySize} kelime (YDS öncelikli)`
                : 'Zorunlu tekrar tamamlanınca açılır'}
            </Text>
          </View>
          <Text style={[styles.primaryArrow, { color: studyColor.content }]}>→</Text>
        </Pressable>

        <Pressable
          onPress={() =>
            router.push(
              (nextGrammarTopic
                ? `/grammar/${encodeURIComponent(nextGrammarTopic.id)}`
                : '/grammar') as Href,
            )
          }
          style={({ pressed }) => [
            styles.primaryStudyBtn,
            {
              backgroundColor: grammarColor.container,
              opacity: pressed ? 0.88 : 1,
            },
          ]}
        >
          <Text style={[styles.primaryStudyIcon, { color: grammarColor.content }]}>🎓</Text>
          <View style={styles.tileBottom}>
            <Text style={[styles.tileTitle, { color: grammarColor.content }]}>
              Yeni Gramer Çalışması
            </Text>
            <Text style={[styles.tileDesc, { color: grammarColor.content }]}>
              {completedGrammarIds.length}/{grammarTopics.length} kart •{' '}
              {nextGrammarTopic ? `Sıradaki: ${nextGrammarTopic.title}` : 'Tüm konular'}
            </Text>
          </View>
          <Text style={[styles.primaryArrow, { color: grammarColor.content }]}>→</Text>
        </Pressable>
      </View>

      {/* Ana Modüller */}
      <View style={styles.grid}>
        <Pressable
          onPress={() => router.push('/review')}
          style={({ pressed }) => [
            styles.tile,
            { backgroundColor: reviewColor.container, opacity: pressed ? 0.88 : 1 },
          ]}
        >
          <Text style={[styles.tileIcon, { color: reviewColor.content }]}>🔁</Text>
          <View style={styles.tileBottom}>
            <Text style={[styles.tileTitle, { color: reviewColor.content }]}>Tekrar</Text>
            <Text style={[styles.tileDesc, { color: reviewColor.content }]}>
              {stats.dueSrsCount} SRS • {stats.reviewListCount} yanlış
            </Text>
          </View>
        </Pressable>

        <Pressable
          onPress={() => router.push('/exams')}
          style={({ pressed }) => [
            styles.tile,
            { backgroundColor: examColor.container, opacity: pressed ? 0.88 : 1 },
          ]}
        >
          <Text style={[styles.tileIcon, { color: examColor.content }]}>📝</Text>
          <View style={styles.tileBottom}>
            <Text style={[styles.tileTitle, { color: examColor.content }]}>Sınavlar</Text>
            <Text style={[styles.tileDesc, { color: examColor.content }]}>
              5 şıklı YDS + Yazma
            </Text>
          </View>
        </Pressable>

        <Pressable
          onPress={() => router.push('/by-type')}
          style={({ pressed }) => [
            styles.tile,
            { backgroundColor: byTypeColor.container, opacity: pressed ? 0.88 : 1 },
          ]}
        >
          <Text style={[styles.tileIcon, { color: byTypeColor.content }]}>🧩</Text>
          <View style={styles.tileBottom}>
            <Text style={[styles.tileTitle, { color: byTypeColor.content }]}>Türüne Göre</Text>
            <Text style={[styles.tileDesc, { color: byTypeColor.content }]}>
              7 sözcük türü
            </Text>
          </View>
        </Pressable>

        <Pressable
          onPress={() => router.push('/my-studies')}
          style={({ pressed }) => [
            styles.tile,
            { backgroundColor: studyColor.container, opacity: pressed ? 0.88 : 1 },
          ]}
        >
          <Text style={[styles.tileIcon, { color: studyColor.content }]}>📚</Text>
          <View style={styles.tileBottom}>
            <Text style={[styles.tileTitle, { color: studyColor.content }]}>Benim Çalışmam</Text>
            <Text style={[styles.tileDesc, { color: studyColor.content }]}>
              {userStudies.length} özel deste
            </Text>
          </View>
        </Pressable>

        <Pressable
          onPress={() => router.push('/find')}
          style={({ pressed }) => [
            styles.tile,
            { backgroundColor: findColor.container, opacity: pressed ? 0.88 : 1 },
          ]}
        >
          <Text style={[styles.tileIcon, { color: findColor.content }]}>🔎</Text>
          <View style={styles.tileBottom}>
            <Text style={[styles.tileTitle, { color: findColor.content }]}>Kelime Bul</Text>
            <Text style={[styles.tileDesc, { color: findColor.content }]}>
              {stats.totalWords} kelime • Süzgeçli
            </Text>
          </View>
        </Pressable>
      </View>

      {/* YDS Gramer Kartları */}
      <Pressable
        onPress={() => router.push('/grammar' as Href)}
        style={({ pressed }) => [
          styles.migrateBanner,
          { backgroundColor: grammarColor.container, opacity: pressed ? 0.9 : 1 },
        ]}
      >
        <Text style={[styles.migrateTitle, { color: grammarColor.content }]}>
          📐 YDS Gramer (42 Alt Başlık · 87 Bağlaç/Edat) →
        </Text>
        <Text style={[styles.migrateDesc, { color: grammarColor.content }]}>
          Hızlı formüller, orta seviye & YDS örnekleri, tekil bağlaç/edat tanımları ve ÖSYM tuzakları.
        </Text>
      </Pressable>

      {/* Alt Araç Satırı */}
      <View style={styles.secondaryRow}>
        <Pressable
          onPress={() => router.push('/stats')}
          style={[
            styles.secondaryBtn,
            { backgroundColor: statsColor.container },
          ]}
        >
          <Text style={[styles.secondaryBtnText, { color: statsColor.content }]}>
            📊 İstatistikler
          </Text>
        </Pressable>

        <Pressable
          onPress={() => router.push('/settings')}
          style={[
            styles.secondaryBtn,
            { backgroundColor: palette.surface, borderWidth: 1, borderColor: palette.border },
          ]}
        >
          <Text style={[styles.secondaryBtnText, { color: palette.text }]}>⚙️ Ayarlar</Text>
        </Pressable>
      </View>

      <Pressable
        onPress={() => router.push('/migrate')}
        style={[styles.migrateBanner, { backgroundColor: migrateColor.container }]}
      >
        <Text style={[styles.migrateTitle, { color: migrateColor.content }]}>
          Android ↔ Web Veri Eşitleme (JSON) →
        </Text>
        <Text style={[styles.migrateDesc, { color: migrateColor.content }]}>
          Android yedeğini Supabase&apos;e aktar veya Web ilerlemeni Android için dışa aktar.
        </Text>
      </Pressable>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  center: { flex: 1, alignItems: 'center', justifyContent: 'center' },
  container: { padding: 20, gap: 14 },
  headerRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingTop: 4,
    gap: 12,
  },
  headerText: { flex: 1, gap: 2 },
  headerActions: { flexDirection: 'row', alignItems: 'center', gap: 8 },
  title: { fontSize: 28, fontWeight: '800', letterSpacing: -0.4 },
  subtitle: { fontSize: 13 },
  accountBtn: {
    borderWidth: 1,
    borderRadius: 10,
    paddingHorizontal: 14,
    paddingVertical: 9,
  },
  accountBtnText: { fontSize: 13, fontWeight: '700' },
  summaryCard: {
    borderWidth: 1,
    borderRadius: 14,
    padding: 14,
  },
  summaryRow: { flexDirection: 'row', justifyContent: 'space-between' },
  summaryItem: { alignItems: 'center', flex: 1, gap: 2 },
  summaryVal: { fontSize: 20, fontWeight: '800' },
  summaryLbl: { fontSize: 11, fontWeight: '600' },
  gateBanner: {
    borderWidth: 1.5,
    borderRadius: 14,
    padding: 14,
    gap: 8,
  },
  gateTitle: { fontSize: 15, fontWeight: '800' },
  gateText: { fontSize: 13, lineHeight: 19 },
  gateBtn: {
    borderRadius: 10,
    paddingVertical: 11,
    alignItems: 'center',
  },
  gateBtnText: { fontSize: 14, fontWeight: '700' },
  grid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    justifyContent: 'space-between',
    rowGap: 12,
  },
  primaryActions: {
    gap: 10,
  },
  primaryStudyBtn: {
    borderRadius: 16,
    paddingHorizontal: 16,
    paddingVertical: 15,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
  },
  primaryStudyIcon: { fontSize: 24 },
  primaryArrow: { fontSize: 20, fontWeight: '800', marginLeft: 'auto' },
  tile: {
    width: '48.5%',
    minHeight: 118,
    borderRadius: 16,
    padding: 16,
    justifyContent: 'space-between',
  },
  tileIcon: { fontSize: 24 },
  tileBottom: { flex: 1, gap: 3 },
  tileTitle: { fontSize: 17, fontWeight: '800' },
  tileDesc: { fontSize: 12, opacity: 0.92 },
  secondaryRow: {
    flexDirection: 'row',
    gap: 10,
  },
  secondaryBtn: {
    flex: 1,
    borderRadius: 12,
    paddingVertical: 13,
    alignItems: 'center',
  },
  secondaryBtnText: { fontSize: 14, fontWeight: '700' },
  migrateBanner: {
    borderRadius: 14,
    padding: 14,
    gap: 3,
  },
  migrateTitle: { fontSize: 15, fontWeight: '700' },
  migrateDesc: { fontSize: 12, opacity: 0.92 },
});
