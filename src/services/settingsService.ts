import AsyncStorage from '@react-native-async-storage/async-storage';

import { syncSettingsToNative } from '@/services/nativeKeyboardBridge';
import { KeyboardSettings } from '@/types/keyboard';

const SETTINGS_STORAGE_KEY = 'vendor_keyboard_settings_v1';

export const DEFAULT_KEYBOARD_SETTINGS: KeyboardSettings = {
  theme: 'dark',
  keyboardFont: 'default',
  keySound: true,
  vibration: true,
  showNumberRow: false,
  keyboardHeight: 'standard',
  showKeyBorders: true,
  showSuggestions: true,
  keyEffectStyle: 'all',
  rgbAnimationEnabled: true,
  rgbColorPreset: 'spectrum',
  rgbSpeed: 'slow',
  rgbGlowIntensity: 'vivid',
  learningEnabled: true,
  autocorrectEnabled: true,
  sentenceCompletionEnabled: true,
  preferredLocales: ['en-NG', 'en-GB', 'en-US', 'pcm'],
  personalDictionary: ['Ankara', 'Lekki', 'Abuja', 'Opay', 'Moniepoint', '₦'],
};

export async function loadKeyboardSettings(): Promise<KeyboardSettings> {
  try {
    const raw = await AsyncStorage.getItem(SETTINGS_STORAGE_KEY);
    if (!raw) return DEFAULT_KEYBOARD_SETTINGS;
    const parsed = JSON.parse(raw) as Partial<KeyboardSettings>;
    return {
      ...DEFAULT_KEYBOARD_SETTINGS,
      ...parsed,
      personalDictionary: Array.isArray(parsed.personalDictionary)
        ? parsed.personalDictionary
        : DEFAULT_KEYBOARD_SETTINGS.personalDictionary,
    };
  } catch {
    return DEFAULT_KEYBOARD_SETTINGS;
  }
}

export async function saveKeyboardSettings(settings: KeyboardSettings): Promise<void> {
  try {
    await AsyncStorage.setItem(SETTINGS_STORAGE_KEY, JSON.stringify(settings));
    await syncSettingsToNative(settings);
  } catch {
    // Non-fatal in prototype mode
  }
}
