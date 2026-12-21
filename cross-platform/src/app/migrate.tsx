import { Stack } from 'expo-router';
import React, { useEffect, useMemo, useState } from 'react';
import {
  ActivityIndicator,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { useAppData } from '@/context/AppDataContext';
import { useAuth } from '@/context/AuthContext';
import { useAppTheme } from '@/context/ThemeContext';
import {
  clearLocalLegacyBackup,
  migrateLegacyDataToSupabase,
  parseLegacyInput,
  previewLegacyPayload,
  readLocalLegacyBackup,
  type LegacyBackupPayload,
  type MigrationReport,
} from '@/lib/migration';
import { getSupabaseClient } from '@/lib/supabase';
import { getActionColor } from '@/theme/colors';

export default function MigrateScreen() {
  const { palette } = useAppTheme();
  const addWordColor = getActionColor('ADD_WORD', palette.isDark);
  const studyColor = getActionColor('NEW_STUDY', palette.isDark);
  const reviewColor = getActionColor('REVIEW', palette.isDark);
  const { user, isConfigured } = useAuth();
  const { exportBackupJsonForAndroid, refreshFromCloud } = useAppData();
  const [exportNotice, setExportNotice] = useState<string | null>(null);

  const handleExportForAndroid = () => {
    const json = exportBackupJsonForAndroid();
    if (Platform.OS === 'web' && typeof document !== 'undefined') {
      const blob = new Blob([json], { type: 'application/json;charset=utf-8' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'yds_kelime_web_yedek.json';
      a.click();
      URL.revokeObjectURL(url);
      setExportNotice(
        "yds_kelime_web_yedek.json indirildi. Android uygulamasında Ayarlar → 'Web / JSON Yedeğini İçe Aktar' ile yükleyebilirsin.",
      );
    } else {
      setRawText(json);
      setFileName('Web Dışa Aktarım JSON');
      setExportNotice('JSON metni aşağıya yerleştirildi; kopyalayıp Android uygulamasına aktarabilirsin.');
    }
  };

  const [rawText, setRawText] = useState('');
  const [fileName, setFileName] = useState<string | null>(null);
  const [localBackup, setLocalBackup] = useState<LegacyBackupPayload | null>(null);
  const [running, setRunning] = useState(false);
  const [progress, setProgress] = useState({ percent: 0, label: '' });
  const [error, setError] = useState<string | null>(null);
  const [report, setReport] = useState<MigrationReport | null>(null);

  useEffect(() => {
    readLocalLegacyBackup().then(setLocalBackup).catch(() => {});
  }, []);

  const parsedResult = useMemo(() => {
    if (!rawText.trim()) return { payload: null, preview: null, parseError: null };
    try {
      const payload = parseLegacyInput(rawText);
      return { payload, preview: previewLegacyPayload(payload), parseError: null };
    } catch (err) {
      return {
        payload: null,
        preview: null,
        parseError: err instanceof Error ? err.message : 'Veri okunamadı.',
      };
    }
  }, [rawText]);

  const handlePickWebFile = () => {
    if (Platform.OS !== 'web' || typeof document === 'undefined') return;
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = '.json,.txt,.csv,.tsv';
    input.onchange = () => {
      const file = input.files?.[0];
      if (!file) return;
      setFileName(file.name);
      const reader = new FileReader();
      reader.onload = () => {
        setRawText(typeof reader.result === 'string' ? reader.result : '');
        setError(null);
        setReport(null);
      };
      reader.readAsText(file, 'utf-8');
    };
    input.click();
  };

  const handleLoadLocalBackup = () => {
    if (!localBackup) return;
    setRawText(JSON.stringify(localBackup, null, 2));
    setFileName('Yerel Cihaz Yedeği (AsyncStorage)');
    setError(null);
    setReport(null);
  };

  const handleMigrate = async () => {
    setError(null);
    setReport(null);

    const supabase = getSupabaseClient();
    if (!supabase || !isConfigured) {
      setError('Aktarım için önce `.env` içinde Supabase bağlantısı tanımlanmalıdır.');
      return;
    }
    if (!user) {
      setError('Aktarım yapmak için önce hesabınıza giriş yapın.');
      return;
    }
    if (!parsedResult.payload) {
      setError(parsedResult.parseError ?? 'Önce aktarılacak veriyi seçin veya yapıştırın.');
      return;
    }

    setRunning(true);
    setProgress({ percent: 2, label: 'Başlatılıyor...' });
    try {
      const result = await migrateLegacyDataToSupabase(
        supabase,
        user.id,
        parsedResult.payload,
        (percent, label) => setProgress({ percent, label }),
      );
      setReport(result);
      void refreshFromCloud({ silent: true });
      if (fileName === 'Yerel Cihaz Yedeği (AsyncStorage)') {
        await clearLocalLegacyBackup();
        setLocalBackup(null);
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Aktarım sırasında hata oluştu.');
    } finally {
      setRunning(false);
    }
  };

  const canMigrate = Boolean(isConfigured && user && parsedResult.payload && !running);

  return (
    <>
      <Stack.Screen options={{ title: 'Eski Verileri Aktar' }} />
      <ScrollView
        contentContainerStyle={styles.container}
        style={{ flex: 1, backgroundColor: palette.background }}
      >
        <View style={styles.header}>
          <Text style={[styles.title, { color: palette.text }]}>
            Android ↔ Web (Supabase) Veri Eşitleme
          </Text>
          <Text style={[styles.subtitle, { color: palette.textMuted }]}>
            Android uygulamasında Ayarlar → &quot;JSON Yedek Dışa Aktar&quot; ile aldığın dosyayı
            buradan Supabase hesabına aktarabilir; ya da Web&apos;deki güncel ilerlemeni Android
            için JSON olarak indirebilirsin.
          </Text>
        </View>

        <View
          style={[
            styles.card,
            { backgroundColor: palette.surface, borderColor: reviewColor.container },
          ]}
        >
          <Text style={[styles.cardTitle, { color: palette.text }]}>
            Web → Android Yedek Dışa Aktar
          </Text>
          <Pressable
            onPress={handleExportForAndroid}
            style={[styles.secondaryBtn, { backgroundColor: reviewColor.container }]}
          >
            <Text style={[styles.secondaryBtnText, { color: reviewColor.content }]}>
              Android İçin JSON Yedek İndir ↓
            </Text>
          </Pressable>
          {exportNotice && (
            <Text style={[styles.reportLine, { color: palette.correctGreen }]}>{exportNotice}</Text>
          )}
        </View>

        {localBackup && (
          <View
            style={[
              styles.card,
              { backgroundColor: palette.highlightBg, borderColor: palette.highlightBorder },
            ]}
          >
            <Text style={[styles.cardTitle, { color: palette.text }]}>
              Cihazda yerel yedek bulundu ({localBackup.words.length} kayıt)
            </Text>
            <Pressable
              onPress={handleLoadLocalBackup}
              style={[styles.secondaryBtn, { backgroundColor: addWordColor.container }]}
            >
              <Text style={[styles.secondaryBtnText, { color: addWordColor.content }]}>
                Yerel Yedeği Yükle
              </Text>
            </Pressable>
          </View>
        )}

        <View
          style={[
            styles.card,
            { backgroundColor: palette.surface, borderColor: palette.border },
          ]}
        >
          <View style={styles.rowBetween}>
            <Text style={[styles.cardTitle, { color: palette.text }]}>1. Kaynak Veri</Text>
            {Platform.OS === 'web' && (
              <Pressable
                onPress={handlePickWebFile}
                style={[styles.fileBtn, { backgroundColor: addWordColor.container }]}
              >
                <Text style={[styles.fileBtnText, { color: addWordColor.content }]}>
                  Dosya Seç (.json / .csv)
                </Text>
              </Pressable>
            )}
          </View>

          {fileName && (
            <Text style={[styles.fileTag, { color: palette.primary }]}>Seçili: {fileName}</Text>
          )}

          <TextInput
            value={rawText}
            onChangeText={(t) => {
              setRawText(t);
              setError(null);
              setReport(null);
            }}
            multiline
            numberOfLines={7}
            placeholder={
              'Android JSON yedeğini buraya yapıştırın veya satır başına:\nubiquitous = her yerde bulunan\nmitigate = hafifletmek, azaltmak'
            }
            placeholderTextColor={palette.textMuted}
            textAlignVertical="top"
            style={[
              styles.textArea,
              {
                color: palette.text,
                backgroundColor: palette.surfaceVariant,
                borderColor: palette.border,
              },
            ]}
          />

          {parsedResult.parseError && (
            <View style={styles.errorBox}>
              <Text style={styles.errorText}>{parsedResult.parseError}</Text>
            </View>
          )}
        </View>

        {parsedResult.preview && (
          <View
            style={[
              styles.card,
              { backgroundColor: palette.surface, borderColor: palette.border },
            ]}
          >
            <Text style={[styles.cardTitle, { color: palette.text }]}>2. Aktarım Önizlemesi</Text>
            <View style={styles.statGrid}>
              <StatPill label="Toplam Kayıt" value={parsedResult.preview.totalWords} palette={palette} />
              <StatPill label="Özel Kelime" value={parsedResult.preview.userWords} palette={palette} />
              <StatPill label="İlerleme" value={parsedResult.preview.progressWords} palette={palette} />
              <StatPill label="Favori" value={parsedResult.preview.favoriteCount} palette={palette} />
              <StatPill label="Yanlış Listesi" value={parsedResult.preview.reviewListCount} palette={palette} />
              <StatPill label="Özel Deste" value={parsedResult.preview.customDecks} palette={palette} />
            </View>
          </View>
        )}

        {running && (
          <View
            style={[
              styles.card,
              { backgroundColor: palette.surface, borderColor: palette.border },
            ]}
          >
            <View style={styles.rowBetween}>
              <Text style={[styles.progressLabel, { color: palette.text }]}>{progress.label}</Text>
              <Text style={[styles.progressLabel, { color: palette.primary }]}>
                %{progress.percent}
              </Text>
            </View>
            <View style={[styles.progressTrack, { backgroundColor: palette.surfaceVariant }]}>
              <View
                style={[
                  styles.progressFill,
                  { width: `${progress.percent}%`, backgroundColor: studyColor.container },
                ]}
              />
            </View>
          </View>
        )}

        {error && (
          <View style={styles.errorBox}>
            <Text style={styles.errorText}>{error}</Text>
          </View>
        )}

        {report && (
          <View
            style={[
              styles.card,
              { backgroundColor: palette.highlightBg, borderColor: palette.correctGreen },
            ]}
          >
            <Text style={[styles.cardTitle, { color: palette.correctGreen }]}>
              Aktarım Başarıyla Tamamlandı
            </Text>
            <Text style={[styles.reportLine, { color: palette.text }]}>
              • Eklenen kullanıcı kelimesi: {report.userWordsUpserted}
            </Text>
            <Text style={[styles.reportLine, { color: palette.text }]}>
              • Eşitlenen ilerleme (SM-2 dahil): {report.progressUpserted}
            </Text>
            <Text style={[styles.reportLine, { color: palette.text }]}>
              • Oluşturulan özel deste: {report.customDecksCreated} ({report.deckCardsLinked} kart
              bağlandı)
            </Text>
            <Text style={[styles.reportLine, { color: palette.text }]}>
              • Genel istatistikler: {report.stateSynced ? 'Eşitlendi' : 'Değişiklik yok'}
            </Text>
            {report.warnings.map((w, i) => (
              <Text key={i} style={[styles.warningLine, { color: palette.textMuted }]}>
                Uyarı: {w}
              </Text>
            ))}
          </View>
        )}

        <Pressable
          onPress={handleMigrate}
          disabled={!canMigrate}
          style={({ pressed }) => [
            styles.primaryBtn,
            {
              backgroundColor: studyColor.container,
              opacity: !canMigrate ? 0.5 : pressed ? 0.88 : 1,
            },
          ]}
        >
          {running ? (
            <ActivityIndicator color={studyColor.content} />
          ) : (
            <Text style={[styles.primaryBtnText, { color: studyColor.content }]}>
              Tek Tıkla Supabase Hesabıma Aktar
            </Text>
          )}
        </Pressable>

        {!canMigrate && !running && (
          <Text style={[styles.disabledHint, { color: palette.textMuted }]}>
            {!isConfigured
              ? 'Aktarım düğmesi `.env` içinde Supabase bağlantısı tanımlandığında açılır.'
              : !user
                ? 'Aktarım yapmak için önce hesabınıza giriş yapmanız gerekir.'
                : 'Devam etmek için yukarıya geçerli bir JSON yedeği veya kelime listesi girin.'}
          </Text>
        )}
      </ScrollView>
    </>
  );
}

function StatPill({
  label,
  value,
  palette,
}: {
  label: string;
  value: number;
  palette: ReturnType<typeof useAppTheme>['palette'];
}) {
  return (
    <View style={[styles.statPill, { backgroundColor: palette.surfaceVariant }]}>
      <Text style={[styles.statValue, { color: palette.text }]}>{value}</Text>
      <Text style={[styles.statLabel, { color: palette.textMuted }]}>{label}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    padding: 20,
    gap: 16,
  },
  header: { gap: 6 },
  title: { fontSize: 22, fontWeight: '800' },
  subtitle: { fontSize: 13, lineHeight: 20 },
  card: {
    borderWidth: 1,
    borderRadius: 14,
    padding: 14,
    gap: 10,
  },
  cardTitle: { fontSize: 15, fontWeight: '700' },
  rowBetween: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 8,
  },
  fileBtn: {
    paddingHorizontal: 12,
    paddingVertical: 8,
    borderRadius: 10,
  },
  fileBtnText: { fontSize: 12, fontWeight: '700' },
  fileTag: { fontSize: 12, fontWeight: '600' },
  textArea: {
    borderWidth: 1,
    borderRadius: 12,
    padding: 12,
    minHeight: 150,
    fontSize: 13,
    fontFamily: Platform.OS === 'web' ? 'monospace' : undefined,
  },
  statGrid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 8,
  },
  statPill: {
    width: '31%',
    borderRadius: 10,
    padding: 10,
    alignItems: 'center',
    gap: 2,
  },
  statValue: { fontSize: 18, fontWeight: '800' },
  statLabel: { fontSize: 11, textAlign: 'center' },
  progressLabel: { fontSize: 13, fontWeight: '600' },
  progressTrack: {
    height: 8,
    borderRadius: 999,
    overflow: 'hidden',
  },
  progressFill: { height: '100%', borderRadius: 999 },
  primaryBtn: {
    borderRadius: 14,
    paddingVertical: 15,
    alignItems: 'center',
    justifyContent: 'center',
    minHeight: 52,
  },
  primaryBtnText: { fontSize: 15, fontWeight: '700' },
  secondaryBtn: {
    borderRadius: 10,
    paddingVertical: 10,
    alignItems: 'center',
  },
  secondaryBtnText: { fontSize: 13, fontWeight: '700' },
  disabledHint: { fontSize: 12, textAlign: 'center', lineHeight: 18 },
  errorBox: {
    backgroundColor: '#FEE2E2',
    borderRadius: 10,
    padding: 10,
  },
  errorText: { color: '#991B1B', fontSize: 13, fontWeight: '600' },
  reportLine: { fontSize: 13, lineHeight: 20 },
  warningLine: { fontSize: 12, lineHeight: 18 },
});
