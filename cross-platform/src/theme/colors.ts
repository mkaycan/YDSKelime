/**
 * Mevcut Android uygulamasındaki ActionColors.kt renk sisteminin birebir
 * TypeScript karşılığı. Açık ve koyu temada en az 4.5:1 kontrast oranını korur.
 */
export type ActionColorKey =
  | 'NEW_STUDY'
  | 'EXAM'
  | 'REVIEW'
  | 'FAVORITE'
  | 'STUCK'
  | 'WRONG'
  | 'GENERAL_REVIEW'
  | 'STATS'
  | 'ADD_WORD'
  | 'FIND'
  | 'BY_TYPE'
  | 'GRAMMAR';

interface ActionPair {
  container: string;
  content: string;
}

export const ACTION_COLORS: Record<ActionColorKey, { light: ActionPair; dark: ActionPair }> = {
  NEW_STUDY: {
    light: { container: '#2E7D32', content: '#FFFFFF' },
    dark: { container: '#81C784', content: '#00210A' },
  },
  EXAM: {
    light: { container: '#BF4400', content: '#FFFFFF' },
    dark: { container: '#FFB074', content: '#331200' },
  },
  REVIEW: {
    light: { container: '#1565C0', content: '#FFFFFF' },
    dark: { container: '#90CAF9', content: '#00213D' },
  },
  FAVORITE: {
    light: { container: '#FFC107', content: '#2B2000' },
    dark: { container: '#FFD54F', content: '#2B2000' },
  },
  STUCK: {
    light: { container: '#7B1FA2', content: '#FFFFFF' },
    dark: { container: '#CE93D8', content: '#2A0038' },
  },
  WRONG: {
    light: { container: '#C62828', content: '#FFFFFF' },
    dark: { container: '#EF9A9A', content: '#3B0006' },
  },
  GENERAL_REVIEW: {
    light: { container: '#007A87', content: '#FFFFFF' },
    dark: { container: '#4DD0E1', content: '#00252A' },
  },
  STATS: {
    light: { container: '#5F6368', content: '#FFFFFF' },
    dark: { container: '#BDC1C6', content: '#1F2124' },
  },
  ADD_WORD: {
    light: { container: '#3949AB', content: '#FFFFFF' },
    dark: { container: '#9FA8DA', content: '#0B1240' },
  },
  FIND: {
    light: { container: '#6D4C41', content: '#FFFFFF' },
    dark: { container: '#D7B99E', content: '#2B1700' },
  },
  BY_TYPE: {
    light: { container: '#00695C', content: '#FFFFFF' },
    dark: { container: '#80CBC4', content: '#00251A' },
  },
  GRAMMAR: {
    light: { container: '#880E4F', content: '#FFFFFF' },
    dark: { container: '#F48FB1', content: '#3B001F' },
  },
};

export interface AppPalette {
  isDark: boolean;
  outerBackdrop: string;
  background: string;
  surface: string;
  surfaceVariant: string;
  text: string;
  textMuted: string;
  border: string;
  primary: string;
  onPrimary: string;
  correctGreen: string;
  highlightBorder: string;
  highlightBg: string;
}

export const LIGHT_PALETTE: AppPalette = {
  isDark: false,
  outerBackdrop: '#E2E8F0',
  background: '#F8FAFC',
  surface: '#FFFFFF',
  surfaceVariant: '#F1F5F9',
  text: '#0F172A',
  textMuted: '#475569',
  border: '#CBD5E1',
  primary: '#2E7D32',
  onPrimary: '#FFFFFF',
  correctGreen: '#2E7D32',
  highlightBorder: '#1565C0',
  highlightBg: '#E3F2FD',
};

export const DARK_PALETTE: AppPalette = {
  isDark: true,
  outerBackdrop: '#020617',
  background: '#0F172A',
  surface: '#1E293B',
  surfaceVariant: '#334155',
  text: '#F8FAFC',
  textMuted: '#CBD5E1',
  border: '#475569',
  primary: '#81C784',
  onPrimary: '#00210A',
  correctGreen: '#81C784',
  highlightBorder: '#90CAF9',
  highlightBg: '#0D2744',
};

export function getPalette(colorScheme: 'light' | 'dark' | null | undefined): AppPalette {
  return colorScheme === 'dark' ? DARK_PALETTE : LIGHT_PALETTE;
}

export function getActionColor(key: ActionColorKey, isDark: boolean): ActionPair {
  return isDark ? ACTION_COLORS[key].dark : ACTION_COLORS[key].light;
}
