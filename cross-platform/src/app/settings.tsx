import { Stack, useRouter } from 'expo-router';
import React, { useState } from 'react';
import {
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { useAppData } from '@/context/AppDataContext';
import { useAppTheme, type TranslationViewMode } from '@/context/ThemeContext';
import { STUDY_SIZES } from '@/domain/studyRules';
import { getActionColor } from '@/theme/colors';
import type { ThemeMode } from '@/types/database';

const THEME_OPTIONS: { key: ThemeMode; label: string }[] = [
  { key: 'LIGHT', label: 'Aydınlık' },
  { key: 'DARK', label: 'Karanlık' },
  { key: 'SYSTEM', label: 'Sistem' },
];

const TRANSLATION_VIEW_OPTIONS: { key: TranslationViewMode; label: string }[] = [
  { key: 'INTERLINEAR', label: 'İnterlineer (Kutucuklu)' },
  { key: 'NORMAL', label: 'Normal Cümle Çevirisi' },
];

export default function SettingsScreen() {
  const router = useRouter();
  const { palette, mode, setThemeMode, translationView, setTranslationView } = useAppTheme();
  const { state, setStudySize, addUserWord, resetAllProgress } = useAppData();

  const studyColor = getActionColor('NEW_STUDY', palette.isDark);
  const addColor = getActionColor('ADD_WORD', palette.isDark);
  const wrongColor = getActionColor('WRONG', palette.isDark);

  const [word, setWord] = useState('');
  const [turkish, setTurkish] = useState('');
  const [exampleEn, setExampleEn] = useState('');
  const [exampleTr, setExampleTr] = useState('');
  const [wordMsg, setWordMsg] = useState<{ ok: boolean; text: string } | null>(null);
  const [resetConfirm, setResetConfirm] = useState('');
  const [resetDone, setResetDone] = useState(false);

  const handleAddWord = async () => {
    setWordMsg(null);
    const res = await addUserWord({ word, turkish, exampleEn, exampleTr });
    if (!res.ok) {
      setWordMsg({ ok: false, text: res.error ?? 'Kelime eklenemedi.' });
      return;
    }
    setWord('');
    setTurkish('');
    setExampleEn('');
    setExampleTr('');
    setWordMsg({ ok: true, text: 'Kelime havuzuna eklendi!' });
  };

  const handleReset = async () => {
    if (resetConfirm.trim().toUpperCase() !== 'SIFIRLA') return;
    await resetAllProgress();
    setResetConfirm('');
    setResetDone(true);
  };

  return (
    <>
      <Stack.Screen options={{ title: 'Ayarlar' }} />
      <ScrollView
        contentContainerStyle={styles.container}
        style={{ flex: 1, backgroundColor: palette.background }}
        keyboardShouldPersistTaps="handled"
      >
        {/* Profil ve Şifre Değiştir */}
        <Pressable
          onPress={() => router.push('/profile')}
          style={[
            styles.card,
            { backgroundColor: palette.surface, borderColor: palette.highlightBorder },
          ]}
        >
          <Text style={[styles.cardTitle, { color: palette.highlightBorder }]}>
            👤 Profil ve Şifre Değiştir →
          </Text>
          <Text style={[styles.desc, { color: palette.textMuted }]}>
            Hesap bilgilerini görüntüle, görünen adını düzenle veya şifreni değiştir.
          </Text>
        </Pressable>

        {/* Tema Seçimi */}
        <View
          style={[
            styles.card,
            { backgroundColor: palette.surface, borderColor: palette.border },
          ]}
        >
          <Text style={[styles.cardTitle, { color: palette.text }]}>Tema</Text>
          <View style={styles.sizeRow}>
            {THEME_OPTIONS.map((opt) => {
              const active = mode === opt.key;
              return (
                <Pressable
                  key={opt.key}
                  onPress={() => void setThemeMode(opt.key)}
                  style={[
                    styles.sizeBtn,
                    {
                      backgroundColor: active ? studyColor.container : palette.surfaceVariant,
                      borderColor: active ? studyColor.container : palette.border,
                    },
                  ]}
                >
                  <Text
                    style={[
                      styles.sizeText,
                      { color: active ? studyColor.content : palette.text },
                    ]}
                  >
                    {opt.label}
                  </Text>
                </Pressable>
              );
            })}
          </View>
        </View>

        {/* Cümle Çeviri Görünümü */}
        <View
          style={[
            styles.card,
            { backgroundColor: palette.surface, borderColor: palette.border },
          ]}
        >
          <Text style={[styles.cardTitle, { color: palette.text }]}>
            Cümle Çeviri Görünümü
          </Text>
          <View style={styles.sizeRow}>
            {TRANSLATION_VIEW_OPTIONS.map((opt) => {
              const active = translationView === opt.key;
              return (
                <Pressable
                  key={opt.key}
                  onPress={() => void setTranslationView(opt.key)}
                  style={[
                    styles.sizeBtn,
                    {
                      backgroundColor: active ? studyColor.container : palette.surfaceVariant,
                      borderColor: active ? studyColor.container : palette.border,
                    },
                  ]}
                >
                  <Text
                    style={[
                      styles.sizeText,
                      { fontSize: 13, color: active ? studyColor.content : palette.text },
                    ]}
                  >
                    {opt.label}
                  </Text>
                </Pressable>
              );
            })}
          </View>
        </View>

        {/* Çalışma Boyutu */}
        <View
          style={[
            styles.card,
            { backgroundColor: palette.surface, borderColor: palette.border },
          ]}
        >
          <Text style={[styles.cardTitle, { color: palette.text }]}>
            Bir Çalışmadaki Kelime Sayısı
          </Text>
          <View style={styles.sizeRow}>
            {STUDY_SIZES.map((s) => {
              const active = state.studySize === s;
              return (
                <Pressable
                  key={s}
                  onPress={() => void setStudySize(s)}
                  style={[
                    styles.sizeBtn,
                    {
                      backgroundColor: active ? studyColor.container : palette.surfaceVariant,
                      borderColor: active ? studyColor.container : palette.border,
                    },
                  ]}
                >
                  <Text
                    style={[
                      styles.sizeText,
                      { color: active ? studyColor.content : palette.text },
                    ]}
                  >
                    {s}
                  </Text>
                </Pressable>
              );
            })}
          </View>
        </View>

        {/* Yeni Kelime Ekle */}
        <View
          style={[
            styles.card,
            { backgroundColor: palette.surface, borderColor: palette.border },
          ]}
        >
          <Text style={[styles.cardTitle, { color: palette.text }]}>Kendi Kelimeni Ekle</Text>
          <TextInput
            value={word}
            onChangeText={setWord}
            placeholder="İngilizce kelime (örn. ubiquitous)"
            placeholderTextColor={palette.textMuted}
            style={[
              styles.input,
              {
                color: palette.text,
                backgroundColor: palette.surfaceVariant,
                borderColor: palette.border,
              },
            ]}
          />
          <TextInput
            value={turkish}
            onChangeText={setTurkish}
            placeholder="Türkçe anlam (örn. her yerde bulunan)"
            placeholderTextColor={palette.textMuted}
            style={[
              styles.input,
              {
                color: palette.text,
                backgroundColor: palette.surfaceVariant,
                borderColor: palette.border,
              },
            ]}
          />
          <TextInput
            value={exampleEn}
            onChangeText={setExampleEn}
            placeholder="Örnek cümle EN (isteğe bağlı)"
            placeholderTextColor={palette.textMuted}
            style={[
              styles.input,
              {
                color: palette.text,
                backgroundColor: palette.surfaceVariant,
                borderColor: palette.border,
              },
            ]}
          />
          <TextInput
            value={exampleTr}
            onChangeText={setExampleTr}
            placeholder="Örnek cümle TR (isteğe bağlı)"
            placeholderTextColor={palette.textMuted}
            style={[
              styles.input,
              {
                color: palette.text,
                backgroundColor: palette.surfaceVariant,
                borderColor: palette.border,
              },
            ]}
          />
          {wordMsg && (
            <Text
              style={[
                styles.msg,
                { color: wordMsg.ok ? palette.correctGreen : wrongColor.container },
              ]}
            >
              {wordMsg.text}
            </Text>
          )}
          <Pressable
            onPress={() => void handleAddWord()}
            style={[styles.btn, { backgroundColor: addColor.container }]}
          >
            <Text style={[styles.btnText, { color: addColor.content }]}>Kelimeyi Kaydet</Text>
          </Pressable>
        </View>

        {/* Veri Aktarımı */}
        <Pressable
          onPress={() => router.push('/migrate')}
          style={[
            styles.card,
            { backgroundColor: palette.surface, borderColor: palette.border },
          ]}
        >
          <Text style={[styles.cardTitle, { color: palette.primary }]}>
            Eski Android Verilerini Supabase Hesabına Aktar →
          </Text>
          <Text style={[styles.desc, { color: palette.textMuted }]}>
            JSON yedek veya kelime listesi yükleyerek eski ilerlemeni taşı.
          </Text>
        </Pressable>

        {/* Çalışmaları Sıfırla (Ekran içi güvenli onay) */}
        <View
          style={[
            styles.card,
            { backgroundColor: palette.surface, borderColor: wrongColor.container },
          ]}
        >
          <Text style={[styles.cardTitle, { color: wrongColor.container }]}>
            İlerlemeyi Sıfırla
          </Text>
          <Text style={[styles.desc, { color: palette.textMuted }]}>
            Tüm çalışma ilerlemesini, tekrar listelerini ve deneme geçmişini temizlemek için aşağıya{' '}
            <Text style={{ fontWeight: '800' }}>SIFIRLA</Text> yazıp onaylayın.
          </Text>
          <TextInput
            value={resetConfirm}
            onChangeText={setResetConfirm}
            placeholder="SIFIRLA"
            placeholderTextColor={palette.textMuted}
            autoCapitalize="characters"
            style={[
              styles.input,
              {
                color: palette.text,
                backgroundColor: palette.surfaceVariant,
                borderColor: palette.border,
              },
            ]}
          />
          <Pressable
            disabled={resetConfirm.trim().toUpperCase() !== 'SIFIRLA'}
            onPress={() => void handleReset()}
            style={[
              styles.btn,
              {
                backgroundColor: wrongColor.container,
                opacity: resetConfirm.trim().toUpperCase() !== 'SIFIRLA' ? 0.45 : 1,
              },
            ]}
          >
            <Text style={[styles.btnText, { color: wrongColor.content }]}>
              Tüm İlerlemeyi Sıfırla
            </Text>
          </Pressable>
          {resetDone && (
            <Text style={[styles.msg, { color: palette.correctGreen }]}>
              İlerleme sıfırlandı.
            </Text>
          )}
        </View>
      </ScrollView>
    </>
  );
}

const styles = StyleSheet.create({
  container: { padding: 18, gap: 14 },
  card: { borderWidth: 1, borderRadius: 16, padding: 16, gap: 10 },
  cardTitle: { fontSize: 16, fontWeight: '800' },
  desc: { fontSize: 13, lineHeight: 19 },
  sizeRow: { flexDirection: 'row', gap: 8 },
  sizeBtn: {
    flex: 1,
    borderWidth: 1,
    borderRadius: 10,
    paddingVertical: 11,
    alignItems: 'center',
  },
  sizeText: { fontSize: 15, fontWeight: '700' },
  input: {
    borderWidth: 1,
    borderRadius: 10,
    paddingHorizontal: 12,
    paddingVertical: 10,
    fontSize: 14,
  },
  btn: { borderRadius: 12, paddingVertical: 13, alignItems: 'center' },
  btnText: { fontSize: 14, fontWeight: '700' },
  msg: { fontSize: 13, fontWeight: '700' },
});
