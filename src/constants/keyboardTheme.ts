import { Platform } from 'react-native';

import {
  KeyboardFontId,
  KeyboardHeightPreset,
  RgbColorPreset,
  ThemeMode,
} from '@/types/keyboard';

export interface KeyboardPalette {
  mode: ThemeMode;
  // App / Preview area
  screenBg: string;
  headerBg: string;
  cardBg: string;
  inputBg: string;
  border: string;
  textPrimary: string;
  textSecondary: string;
  textMuted: string;
  // Emerald accent (from color concept)
  accent: string;
  accentPressed: string;
  accentSoft: string;
  accentText: string;
  // Chat bubbles
  incomingBubbleBg: string;
  incomingBubbleText: string;
  outgoingBubbleBg: string;
  outgoingBubbleText: string;
  // Keyboard surface & keys
  keyboardBg: string;
  toolbarBg: string;
  keyBg: string;
  keyPressedBg: string;
  keyModifierBg: string;
  keyModifierPressedBg: string;
  keyBorder: string;
  keyShadow: string;
  keyText: string;
  keySubtext: string;
  // Status
  success: string;
  warning: string;
  danger: string;
}

export const KEYBOARD_THEMES: Record<ThemeMode, KeyboardPalette> = {
  dark: {
    mode: 'dark',
    screenBg: '#0E1114',
    headerBg: '#161A1F',
    cardBg: '#1C2127',
    inputBg: '#1B2026',
    border: 'rgba(255, 255, 255, 0.08)',
    textPrimary: '#F8FAFC',
    textSecondary: '#B4BCC6',
    textMuted: '#7A8491',
    accent: '#25C16F',
    accentPressed: '#1BA45D',
    accentSoft: 'rgba(37, 193, 111, 0.16)',
    accentText: '#FFFFFF',
    incomingBubbleBg: '#1F252C',
    incomingBubbleText: '#F1F5F9',
    outgoingBubbleBg: '#25C16F',
    outgoingBubbleText: '#FFFFFF',
    keyboardBg: '#14171B',
    toolbarBg: '#191D22',
    keyBg: '#262B32',
    keyPressedBg: '#343B44',
    keyModifierBg: '#1D2127',
    keyModifierPressedBg: '#2A3038',
    keyBorder: 'rgba(255, 255, 255, 0.08)',
    keyShadow: '#090B0D',
    keyText: '#F8FAFC',
    keySubtext: '#8E98A4',
    success: '#25C16F',
    warning: '#F59E0B',
    danger: '#EF4444',
  },
  light: {
    mode: 'light',
    screenBg: '#F3F5F7',
    headerBg: '#FFFFFF',
    cardBg: '#FFFFFF',
    inputBg: '#F7F9FB',
    border: '#E1E6EC',
    textPrimary: '#181D23',
    textSecondary: '#58626E',
    textMuted: '#8B95A1',
    accent: '#25C16F',
    accentPressed: '#1BA45D',
    accentSoft: '#E7F9EF',
    accentText: '#FFFFFF',
    incomingBubbleBg: '#FFFFFF',
    incomingBubbleText: '#1E242B',
    outgoingBubbleBg: '#25C16F',
    outgoingBubbleText: '#FFFFFF',
    keyboardBg: '#EAEEF3',
    toolbarBg: '#F4F6F9',
    keyBg: '#FFFFFF',
    keyPressedBg: '#DCE3EC',
    keyModifierBg: '#D8DFE8',
    keyModifierPressedBg: '#C8D1DC',
    keyBorder: '#D2D9E2',
    keyShadow: '#B9C2CE',
    keyText: '#181D23',
    keySubtext: '#6C7682',
    success: '#16A34A',
    warning: '#D97706',
    danger: '#DC2626',
  },
  emerald_fx: {
    mode: 'emerald_fx',
    screenBg: '#050F0B',
    headerBg: '#091A13',
    cardBg: '#0D241B',
    inputBg: '#0A1E16',
    border: 'rgba(52, 211, 153, 0.22)',
    textPrimary: '#ECFDF5',
    textSecondary: '#A7F3D0',
    textMuted: '#6EE7B7',
    accent: '#10B981',
    accentPressed: '#059669',
    accentSoft: 'rgba(16, 185, 129, 0.22)',
    accentText: '#FFFFFF',
    incomingBubbleBg: '#0E261D',
    incomingBubbleText: '#ECFDF5',
    outgoingBubbleBg: '#10B981',
    outgoingBubbleText: '#FFFFFF',
    keyboardBg: '#06140F',
    toolbarBg: '#091B14',
    keyBg: '#0F2A20',
    keyPressedBg: '#174232',
    keyModifierBg: '#0A1E17',
    keyModifierPressedBg: '#133528',
    keyBorder: 'rgba(52, 211, 153, 0.32)',
    keyShadow: '#040C09',
    keyText: '#ECFDF5',
    keySubtext: '#6EE7B7',
    success: '#34D399',
    warning: '#FBBF24',
    danger: '#F87171',
  },
  cyber_rgb: {
    mode: 'cyber_rgb',
    screenBg: '#020204',
    headerBg: '#06060A',
    cardBg: '#09090F',
    inputBg: '#07070C',
    border: 'rgba(255, 255, 255, 0.08)',
    textPrimary: '#FFFFFF',
    textSecondary: '#D4D8E8',
    textMuted: '#8B92A8',
    accent: '#00F0FF',
    accentPressed: '#00C4D4',
    accentSoft: 'rgba(0, 240, 255, 0.16)',
    accentText: '#FFFFFF',
    incomingBubbleBg: '#0E0F17',
    incomingBubbleText: '#FFFFFF',
    outgoingBubbleBg: '#7C3AED',
    outgoingBubbleText: '#FFFFFF',
    keyboardBg: '#030305',
    toolbarBg: '#050508',
    keyBg: 'rgba(10, 11, 16, 0.94)',
    keyPressedBg: 'rgba(28, 30, 48, 0.98)',
    keyModifierBg: 'rgba(12, 12, 20, 0.96)',
    keyModifierPressedBg: 'rgba(34, 28, 56, 0.98)',
    keyBorder: 'rgba(0, 240, 255, 0.55)',
    keyShadow: '#000000',
    keyText: '#FFFFFF',
    keySubtext: '#9CA3AF',
    success: '#22FF66',
    warning: '#FF9500',
    danger: '#FF2E93',
  },
  neon_love: {
    mode: 'neon_love',
    screenBg: '#06030D',
    headerBg: '#0C0618',
    cardBg: '#120924',
    inputBg: '#0E071B',
    border: 'rgba(192, 132, 252, 0.25)',
    textPrimary: '#FFFFFF',
    textSecondary: '#E9D5FF',
    textMuted: '#A78BFA',
    accent: '#D946EF',
    accentPressed: '#C026D3',
    accentSoft: 'rgba(217, 70, 239, 0.24)',
    accentText: '#FFFFFF',
    incomingBubbleBg: '#190E30',
    incomingBubbleText: '#FFFFFF',
    outgoingBubbleBg: '#D946EF',
    outgoingBubbleText: '#FFFFFF',
    keyboardBg: '#05020B',
    toolbarBg: 'rgba(7, 3, 16, 0.92)',
    keyBg: 'rgba(16, 10, 34, 0.34)',
    keyPressedBg: 'rgba(168, 85, 247, 0.42)',
    keyModifierBg: 'rgba(22, 12, 44, 0.44)',
    keyModifierPressedBg: 'rgba(217, 70, 239, 0.45)',
    keyBorder: 'rgba(192, 132, 252, 0.68)',
    keyShadow: '#A855F7',
    keyText: '#FFFFFF',
    keySubtext: '#E9D5FF',
    success: '#38BDF8',
    warning: '#F472B6',
    danger: '#FB7185',
  },
  pink_glass: {
    mode: 'pink_glass',
    screenBg: '#FFF5F9',
    headerBg: '#FFEAF2',
    cardBg: '#FFFFFF',
    inputBg: '#FFF0F6',
    border: 'rgba(236, 72, 153, 0.22)',
    textPrimary: '#4A153B',
    textSecondary: '#7C2D5F',
    textMuted: '#B06A96',
    accent: '#EC4899',
    accentPressed: '#DB2777',
    accentSoft: 'rgba(236, 72, 153, 0.16)',
    accentText: '#FFFFFF',
    incomingBubbleBg: '#FFFFFF',
    incomingBubbleText: '#4A153B',
    outgoingBubbleBg: '#EC4899',
    outgoingBubbleText: '#FFFFFF',
    keyboardBg: '#FFDCEB',
    toolbarBg: 'rgba(255, 238, 245, 0.88)',
    keyBg: 'rgba(255, 246, 250, 0.54)',
    keyPressedBg: 'rgba(255, 255, 255, 0.86)',
    keyModifierBg: 'rgba(255, 214, 232, 0.62)',
    keyModifierPressedBg: 'rgba(249, 168, 212, 0.78)',
    keyBorder: 'rgba(255, 255, 255, 0.88)',
    keyShadow: '#F472B6',
    keyText: '#4A153B',
    keySubtext: '#9D4D7B',
    success: '#16A34A',
    warning: '#D97706',
    danger: '#E11D48',
  },
  bible_lightning: {
    mode: 'bible_lightning',
    screenBg: '#030712',
    headerBg: '#070E20',
    cardBg: '#0B142B',
    inputBg: '#081022',
    border: 'rgba(56, 189, 248, 0.28)',
    textPrimary: '#F8FAFC',
    textSecondary: '#BAE6FD',
    textMuted: '#7DD3FC',
    accent: '#38BDF8',
    accentPressed: '#0284C7',
    accentSoft: 'rgba(56, 189, 248, 0.22)',
    accentText: '#FFFFFF',
    incomingBubbleBg: '#0D1730',
    incomingBubbleText: '#F8FAFC',
    outgoingBubbleBg: '#0284C7',
    outgoingBubbleText: '#FFFFFF',
    keyboardBg: '#030712',
    toolbarBg: 'rgba(4, 9, 22, 0.90)',
    keyBg: 'rgba(7, 15, 36, 0.36)',
    keyPressedBg: 'rgba(56, 189, 248, 0.36)',
    keyModifierBg: 'rgba(10, 20, 48, 0.48)',
    keyModifierPressedBg: 'rgba(251, 191, 36, 0.34)',
    keyBorder: 'rgba(56, 189, 248, 0.72)',
    keyShadow: '#38BDF8',
    keyText: '#FFFFFF',
    keySubtext: '#FDE68A',
    success: '#38BDF8',
    warning: '#FBBF24',
    danger: '#F87171',
  },
};

