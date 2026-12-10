import { MaterialCommunityIcons } from '@expo/vector-icons';
import React, { useCallback, useEffect, useState } from 'react';
import {
  AppState,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Switch,
  Text,
  TextInput,
  View,
} from 'react-native';

import { PanelHeader } from '@/components/common/PanelHeader';
import {
  KEYBOARD_FONT_OPTIONS,
  KeyboardPalette,
} from '@/constants/keyboardTheme';
import {
  getNativeKeyboardStatus,
  NativeKeyboardStatus,
  openAndroidKeyboardPicker,
  openAndroidKeyboardSettings,
} from '@/services/nativeKeyboardBridge';
import {
  KeyboardHeightPreset,
  KeyboardSettings,
  KeyEffectStyle,
  RgbColorPreset,
  RgbGlowIntensity,
  RgbSpeed,
  ThemeMode,
} from '@/types/keyboard';
import { LanguageLocale } from '@/services/prediction/types';

const LOCALE_OPTIONS: { id: LanguageLocale; label: string }[] = [
  { id: 'en-NG', label: 'NG English' },
  { id: 'en-GB', label: 'UK English' },
  { id: 'en-US', label: 'US English' },
  { id: 'pcm', label: 'Pidgin' },
  { id: 'yo', label: 'Yoruba' },
  { id: 'ig', label: 'Igbo' },
  { id: 'ha', label: 'Hausa' },
];

const THEME_OPTIONS: { id: ThemeMode; label: string }[] = [
  { id: 'dark', label: 'Dark' },
  { id: 'light', label: 'Light' },
  { id: 'emerald_fx', label: 'Emerald FX ✨' },
  { id: 'cyber_rgb', label: 'Cyber RGB 🌈' },
  { id: 'neon_love', label: 'Neon Love 💜' },
  { id: 'pink_glass', label: 'Pink Glass 🌸' },
  { id: 'bible_lightning', label: 'Holy Bible ⚡' },
];

const RGB_PRESET_OPTIONS: { id: RgbColorPreset; label: string }[] = [
  { id: 'spectrum', label: 'Spectrum' },
  { id: 'neon_cyber', label: 'Cyber' },
  { id: 'fire_pulse', label: 'Fire' },
  { id: 'ice_aurora', label: 'Aurora' },
];

const RGB_SPEED_OPTIONS: { id: RgbSpeed; label: string }[] = [
  { id: 'slow', label: 'Slow' },
  { id: 'medium', label: 'Medium' },
];

const RGB_GLOW_OPTIONS: { id: RgbGlowIntensity; label: string }[] = [
  { id: 'subtle', label: 'Subtle' },
  { id: 'vivid', label: 'Vivid' },
];

const EFFECT_OPTIONS: { id: KeyEffectStyle; label: string }[] = [
  { id: 'all', label: 'All Mix ✨' },
  { id: 'fire', label: 'Fire 🔥' },
  { id: 'emoji', label: 'Emojis 💚' },
  { id: 'smash', label: 'Smash 💥' },
];

interface SettingsPanelProps {
  palette: KeyboardPalette;
  panelHeight?: number;
  settings: KeyboardSettings;
  onUpdateSettings: (patch: Partial<KeyboardSettings>) => void;
  onClearLearningData?: () => void;
  onBackToKeyboard: () => void;
}

const HEIGHT_OPTIONS: { id: KeyboardHeightPreset; label: string }[] = [
  { id: 'compact', label: 'Compact' },
  { id: 'standard', label: 'Standard' },
  { id: 'tall', label: 'Tall' },
];

