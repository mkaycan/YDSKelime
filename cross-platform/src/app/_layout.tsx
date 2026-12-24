import { Stack, useRouter, useSegments } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import React, { useEffect } from 'react';
import { ActivityIndicator, StyleSheet, View } from 'react-native';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { ResponsiveShell } from '@/components/ResponsiveShell';
import { AppDataProvider } from '@/context/AppDataContext';
import { AuthProvider, useAuth } from '@/context/AuthContext';
import { ThemeProvider, useAppTheme } from '@/context/ThemeContext';

function AuthGate({ children }: { children: React.ReactNode }) {
  const { session, loading, isConfigured } = useAuth();
  const segments = useSegments();
  const router = useRouter();
  const { palette } = useAppTheme();

  useEffect(() => {
    if (loading || !isConfigured) return;
    const inAuthGroup = segments[0] === '(auth)';
    if (!session && !inAuthGroup) {
      router.replace('/(auth)/login');
    } else if (session && inAuthGroup) {
      router.replace('/');
    }
  }, [session, loading, isConfigured, segments, router]);

  if (loading) {
    return (
      <View style={[styles.loader, { backgroundColor: palette.background }]}>
        <ActivityIndicator size="large" color={palette.primary} />
      </View>
    );
  }

  return <>{children}</>;
}

function AppNavigator() {
  const { palette } = useAppTheme();

  return (
    <>
      <StatusBar style={palette.isDark ? 'light' : 'dark'} />
      <ResponsiveShell>
        <AuthGate>
          <Stack
            screenOptions={{
              headerStyle: { backgroundColor: palette.surface },
              headerTintColor: palette.text,
              headerTitleStyle: { fontWeight: '700' },
              contentStyle: { backgroundColor: palette.background },
              headerShadowVisible: false,
            }}
          >
            <Stack.Screen name="index" options={{ title: 'YDS Kelime', headerShown: false }} />
            <Stack.Screen name="(auth)" options={{ headerShown: false }} />
            <Stack.Screen name="session" options={{ title: 'Çalışma Oturumu' }} />
            <Stack.Screen name="review" options={{ title: 'Tekrar Merkezi' }} />
            <Stack.Screen name="by-type" options={{ title: 'Türüne Göre Çalış' }} />
            <Stack.Screen name="find" options={{ title: 'Kelime Bul' }} />
            <Stack.Screen name="my-studies" options={{ title: 'Benim Çalışmam' }} />
            <Stack.Screen name="word/[id]" options={{ title: 'Kelime Kartı' }} />
            <Stack.Screen name="exams" options={{ title: 'Sınavlar' }} />
            <Stack.Screen name="yds-exam" options={{ title: 'YDS Deneme Sınavı' }} />
            <Stack.Screen name="yds-review" options={{ title: 'Deneme İnceleme' }} />
            <Stack.Screen name="grammar/index" options={{ title: 'YDS Gramer' }} />
            <Stack.Screen name="grammar/[id]" options={{ title: 'Gramer Kartı' }} />
            <Stack.Screen name="stats" options={{ title: 'İstatistikler' }} />
            <Stack.Screen name="settings" options={{ title: 'Ayarlar' }} />
            <Stack.Screen name="profile" options={{ title: 'Profil ve Hesap' }} />
            <Stack.Screen name="migrate" options={{ title: 'Android / Bulut Eşitleme' }} />
          </Stack>
        </AuthGate>
      </ResponsiveShell>
    </>
  );
}

export default function RootLayout() {
  return (
    <SafeAreaProvider>
      <AuthProvider>
        <ThemeProvider>
          <AppDataProvider>
            <AppNavigator />
          </AppDataProvider>
        </ThemeProvider>
      </AuthProvider>
    </SafeAreaProvider>
  );
}

const styles = StyleSheet.create({
  loader: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