export const RGB_SPECTRUM_PRESETS: Record<RgbColorPreset, string[]> = {
  // Green & Lime -> Cyan & Electric Blue -> Purple & Violet -> Magenta & Hot Pink -> Red & Orange
  spectrum: [
    '#22FF66', // Green
    '#84FF2E', // Lime
    '#00F5FF', // Cyan
    '#0088FF', // Electric Blue
    '#6366F1', // Indigo
    '#8B5CF6', // Violet
    '#B026FF', // Purple
    '#FF2EF5', // Magenta
    '#FF1E8A', // Hot Pink
    '#FF5E1A', // Red-Orange
  ],
  neon_cyber: [
    '#00FF9D',
    '#00F5FF',
    '#00A3FF',
    '#6E44FF',
    '#B026FF',
    '#FF2EF5',
    '#FF1E8A',
    '#00F5FF',
    '#22FF66',
    '#FF2E93',
  ],
  fire_pulse: [
    '#FF2A2A',
    '#FF5500',
    '#FF8800',
    '#FFBB00',
    '#FF4D6D',
    '#FF1E8A',
    '#D946EF',
    '#FF5500',
    '#FF2A2A',
    '#FF9E00',
  ],
  ice_aurora: [
    '#22FF66',
    '#00FFA3',
    '#00F5FF',
    '#00C2FF',
    '#0088FF',
    '#5E60CE',
    '#7400B8',
    '#00F5FF',
    '#22FF66',
    '#00C2FF',
  ],
};

