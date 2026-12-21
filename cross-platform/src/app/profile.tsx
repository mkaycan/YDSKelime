import { Stack, useRouter } from 'expo-router';
import React, { useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { useAuth } from '@/context/AuthContext';
import { useAppTheme } from '@/context/ThemeContext';
import { getActionColor } from '@/theme/colors';

export default function ProfileScreen() {
  const router = useRouter();
  const { palette } = useAppTheme();
  const { user, isConfigured, updatePassword, updateDisplayName, signOut } = useAuth();

  const studyColor = getActionColor('NEW_STUDY', palette.isDark);
  const reviewColor = getActionColor('REVIEW', palette.isDark);
  const wrongColor = getActionColor('WRONG', palette.isDark);

  const initialName =
    typeof user?.user_metadata?.display_name === 'string' ? user.user_metadata.display_name : '';
  const role =
    typeof user?.app_metadata?.role === 'string' && user.app_metadata.role === 'admin'
      ? 'Yönetici (Admin)'
      : 'Standart Üye';

  const [displayName, setDisplayName] = useState(initialName);
  const [savingName, setSavingName] = useState(false);
  const [nameFeedback, setNameFeedback] = useState<{ ok: boolean; text: string } | null>(null);

  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [savingPassword, setSavingPassword] = useState(false);
  const [passwordFeedback, setPasswordFeedback] = useState<{ ok: boolean; text: string } | null>(
    null,
  );

  const handleSaveName = async () => {
    setNameFeedback(null);
    setSavingName(true);
    const res = await updateDisplayName(displayName);
    setSavingName(false);
    setNameFeedback({
      ok: res.ok,
      text: res.message ?? (res.ok ? 'Profil adınız güncellendi.' : 'Güncellenemedi.'),
    });
  };

  const handleChangePassword = async () => {
    setPasswordFeedback(null);
    if (newPassword.length < 6) {
      setPasswordFeedback({ ok: false, text: 'Yeni şifre en az 6 karakter olmalıdır.' });
      return;
    }
    if (newPassword !== confirmPassword) {
      setPasswordFeedback({ ok: false, text: 'Yeni şifreler birbiriyle eşleşmiyor.' });
      return;
    }
    setSavingPassword(true);
    const res = await updatePassword(newPassword);
    setSavingPassword(false);
    if (res.ok) {
      setNewPassword('');
      setConfirmPassword('');
    }
    setPasswordFeedback({
      ok: res.ok,
      text: res.message ?? (res.ok ? 'Şifreniz güncellendi.' : 'Şifre değiştirilemedi.'),
    });
  };

  const handleSignOut = async () => {
    await signOut();
    router.replace('/(auth)/login');
  };

  return (
    <>
      <Stack.Screen options={{ title: 'Profil ve Hesap' }} />
      <ScrollView
        contentContainerStyle={styles.container}
        style={{ flex: 1, backgroundColor: palette.background }}
        keyboardShouldPersistTaps="handled"
      >
        {/* Hesap Özeti */}
        <View
          style={[
            styles.card,
            { backgroundColor: palette.surface, borderColor: palette.border },
          ]}
        >
          <View style={styles.rowBetween}>
            <Text style={[styles.cardTitle, { color: palette.text }]}>Hesap Bilgileri</Text>
            <View style={[styles.roleBadge, { backgroundColor: palette.highlightBg }]}>
              <Text style={[styles.roleBadgeText, { color: palette.highlightBorder }]}>{role}</Text>
            </View>
          </View>

          <View style={styles.infoRow}>
            <Text style={[styles.infoLabel, { color: palette.textMuted }]}>E-posta</Text>
            <Text style={[styles.infoValue, { color: palette.text }]}>
              {user?.email ?? 'Giriş yapılmadı'}
            </Text>
          </View>

          {user?.created_at && (
            <View style={styles.infoRow}>
              <Text style={[styles.infoLabel, { color: palette.textMuted }]}>Üyelik Tarihi</Text>
              <Text style={[styles.infoValue, { color: palette.text }]}>
                {new Date(user.created_at).toLocaleDateString('tr-TR')}
              </Text>
            </View>
          )}
        </View>

        {/* Görünen Ad */}
        <View
          style={[
            styles.card,
            { backgroundColor: palette.surface, borderColor: palette.border },
          ]}
        >
          <Text style={[styles.cardTitle, { color: palette.text }]}>Görünen Ad</Text>
          <TextInput
            value={displayName}
            onChangeText={setDisplayName}
            placeholder="Adınız veya takma adınız"
            placeholderTextColor={palette.textMuted}
            editable={Boolean(user) && !savingName}
            style={[
              styles.input,
              {
                color: palette.text,
                backgroundColor: palette.surfaceVariant,
                borderColor: palette.border,
              },
            ]}
          />
          {nameFeedback && (
            <Text
              style={[
                styles.feedback,
                { color: nameFeedback.ok ? palette.correctGreen : wrongColor.container },
              ]}
            >
              {nameFeedback.text}
            </Text>
          )}
          <Pressable
            disabled={!user || !isConfigured || savingName}
            onPress={() => void handleSaveName()}
            style={[
              styles.btn,
              {
                backgroundColor: reviewColor.container,
                opacity: !user || !isConfigured || savingName ? 0.5 : 1,
              },
            ]}
          >
            {savingName ? (
              <ActivityIndicator color={reviewColor.content} />
            ) : (
              <Text style={[styles.btnText, { color: reviewColor.content }]}>
                Profil Adını Kaydet
              </Text>
            )}
          </Pressable>
        </View>

        {/* Şifre Değiştir */}
        <View
          style={[
            styles.card,
            { backgroundColor: palette.surface, borderColor: palette.border },
          ]}
        >
          <Text style={[styles.cardTitle, { color: palette.text }]}>Şifre Değiştir</Text>
          <Text style={[styles.desc, { color: palette.textMuted }]}>
            Yeni şifreniz en az 6 karakter olmalıdır. Değişiklik anında geçerli olur.
          </Text>

          <View style={styles.field}>
            <Text style={[styles.label, { color: palette.text }]}>Yeni Şifre</Text>
            <TextInput
              value={newPassword}
              onChangeText={setNewPassword}
              placeholder="En az 6 karakter"
              placeholderTextColor={palette.textMuted}
              secureTextEntry
              autoCapitalize="none"
              editable={Boolean(user) && !savingPassword}
              style={[
                styles.input,
                {
                  color: palette.text,
                  backgroundColor: palette.surfaceVariant,
                  borderColor: palette.border,
                },
              ]}
            />
          </View>

          <View style={styles.field}>
            <Text style={[styles.label, { color: palette.text }]}>Yeni Şifre (Tekrar)</Text>
            <TextInput
              value={confirmPassword}
              onChangeText={setConfirmPassword}
              placeholder="Yeni şifreyi tekrar girin"
              placeholderTextColor={palette.textMuted}
              secureTextEntry
              autoCapitalize="none"
              editable={Boolean(user) && !savingPassword}
              onSubmitEditing={() => void handleChangePassword()}
              style={[
                styles.input,
                {
                  color: palette.text,
                  backgroundColor: palette.surfaceVariant,
                  borderColor: palette.border,
                },
              ]}
            />
          </View>

          {passwordFeedback && (
            <View
              style={[
                styles.feedbackBox,
                {
                  backgroundColor: passwordFeedback.ok ? palette.highlightBg : '#FEE2E2',
                  borderColor: passwordFeedback.ok ? palette.correctGreen : '#FCA5A5',
                },
              ]}
            >
              <Text
                style={[
                  styles.feedback,
                  { color: passwordFeedback.ok ? palette.correctGreen : '#991B1B' },
                ]}
              >
                {passwordFeedback.text}
              </Text>
            </View>
          )}

          <Pressable
            disabled={!user || !isConfigured || savingPassword}
            onPress={() => void handleChangePassword()}
            style={[
              styles.btn,
              {
                backgroundColor: studyColor.container,
                opacity: !user || !isConfigured || savingPassword ? 0.5 : 1,
              },
            ]}
          >
            {savingPassword ? (
              <ActivityIndicator color={studyColor.content} />
            ) : (
              <Text style={[styles.btnText, { color: studyColor.content }]}>Şifreyi Güncelle</Text>
            )}
          </Pressable>

          {!user && (
            <Text style={[styles.disabledHint, { color: palette.textMuted }]}>
              Şifre değiştirmek için önce hesabınıza giriş yapmanız gerekir.
            </Text>
          )}
        </View>

        {/* Çıkış */}
        {user && (
          <Pressable
            onPress={() => void handleSignOut()}
            style={[
              styles.logoutBtn,
              { backgroundColor: palette.surface, borderColor: wrongColor.container },
            ]}
          >
            <Text style={[styles.logoutText, { color: wrongColor.container }]}>
              Hesaptan Çıkış Yap
            </Text>
          </Pressable>
        )}
      </ScrollView>
    </>
  );
}

const styles = StyleSheet.create({
  container: { padding: 18, gap: 14 },
  card: { borderWidth: 1, borderRadius: 16, padding: 16, gap: 10 },
  rowBetween: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 8,
  },
  cardTitle: { fontSize: 16, fontWeight: '800' },
  roleBadge: { paddingHorizontal: 10, paddingVertical: 4, borderRadius: 999 },
  roleBadgeText: { fontSize: 12, fontWeight: '700' },
  infoRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    paddingVertical: 4,
  },
  infoLabel: { fontSize: 13, fontWeight: '600' },
  infoValue: { fontSize: 14, fontWeight: '700' },
  desc: { fontSize: 13, lineHeight: 19 },
  field: { gap: 6 },
  label: { fontSize: 13, fontWeight: '600' },
  input: {
    borderWidth: 1,
    borderRadius: 10,
    paddingHorizontal: 12,
    paddingVertical: 11,
    fontSize: 15,
  },
  btn: {
    borderRadius: 12,
    paddingVertical: 13,
    alignItems: 'center',
    justifyContent: 'center',
    minHeight: 48,
  },
  btnText: { fontSize: 14, fontWeight: '700' },
  feedbackBox: { borderWidth: 1, borderRadius: 10, padding: 10 },
  feedback: { fontSize: 13, fontWeight: '700' },
  disabledHint: { fontSize: 12, textAlign: 'center' },
  logoutBtn: {
    borderWidth: 1.5,
    borderRadius: 12,
    paddingVertical: 13,
    alignItems: 'center',
  },
  logoutText: { fontSize: 14, fontWeight: '700' },
});