export function SettingsPanel({
  palette,
  panelHeight,
  settings,
  onUpdateSettings,
  onClearLearningData,
  onBackToKeyboard,
}: SettingsPanelProps) {
  const [newWord, setNewWord] = useState('');
  const [testInput, setTestInput] = useState('');
  const [imeStatus, setImeStatus] = useState<NativeKeyboardStatus>({
    isAvailable: false,
    isEnabled: false,
    isDefault: false,
    imeId: 'com.korakey.vendorassistant/.ime.KoraKeyInputMethodService',
  });

  const refreshImeStatus = useCallback(async () => {
    const status = await getNativeKeyboardStatus();
    setImeStatus(status);
  }, []);

  useEffect(() => {
    let mounted = true;
    void getNativeKeyboardStatus().then((status) => {
      if (mounted) setImeStatus(status);
    });
    const sub = AppState.addEventListener('change', (state) => {
      if (state === 'active') {
        void refreshImeStatus();
      }
    });
    return () => {
      mounted = false;
      sub.remove();
    };
  }, [refreshImeStatus]);

  const handleAddWord = () => {
    const cleaned = newWord.trim();
    if (!cleaned) return;
    if (!settings.personalDictionary.includes(cleaned)) {
      onUpdateSettings({
        personalDictionary: [cleaned, ...settings.personalDictionary],
      });
    }
    setNewWord('');
  };

  const handleRemoveWord = (word: string) => {
    onUpdateSettings({
      personalDictionary: settings.personalDictionary.filter((w) => w !== word),
    });
  };

  return (
    <View
      style={[
        styles.container,
        panelHeight ? { height: panelHeight } : { flex: 1 },
        { backgroundColor: palette.keyboardBg },
      ]}>
      <PanelHeader
        title="Keyboard Settings"
        subtitle="Preferences saved locally"
        palette={palette}
        onBack={onBackToKeyboard}
      />

      <ScrollView
        contentContainerStyle={styles.scroll}
        showsVerticalScrollIndicator={false}>
        {/* System Android Keyboard Setup */}
        <View
          style={[
            styles.card,
            styles.heightCard,
            { backgroundColor: palette.cardBg, borderColor: palette.accent },
          ]}>
          <View style={styles.imeHeaderRow}>
            <Text style={[styles.sectionLabel, { color: palette.textPrimary }]}>
              Android System Keyboard
            </Text>
            <View
              style={[
                styles.imeBadge,
                {
                  backgroundColor: imeStatus.isDefault
                    ? palette.accentSoft
                    : palette.inputBg,
                },
              ]}>
              <Text
                style={[
                  styles.imeBadgeText,
                  {
                    color: imeStatus.isDefault
                      ? palette.accent
                      : palette.textMuted,
                  },
                ]}>
                {imeStatus.isDefault
                  ? 'Active Default'
                  : imeStatus.isEnabled
                    ? 'Enabled'
                    : Platform.OS === 'android'
                      ? 'Not Enabled'
                      : 'Android Only'}
              </Text>
            </View>
          </View>

          <Text style={[styles.aboutText, { color: palette.textMuted }]}>
            {imeStatus.isAvailable
              ? 'Enable KoraKey in Android Settings, then select it as your default keyboard to type in WhatsApp, Instagram, and Chrome.'
              : 'Install the native Android APK / development build to enable KoraKey system-wide.'}
          </Text>

          <View style={styles.imeBtnRow}>
            <Pressable
              onPress={() => void openAndroidKeyboardSettings()}
              style={[
                styles.imeActionBtn,
                { backgroundColor: palette.accent },
              ]}>
              <Text style={[styles.imeActionText, { color: palette.accentText }]}>
                1. Enable Keyboard
              </Text>
            </Pressable>

            <Pressable
              onPress={() => void openAndroidKeyboardPicker()}
              style={[
                styles.imeActionBtn,
                {
                  backgroundColor: palette.accentSoft,
                  borderColor: palette.accent,
                  borderWidth: 1,
                },
              ]}>
              <Text style={[styles.imeActionText, { color: palette.accent }]}>
                2. Set as Default
              </Text>
            </Pressable>
          </View>

          <TextInput
            value={testInput}
            onChangeText={setTestInput}
            placeholder="Tap here to test your system keyboard..."
            placeholderTextColor={palette.textMuted}
            style={[
              styles.dictInput,
              {
                backgroundColor: palette.inputBg,
                borderColor: palette.border,
                color: palette.textPrimary,
              },
            ]}
          />
        </View>

        {/* Appearance */}
        <View
          style={[
            styles.card,
            styles.heightCard,
            { backgroundColor: palette.cardBg, borderColor: palette.border },
          ]}>
          <Text style={[styles.sectionLabel, { color: palette.textPrimary }]}>
            Keyboard Theme
          </Text>
          <View style={styles.segmentRow}>
            {THEME_OPTIONS.map((opt) => {
              const active = settings.theme === opt.id;
              return (
                <Pressable
                  key={opt.id}
                  onPress={() => onUpdateSettings({ theme: opt.id })}
                  style={[
                    styles.segmentBtn,
                    {
                      backgroundColor: active
                        ? palette.accent
                        : palette.inputBg,
                      borderColor: active ? palette.accent : palette.border,
                    },
                  ]}>
                  <Text
                    style={[
                      styles.segmentText,
                      {
                        color: active
                          ? palette.accentText
                          : palette.textSecondary,
                      },
                    ]}>
                    {opt.label}
                  </Text>
                </Pressable>
              );
            })}
          </View>

          {settings.theme === 'emerald_fx' ? (
            <>
              <Text
                style={[
                  styles.sectionLabel,
                  { color: palette.textPrimary, marginTop: 4 },
                ]}>
                Typing Animation Effect
              </Text>
              <View style={styles.segmentRow}>
                {EFFECT_OPTIONS.map((opt) => {
                  const active = (settings.keyEffectStyle ?? 'all') === opt.id;
                  return (
                    <Pressable
                      key={opt.id}
                      onPress={() =>
                        onUpdateSettings({ keyEffectStyle: opt.id })
                      }
                      style={[
                        styles.segmentBtn,
                        {
                          backgroundColor: active
                            ? palette.accentSoft
                            : palette.inputBg,
                          borderColor: active ? palette.accent : palette.border,
                        },
                      ]}>
                      <Text
                        numberOfLines={1}
                        style={[
                          styles.segmentText,
                          {
                            color: active
                              ? palette.accent
                              : palette.textSecondary,
                            fontSize: 11,
                          },
                        ]}>
                        {opt.label}
                      </Text>
                    </Pressable>
                  );
                })}
              </View>
            </>
          ) : null}

          {settings.theme === 'cyber_rgb' ? (
            <>
              <View style={[styles.divider, { backgroundColor: palette.border, marginVertical: 4 }]} />
              <SettingToggleRow
                icon="led-on"
                label="RGB border animation (off saves battery)"
                value={settings.rgbAnimationEnabled}
                palette={palette}
                onValueChange={(v) =>
                  onUpdateSettings({ rgbAnimationEnabled: v })
                }
              />

              <Text
                style={[
                  styles.sectionLabel,
                  { color: palette.textPrimary, marginTop: 4 },
                ]}>
                RGB Colour Spectrum
              </Text>
              <View style={styles.segmentRow}>
                {RGB_PRESET_OPTIONS.map((opt) => {
                  const active =
                    (settings.rgbColorPreset ?? 'spectrum') === opt.id;
                  return (
                    <Pressable
                      key={opt.id}
                      onPress={() =>
                        onUpdateSettings({ rgbColorPreset: opt.id })
                      }
                      style={[
                        styles.segmentBtn,
                        {
                          backgroundColor: active
                            ? palette.accentSoft
                            : palette.inputBg,
                          borderColor: active ? palette.accent : palette.border,
                        },
                      ]}>
                      <Text
                        numberOfLines={1}
                        style={[
                          styles.segmentText,
                          {
                            color: active
                              ? palette.accent
                              : palette.textSecondary,
                            fontSize: 11,
                          },
                        ]}>
                        {opt.label}
                      </Text>
                    </Pressable>
                  );
                })}
              </View>

              <View style={styles.segmentRow}>
                {RGB_SPEED_OPTIONS.map((opt) => {
                  const active = (settings.rgbSpeed ?? 'slow') === opt.id;
                  return (
                    <Pressable
                      key={opt.id}
                      onPress={() => onUpdateSettings({ rgbSpeed: opt.id })}
                      style={[
                        styles.segmentBtn,
                        {
                          backgroundColor: active
                            ? palette.accentSoft
                            : palette.inputBg,
                          borderColor: active ? palette.accent : palette.border,
                        },
                      ]}>
                      <Text
                        style={[
                          styles.segmentText,
                          {
                            color: active
                              ? palette.accent
                              : palette.textSecondary,
                            fontSize: 11,
                          },
                        ]}>
                        Speed: {opt.label}
                      </Text>
                    </Pressable>
                  );
                })}
                {RGB_GLOW_OPTIONS.map((opt) => {
                  const active =
                    (settings.rgbGlowIntensity ?? 'vivid') === opt.id;
                  return (
                    <Pressable
                      key={opt.id}
                      onPress={() =>
                        onUpdateSettings({ rgbGlowIntensity: opt.id })
                      }
                      style={[
                        styles.segmentBtn,
                        {
                          backgroundColor: active
                            ? palette.accentSoft
                            : palette.inputBg,
                          borderColor: active ? palette.accent : palette.border,
                        },
                      ]}>
                      <Text
                        style={[
                          styles.segmentText,
                          {
                            color: active
                              ? palette.accent
                              : palette.textSecondary,
                            fontSize: 11,
                          },
                        ]}>
                        Glow: {opt.label}
                      </Text>
                    </Pressable>
                  );
                })}
              </View>
            </>
          ) : null}

          <View
            style={[
              styles.divider,
              { backgroundColor: palette.border, marginVertical: 6 },
            ]}
          />
          <Text style={[styles.sectionLabel, { color: palette.textPrimary }]}>
            Keyboard Font
          </Text>
          <View style={styles.fontGrid}>
            {KEYBOARD_FONT_OPTIONS.map((fontOpt) => {
              const active =
                (settings.keyboardFont ?? 'default') === fontOpt.id;
              return (
                <Pressable
                  key={fontOpt.id}
                  onPress={() =>
                    onUpdateSettings({ keyboardFont: fontOpt.id })
                  }
                  style={[
                    styles.fontChip,
                    {
                      backgroundColor: active
                        ? palette.accentSoft
                        : palette.inputBg,
                      borderColor: active ? palette.accent : palette.border,
                    },
                  ]}>
                  <Text
                    style={[
                      styles.fontPreview,
                      {
                        color: active ? palette.accent : palette.textPrimary,
                        fontFamily: fontOpt.fontFamily,
                        fontWeight: fontOpt.fontWeight,
                        fontStyle: fontOpt.fontStyle,
                        letterSpacing: fontOpt.letterSpacing,
                      },
                    ]}>
                    {fontOpt.preview}
                  </Text>
                  <Text
                    numberOfLines={1}
                    style={[
                      styles.fontLabel,
                      {
                        color: active ? palette.accent : palette.textSecondary,
                      },
                    ]}>
                    {fontOpt.label}
                  </Text>
                </Pressable>
              );
            })}
          </View>
        </View>

        <View
          style={[
            styles.card,
            { backgroundColor: palette.cardBg, borderColor: palette.border },
          ]}>
          <SettingToggleRow
            icon="border-all-variant"
            label="Key borders"
            value={settings.showKeyBorders}
            palette={palette}
            onValueChange={(v) => onUpdateSettings({ showKeyBorders: v })}
          />
          <View style={[styles.divider, { backgroundColor: palette.border }]} />
          <SettingToggleRow
            icon="numeric"
            label="Number row above letters"
            value={settings.showNumberRow}
            palette={palette}
            onValueChange={(v) => onUpdateSettings({ showNumberRow: v })}
          />
          <View style={[styles.divider, { backgroundColor: palette.border }]} />
          <SettingToggleRow
            icon="lightbulb-outline"
            label="Suggestion strip"
            value={settings.showSuggestions}
            palette={palette}
            onValueChange={(v) => onUpdateSettings({ showSuggestions: v })}
          />
        </View>

        {/* Smart Predictions & Privacy */}
        <View
          style={[
            styles.card,
            styles.heightCard,
            { backgroundColor: palette.cardBg, borderColor: palette.border },
          ]}>
          <Text style={[styles.sectionLabel, { color: palette.textPrimary }]}>
            Smart Predictions & Privacy
          </Text>
          <SettingToggleRow
            icon="brain"
            label="Personalized learning (on-device)"
            value={settings.learningEnabled ?? true}
            palette={palette}
            onValueChange={(v) => onUpdateSettings({ learningEnabled: v })}
          />
          <View style={[styles.divider, { backgroundColor: palette.border }]} />
          <SettingToggleRow
            icon="spellcheck"
            label="Intelligent autocorrection"
            value={settings.autocorrectEnabled ?? true}
            palette={palette}
            onValueChange={(v) => onUpdateSettings({ autocorrectEnabled: v })}
          />
          <View style={[styles.divider, { backgroundColor: palette.border }]} />
          <SettingToggleRow
            icon="text-short"
            label="Sentence completion hints"
            value={settings.sentenceCompletionEnabled ?? true}
            palette={palette}
            onValueChange={(v) =>
              onUpdateSettings({ sentenceCompletionEnabled: v })
            }
          />

          <Text
            style={[
              styles.sectionLabel,
              { color: palette.textPrimary, marginTop: 4 },
            ]}>
            Languages
          </Text>
          <View style={styles.wordChips}>
            {LOCALE_OPTIONS.map((loc) => {
              const active = (settings.preferredLocales ?? ['en-NG']).includes(
                loc.id,
              );
              return (
                <Pressable
                  key={loc.id}
                  onPress={() => {
                    const current = settings.preferredLocales ?? ['en-NG'];
                    const next = active
                      ? current.length > 1
                        ? current.filter((l) => l !== loc.id)
                        : current
                      : [...current, loc.id];
                    onUpdateSettings({ preferredLocales: next });
                  }}
                  style={[
                    styles.wordChip,
                    {
                      backgroundColor: active
                        ? palette.accentSoft
                        : palette.inputBg,
                      borderColor: active ? palette.accent : palette.border,
                    },
                  ]}>
                  <Text
                    style={[
                      styles.wordChipText,
                      { color: active ? palette.accent : palette.textSecondary },
                    ]}>
                    {loc.label}
                  </Text>
                </Pressable>
              );
            })}
          </View>

          {onClearLearningData ? (
            <Pressable
              onPress={onClearLearningData}
              style={[
                styles.clearLearnBtn,
                {
                  backgroundColor: palette.inputBg,
                  borderColor: palette.border,
                },
              ]}>
              <Text style={{ color: palette.danger, fontSize: 12, fontWeight: '700' }}>
                Clear Learned Vocabulary & History
              </Text>
            </Pressable>
          ) : null}
        </View>

        {/* Feedback */}
        <View
          style={[
            styles.card,
            { backgroundColor: palette.cardBg, borderColor: palette.border },
          ]}>
          <SettingToggleRow
            icon="volume-high"
            label="Key press sound"
            value={settings.keySound}
            palette={palette}
            onValueChange={(v) => onUpdateSettings({ keySound: v })}
          />
          <View style={[styles.divider, { backgroundColor: palette.border }]} />
          <SettingToggleRow
            icon="vibrate"
            label="Haptic vibration"
            value={settings.vibration}
            palette={palette}
            onValueChange={(v) => onUpdateSettings({ vibration: v })}
          />
        </View>

        {/* Height selector */}
        <View
          style={[
            styles.card,
            styles.heightCard,
            { backgroundColor: palette.cardBg, borderColor: palette.border },
          ]}>
          <Text style={[styles.sectionLabel, { color: palette.textPrimary }]}>
            Keyboard Height
          </Text>
          <View style={styles.segmentRow}>
            {HEIGHT_OPTIONS.map((opt) => {
              const active = settings.keyboardHeight === opt.id;
              return (
                <Pressable
                  key={opt.id}
                  onPress={() => onUpdateSettings({ keyboardHeight: opt.id })}
                  style={[
                    styles.segmentBtn,
                    {
                      backgroundColor: active
                        ? palette.accent
                        : palette.inputBg,
                      borderColor: active ? palette.accent : palette.border,
                    },
                  ]}>
                  <Text
                    style={[
                      styles.segmentText,
                      {
                        color: active
                          ? palette.accentText
                          : palette.textSecondary,
                      },
                    ]}>
                    {opt.label}
                  </Text>
                </Pressable>
              );
            })}
          </View>
        </View>

        {/* Personal Dictionary */}
        <View
          style={[
            styles.card,
            styles.heightCard,
            { backgroundColor: palette.cardBg, borderColor: palette.border },
          ]}>
          <Text style={[styles.sectionLabel, { color: palette.textPrimary }]}>
            Personal Dictionary
          </Text>
          <View style={styles.dictInputRow}>
            <TextInput
              value={newWord}
              onChangeText={setNewWord}
              placeholder="Add slang, brand or city..."
              placeholderTextColor={palette.textMuted}
              onSubmitEditing={handleAddWord}
              style={[
                styles.dictInput,
                {
                  backgroundColor: palette.inputBg,
                  borderColor: palette.border,
                  color: palette.textPrimary,
                },
              ]}
            />
            <Pressable
              onPress={handleAddWord}
              style={[styles.dictAddBtn, { backgroundColor: palette.accent }]}>
              <Text style={[styles.dictAddText, { color: palette.accentText }]}>
                Add
              </Text>
            </Pressable>
          </View>
          <View style={styles.wordChips}>
            {settings.personalDictionary.map((word) => (
              <Pressable
                key={word}
                onPress={() => handleRemoveWord(word)}
                style={[
                  styles.wordChip,
                  {
                    backgroundColor: palette.accentSoft,
                    borderColor: palette.accent,
                  },
                ]}>
                <Text style={[styles.wordChipText, { color: palette.accent }]}>
                  {word} ×
                </Text>
              </Pressable>
            ))}
          </View>
        </View>

        {/* About */}
        <View
          style={[
            styles.card,
            styles.heightCard,
            { backgroundColor: palette.cardBg, borderColor: palette.border },
          ]}>
          <Text style={[styles.sectionLabel, { color: palette.textPrimary }]}>
            About KoraKey Vendor Prototype
          </Text>
          <Text style={[styles.aboutText, { color: palette.textMuted }]}>
            Interactive UI prototype v1.0 for Nigerian & African small business
            messaging. Native Android InputMethodService & live AI/catalogue sync
            will connect in the next phase.
          </Text>
        </View>
      </ScrollView>
    </View>
  );
}

