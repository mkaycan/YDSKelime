import { useRouter } from 'expo-router';
import React, { useState } from 'react';
import {
  ActivityIndicator,
  KeyboardAvoidingView,
  Platform,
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

export default function RegisterScreen() {
  const router = useRouter();
  const { palette } = useAppTheme();
  const primaryBtn = getActionColor('NEW_STUDY', palette.isDark);
  const { signUp, isConfigured } = useAuth();

  const [displayName, setDisplayName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);

  const handleSubmit = async () => {
    setError(null);
    setSuccessMsg(null);

    if (password !== confirmPassword) {
      setError('Şifreler birbiriyle eşleşmiyor.');
      return;
    }

    setSubmitting(true);
    const result = await signUp(email, password, displayName);
    setSubmitting(false);

    if (!result.ok) {
      setError(result.message ?? 'Kayıt tamamlanamadı.');
      return;
    }
    if (result.needsEmailConfirmation) {
      setSuccessMsg(
        result.message ??
          'Hesabınız oluşturuldu. Lütfen e-posta adresinizi onayladıktan sonra giriş yapın.',
      );
      return;
    }
    router.replace('/');
  };

  return (
    <KeyboardAvoidingView
      behavior={Platform.OS === 'ios' ? 'padding' : undefined}
      style={[styles.flex, { backgroundColor: palette.background }]}
    >
      <ScrollView contentContainerStyle={styles.container} keyboardShouldPersistTaps="handled">
        <View style={styles.header}>
          <Text style={[styles.badge, { color: palette.primary }]}>YDS KELİME</Text>
          <Text style={[styles.title, { color: palette.text }]}>Yeni Hesap Oluştur</Text>
          <Text style={[styles.subtitle, { color: palette.textMuted }]}>
            2.760 YDS kelimesi, SM-2 aralıklı tekrar ve eski Android ilerlemeni buluta aktarmak için
            ücretsiz hesap aç.
          </Text>
        </View>

        <View
          style={[
            styles.card,
            { backgroundColor: palette.surface, borderColor: palette.border },
          ]}
        >
          <View style={styles.field}>
            <Text style={[styles.label, { color: palette.text }]}>Ad / Takma Ad (isteğe bağlı)</Text>
            <TextInput
              value={displayName}
              onChangeText={setDisplayName}
              placeholder="Örn. Cem"
              placeholderTextColor={palette.textMuted}
              editable={!submitting}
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
            <Text style={[styles.label, { color: palette.text }]}>E-posta</Text>
            <TextInput
              value={email}
              onChangeText={setEmail}
              placeholder="ornek@eposta.com"
              placeholderTextColor={palette.textMuted}
              autoCapitalize="none"
              autoComplete="email"
              keyboardType="email-address"
              editable={!submitting}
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
            <Text style={[styles.label, { color: palette.text }]}>Şifre</Text>
            <TextInput
              value={password}
              onChangeText={setPassword}
              placeholder="En az 6 karakter"
              placeholderTextColor={palette.textMuted}
              secureTextEntry
              autoCapitalize="none"
              editable={!submitting}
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
            <Text style={[styles.label, { color: palette.text }]}>Şifre (Tekrar)</Text>
            <TextInput
              value={confirmPassword}
              onChangeText={setConfirmPassword}
              placeholder="Şifreyi tekrar girin"
              placeholderTextColor={palette.textMuted}
              secureTextEntry
              autoCapitalize="none"
              editable={!submitting}
              onSubmitEditing={handleSubmit}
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

          {error && (
            <View style={styles.errorBox}>
              <Text style={styles.errorText}>{error}</Text>
            </View>
          )}

          {successMsg && (
            <View
              style={[
                styles.successBox,
                { backgroundColor: palette.highlightBg, borderColor: palette.highlightBorder },
              ]}
            >
              <Text style={[styles.successText, { color: palette.text }]}>{successMsg}</Text>
            </View>
          )}

          <Pressable
            onPress={handleSubmit}
            disabled={submitting || !isConfigured}
            style={({ pressed }) => [
              styles.button,
              {
                backgroundColor: primaryBtn.container,
                opacity: submitting || !isConfigured ? 0.55 : pressed ? 0.88 : 1,
              },
            ]}
          >
            {submitting ? (
              <ActivityIndicator color={primaryBtn.content} />
            ) : (
              <Text style={[styles.buttonText, { color: primaryBtn.content }]}>Kayıt Ol</Text>
            )}
          </Pressable>

          {!isConfigured && (
            <Text style={[styles.disabledHint, { color: palette.textMuted }]}>
              Kayıt düğmesi `.env` dosyasında Supabase anahtarları tanımlandığında etkinleşir.
            </Text>
          )}
        </View>

        <View style={styles.footerRow}>
          <Text style={[styles.footerText, { color: palette.textMuted }]}>Zaten hesabın var mı?</Text>
          <Pressable onPress={() => router.push('/(auth)/login')}>
            <Text style={[styles.footerLink, { color: palette.primary }]}>Giriş Yap</Text>
          </Pressable>
        </View>
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  container: {
    padding: 20,
    gap: 18,
    flexGrow: 1,
    justifyContent: 'center',
  },
  header: { gap: 6 },
  badge: {
    fontSize: 12,
    fontWeight: '800',
    letterSpacing: 1.2,
  },
  title: {
    fontSize: 28,
    fontWeight: '800',
    letterSpacing: -0.4,
  },
  subtitle: {
    fontSize: 14,
    lineHeight: 20,
  },
  card: {
    borderWidth: 1,
    borderRadius: 16,
    padding: 18,
    gap: 14,
  },
  field: { gap: 6 },
  label: { fontSize: 13, fontWeight: '600' },
  input: {
    borderWidth: 1,
    borderRadius: 12,
    paddingHorizontal: 14,
    paddingVertical: 12,
    fontSize: 15,
  },
  errorBox: {
    backgroundColor: '#FEE2E2',
    borderRadius: 10,
    padding: 10,
  },
  errorText: {
    color: '#991B1B',
    fontSize: 13,
    fontWeight: '600',
  },
  successBox: {
    borderWidth: 1,
    borderRadius: 10,
    padding: 12,
  },
  successText: {
    fontSize: 13,
    lineHeight: 19,
    fontWeight: '600',
  },
  button: {
    borderRadius: 12,
    paddingVertical: 14,
    alignItems: 'center',
    justifyContent: 'center',
    minHeight: 50,
  },
  buttonText: {
    fontSize: 16,
    fontWeight: '700',
  },
  disabledHint: {
    fontSize: 12,
    textAlign: 'center',
  },
  footerRow: {
    flexDirection: 'row',
    justifyContent: 'center',
    alignItems: 'center',
    gap: 6,
  },
  footerText: { fontSize: 14 },
  footerLink: { fontSize: 14, fontWeight: '700' },
});
