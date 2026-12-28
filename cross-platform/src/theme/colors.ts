/**
 * Bilimsel ezberleme renk sistemi (Android v5.1 Theme.kt & ActionColors.kt ile uyumlu).
 * Göz yorgunluğunu azaltan sıcak parşömen (açık) / derin gece arduvazı (koyu) zeminler,
 * odak çivit vurgu ve en az 4.5:1 kontrast oranları.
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
    light: { container: '#2E47A6', content: '#FFFFFF' },
    dark: { container: '#9FB4FF', content: '#0E1C54' },
  },
  EXAM: {
    light: { container: '#B84A00', content: '#FFFFFF' },
    dark: { container: '#FFB482', content: '#331200' },
  },
  REVIEW: {
    light: { container: '#1C6952', content: '#FFFFFF' },
    dark: { container: '#7ADAB5', content: '#00281B' },
  },
  FAVORITE: {
    light: { container: '#E5A000', content: '#241800' },
    dark: { container: '#F5CB69', content: '#241800' },
  },
  STUCK: {
    light: { container: '#6D2878', content: '#FFFFFF' },
    dark: { container: '#DF9EEB', content: '#2E0038' },
  },
  WRONG: {
    light: { container: '#B72626', content: '#FFFFFF' },
    dark: { container: '#F59A9A', content: '#3B0006' },
  },
  GENERAL_REVIEW: {
    light: { container: '#0E6B6B', content: '#FFFFFF' },
    dark: { container: '#7AD4D4', content: '#002526' },
  },
  STATS: {
    light: { container: '#4D596B', content: '#FFFFFF' },
    dark: { container: '#B8C4D6', content: '#161C24' },
  },
  ADD_WORD: {
    light: { container: '#3949AB', content: '#FFFFFF' },
    dark: { container: '#9FA8DA', content: '#0B1240' },
  },
  FIND: {
    light: { container: '#6B4E3D', content: '#FFFFFF' },
    dark: { container: '#D7B9A5', content: '#2B170C' },
  },
  BY_TYPE: {
    light: { container: '#0E6B6B', content: '#FFFFFF' },
    dark: { container: '#7AD4D4', content: '#002526' },
  },
  GRAMMAR: {
    light: { container: '#6D2878', content: '#FFFFFF' },
    dark: { container: '#E5A9F2', content: '#31003B' },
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
  tacticBg: string;
  tacticBorder: string;
  tacticHeader: string;
  tacticText: string;
  tacticBadgeBg: string;
  trapBg: string;
  trapBorder: string;
}

export const LIGHT_PALETTE: AppPalette = {
  isDark: false,
  outerBackdrop: '#E6E1D3',
  background: '#EFECE2',
  surface: '#FCFBF7',
  surfaceVariant: '#E6E1D3',
  text: '#171C26',
  textMuted: '#4A5568',
  border: '#CFC9B8',
  primary: '#2E47A6',
  onPrimary: '#FFFFFF',
  correctGreen: '#1E6B4B',
  highlightBorder: '#2E47A6',
  highlightBg: '#E4EAFD',
  tacticBg: '#FFF4D6',
  tacticBorder: '#C98400',
  tacticHeader: '#7A4600',
  tacticText: '#3A2200',
  tacticBadgeBg: '#FCE3A4',
  trapBg: '#FDECEC',
  trapBorder: '#C64343',
};

export const DARK_PALETTE: AppPalette = {
  isDark: true,
  outerBackdrop: '#090D14',
  background: '#0F141D',
  surface: '#1A2230',
  surfaceVariant: '#252F40',
  text: '#EDEFF5',
  textMuted: '#AEB9CC',
  border: '#3A465C',
  primary: '#9FB4FF',
  onPrimary: '#0E1C54',
  correctGreen: '#5CD69C',
  highlightBorder: '#8EA8FF',
  highlightBg: '#1E2C52',
  tacticBg: '#2B2310',
  tacticBorder: '#E5A938',
  tacticHeader: '#F5CB69',
  tacticText: '#FAF0D7',
  tacticBadgeBg: '#4A3914',
  trapBg: '#30181C',
  trapBorder: '#E68585',
};

export function getPalette(colorScheme: 'light' | 'dark' | null | undefined): AppPalette {
  return colorScheme === 'dark' ? DARK_PALETTE : LIGHT_PALETTE;
}

export function getActionColor(key: ActionColorKey, isDark: boolean): ActionPair {
  return isDark ? ACTION_COLORS[key].dark : ACTION_COLORS[key].light;
}