export const CYBER_SPECIAL_COLORS = {
  shift: '#22FF66',
  backspace: '#FF2E93',
  enter: '#D946EF',
  spaceBorder: '#00E5FF',
  symbols: '#84FF2E',
  emoji: '#00F5FF',
  comma: '#8B5CF6',
  period: '#FF5E1A',
} as const;

export function getCyberRgbKeyColor(
  colIndex: number,
  totalCols: number,
  preset: RgbColorPreset = 'spectrum',
): string {
  const palette = RGB_SPECTRUM_PRESETS[preset] ?? RGB_SPECTRUM_PRESETS.spectrum;
  if (totalCols <= 1) return palette[0];
  const ratio = Math.max(0, Math.min(1, colIndex / (totalCols - 1)));
  const idx = Math.round(ratio * (palette.length - 1));
  return palette[idx];
}

export const KEY_HEIGHT_BY_PRESET: Record<KeyboardHeightPreset, number> = {
  compact: 46,
  standard: 52,
  tall: 58,
};

export const PANEL_HEIGHT_BY_PRESET: Record<KeyboardHeightPreset, number> = {
  compact: 256,
  standard: 292,
  tall: 328,
};

export interface KeyboardFontConfig {
  id: KeyboardFontId;
  label: string;
  preview: string;
  fontFamily?: string;
  fontWeight?: '400' | '500' | '600' | '700';
  fontStyle?: 'normal' | 'italic';
  letterSpacing?: number;
}

