import AsyncStorage from '@react-native-async-storage/async-storage';
import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { useColorScheme } from 'react-native';
import { useAuth } from '@/context/AuthContext';
import { getSupabaseClient } from '@/lib/supabase';
import { DARK_PALETTE, LIGHT_PALETTE, type AppPalette } from '@/theme/colors';
import type { ThemeMode } from '@/types/database';

const THEME_STORAGE_KEY = '@ydskelime/theme_mode_v1';
const TRANSLATION_VIEW_STORAGE_KEY = '@ydskelime/translation_view_v1';

export type TranslationViewMode = 'INTERLINEAR' | 'NORMAL';

interface ThemeContextValue {
  mode: ThemeMode;
  isDark: boolean;
  palette: AppPalette;
  setThemeMode: (mode: ThemeMode) => Promise<void>;
  translationView: TranslationViewMode;
  setTranslationView: (view: TranslationViewMode) => Promise<void>;
}

const ThemeContext = createContext<ThemeContextValue | null>(null);

export function ThemeProvider({ children }: { children: React.ReactNode }) {
  const systemScheme = useColorScheme();
  const { user, isConfigured } = useAuth();
  const [mode, setMode] = useState<ThemeMode>('SYSTEM');
  const [translationView, setTranslationViewState] = useState<TranslationViewMode>('INTERLINEAR');

  useEffect(() => {
    AsyncStorage.getItem(THEME_STORAGE_KEY)
      .then((val) => {
        if (val === 'LIGHT' || val === 'DARK' || val === 'SYSTEM') {
          setMode(val);
        }
      })
      .catch(() => {});
    AsyncStorage.getItem(TRANSLATION_VIEW_STORAGE_KEY)
      .then((val) => {
        if (val === 'INTERLINEAR' || val === 'NORMAL') {
          setTranslationViewState(val);
        }
      })
      .catch(() => {});
  }, []);

  const userId = user?.id ?? null;

  useEffect(() => {
    const supabase = getSupabaseClient();
    if (!supabase || !isConfigured || !userId) return;
    let active = true;
    supabase
      .from('user_state')
      .select('theme')
      .eq('user_id', userId)
      .maybeSingle()
      .then(({ data }) => {
        if (!active || !data?.theme) return;
        if (data.theme === 'LIGHT' || data.theme === 'DARK' || data.theme === 'SYSTEM') {
          setMode(data.theme);
          void AsyncStorage.setItem(THEME_STORAGE_KEY, data.theme);
        }
      });
    return () => {
      active = false;
    };
  }, [userId, isConfigured]);

  const setThemeMode = useCallback(
    async (next: ThemeMode) => {
      setMode(next);
      await AsyncStorage.setItem(THEME_STORAGE_KEY, next);
      const supabase = getSupabaseClient();
      if (supabase && isConfigured && user) {
        await supabase
          .from('user_state')
          .upsert({ user_id: user.id, theme: next }, { onConflict: 'user_id' });
      }
    },
    [isConfigured, user],
  );

  const setTranslationView = useCallback(async (next: TranslationViewMode) => {
    setTranslationViewState(next);
    await AsyncStorage.setItem(TRANSLATION_VIEW_STORAGE_KEY, next);
  }, []);

  const isDark = mode === 'DARK' || (mode === 'SYSTEM' && systemScheme === 'dark');
  const palette = isDark ? DARK_PALETTE : LIGHT_PALETTE;

  const value = useMemo<ThemeContextValue>(
    () => ({ mode, isDark, palette, setThemeMode, translationView, setTranslationView }),
    [mode, isDark, palette, setThemeMode, translationView, setTranslationView],
  );

  return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>;
}

export function useAppTheme(): ThemeContextValue {
  const ctx = useContext(ThemeContext);
  if (!ctx) {
    return {
      mode: 'SYSTEM',
      isDark: false,
      palette: LIGHT_PALETTE,
      setThemeMode: async () => {},
      translationView: 'INTERLINEAR',
      setTranslationView: async () => {},
    };
  }
  return ctx;
}