interface SettingToggleRowProps {
  icon: keyof typeof MaterialCommunityIcons.glyphMap;
  label: string;
  value: boolean;
  palette: KeyboardPalette;
  onValueChange: (val: boolean) => void;
}

function SettingToggleRow({
  icon,
  label,
  value,
  palette,
  onValueChange,
}: SettingToggleRowProps) {
  return (
    <View style={styles.toggleRow}>
      <View style={styles.toggleLeft}>
        <MaterialCommunityIcons
          name={icon}
          size={18}
          color={palette.textSecondary}
        />
        <Text style={[styles.toggleLabel, { color: palette.textPrimary }]}>
          {label}
        </Text>
      </View>
      <Switch
        value={value}
        onValueChange={onValueChange}
        trackColor={{ false: palette.keyModifierBg, true: palette.accent }}
        thumbColor="#FFFFFF"
      />
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    width: '100%',
  },
  scroll: {
    padding: 10,
    gap: 10,
  },
  card: {
    borderRadius: 10,
    borderWidth: 1,
    overflow: 'hidden',
  },
  heightCard: {
    padding: 10,
    gap: 8,
  },
  divider: {
    height: StyleSheet.hairlineWidth,
    marginHorizontal: 10,
  },
  toggleRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 10,
    paddingVertical: 6,
  },
  toggleLeft: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 9,
  },
  toggleLabel: {
    fontSize: 13,
    fontWeight: '500',
  },
  sectionLabel: {
    fontSize: 12.5,
    fontWeight: '700',
  },
  segmentRow: {
    flexDirection: 'row',
    gap: 7,
  },
  segmentBtn: {
    flex: 1,
    paddingVertical: 7,
    borderRadius: 8,
    borderWidth: 1,
    alignItems: 'center',
  },
  segmentText: {
    fontSize: 12,
    fontWeight: '600',
  },
  fontGrid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 8,
  },
  fontChip: {
    width: '31%',
    borderRadius: 10,
    borderWidth: 1,
    paddingVertical: 8,
    paddingHorizontal: 6,
    alignItems: 'center',
    justifyContent: 'center',
    gap: 2,
  },
  fontPreview: {
    fontSize: 17,
  },
  fontLabel: {
    fontSize: 11,
    fontWeight: '600',
  },
  dictInputRow: {
    flexDirection: 'row',
    gap: 7,
  },
  dictInput: {
    flex: 1,
    height: 34,
    borderRadius: 8,
    borderWidth: 1,
    paddingHorizontal: 9,
    fontSize: 12.5,
  },
  dictAddBtn: {
    paddingHorizontal: 14,
    borderRadius: 8,
    alignItems: 'center',
    justifyContent: 'center',
  },
  dictAddText: {
    fontSize: 12.5,
    fontWeight: '700',
  },
  wordChips: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 6,
  },
  wordChip: {
    paddingHorizontal: 8,
    paddingVertical: 4,
    borderRadius: 7,
    borderWidth: 1,
  },
  wordChipText: {
    fontSize: 11.5,
    fontWeight: '600',
  },
  aboutText: {
    fontSize: 11.5,
    lineHeight: 16,
  },
  imeHeaderRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  imeBadge: {
    paddingHorizontal: 8,
    paddingVertical: 3,
    borderRadius: 10,
  },
  imeBadgeText: {
    fontSize: 11,
    fontWeight: '700',
  },
  imeBtnRow: {
    flexDirection: 'row',
    gap: 8,
  },
  imeActionBtn: {
    flex: 1,
    paddingVertical: 9,
    borderRadius: 8,
    alignItems: 'center',
  },
  imeActionText: {
    fontSize: 12,
    fontWeight: '700',
  },
  clearLearnBtn: {
    paddingVertical: 9,
    borderRadius: 8,
    borderWidth: 1,
    alignItems: 'center',
    marginTop: 4,
  },
});