export const KEYBOARD_FONT_STYLES: Record<KeyboardFontId, KeyboardFontConfig> = {
  default: {
    id: 'default',
    label: 'Classic',
    preview: 'Aa',
    fontFamily: Platform.select({
      android: 'sans-serif',
      ios: 'System',
      default: 'System',
    }),
    fontWeight: '400',
    fontStyle: 'normal',
  },
  rounded: {
    id: 'rounded',
    label: 'Rounded',
    preview: 'Aa',
    fontFamily: Platform.select({
      android: 'sans-serif-medium',
      ios: 'Avenir Next',
      default: 'sans-serif',
    }),
    fontWeight: '500',
    fontStyle: 'normal',
    letterSpacing: 0.4,
  },
  serif: {
    id: 'serif',
    label: 'Royal Serif',
    preview: 'Aa',
    fontFamily: Platform.select({
      android: 'serif',
      ios: 'Georgia',
      default: 'serif',
    }),
    fontWeight: '500',
    fontStyle: 'normal',
  },
  mono: {
    id: 'mono',
    label: 'Cyber Mono',
    preview: 'Aa',
    fontFamily: Platform.select({
      android: 'monospace',
      ios: 'Courier New',
      default: 'monospace',
    }),
    fontWeight: '600',
    fontStyle: 'normal',
  },
  condensed: {
    id: 'condensed',
    label: 'Sleek Tech',
    preview: 'Aa',
    fontFamily: Platform.select({
      android: 'sans-serif-condensed',
      ios: 'Helvetica Neue',
      default: 'sans-serif-condensed',
    }),
    fontWeight: '600',
    fontStyle: 'normal',
    letterSpacing: 0.5,
  },
  italic: {
    id: 'italic',
    label: 'Script',
    preview: 'Aa',
    fontFamily: Platform.select({
      android: 'serif',
      ios: 'Georgia',
      default: 'serif',
    }),
    fontWeight: '500',
    fontStyle: 'italic',
  },
};

export const KEYBOARD_FONT_OPTIONS: KeyboardFontConfig[] = [
  KEYBOARD_FONT_STYLES.default,
  KEYBOARD_FONT_STYLES.rounded,
  KEYBOARD_FONT_STYLES.serif,
  KEYBOARD_FONT_STYLES.mono,
  KEYBOARD_FONT_STYLES.condensed,
  KEYBOARD_FONT_STYLES.italic,
];
