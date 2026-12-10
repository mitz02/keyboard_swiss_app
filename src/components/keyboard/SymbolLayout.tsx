import React, { useCallback } from 'react';
import { Animated, StyleSheet, View } from 'react-native';

import {
  SYMBOL_ROWS_PRIMARY,
  SYMBOL_ROWS_SECONDARY,
} from '@/constants/keyboardLayout';
import {
  CYBER_SPECIAL_COLORS,
  getCyberRgbKeyColor,
  KeyboardPalette,
} from '@/constants/keyboardTheme';
import {
  KeyboardFontId,
  RgbColorPreset,
  RgbGlowIntensity,
} from '@/types/keyboard';

import { KeyButton } from './KeyButton';

interface SymbolLayoutProps {
  palette: KeyboardPalette;
  keyHeight: number;
  isSecondary: boolean;
  showKeyBorders: boolean;
  vibration: boolean;
  animatedSmash?: boolean;
  rgbColorPreset?: RgbColorPreset;
  rgbColorStep?: number;
  rgbPulseAnim?: Animated.Value;
  rgbGlowIntensity?: RgbGlowIntensity;
  keyboardFont?: KeyboardFontId;
  onKeyPress: (char: string) => void;
  onBackspace: () => void;
  onBackspaceWord: () => void;
  onEnter: () => void;
  onToggleSecondary: () => void;
  onSwitchLetters: () => void;
}

export const SymbolLayout = React.memo(function SymbolLayout({
  palette,
  keyHeight,
  isSecondary,
  showKeyBorders,
  vibration,
  animatedSmash = false,
  rgbColorPreset = 'spectrum',
  rgbColorStep = 0,
  rgbPulseAnim,
  rgbGlowIntensity = 'vivid',
  keyboardFont = 'default',
  onKeyPress,
  onBackspace,
  onBackspaceWord,
  onEnter,
  onToggleSecondary,
  onSwitchLetters,
}: SymbolLayoutProps) {
  const rows = isSecondary ? SYMBOL_ROWS_SECONDARY : SYMBOL_ROWS_PRIMARY;
  const isCyber = palette.mode === 'cyber_rgb';
  const isNeonLove = palette.mode === 'neon_love';
  const isPinkGlass = palette.mode === 'pink_glass';
  const isBibleLightning = palette.mode === 'bible_lightning';
  const loveColor = (idx: number, total: number) => {
    const ratio = total <= 1 ? 0.5 : idx / (total - 1);
    if (ratio < 0.34) return '#60A5FA';
    if (ratio > 0.68) return '#E879F9';
    return '#C084FC';
  };
  const bibleColor = (idx: number, total: number) => {
    const ratio = total <= 1 ? 0.5 : idx / (total - 1);
    if (ratio > 0.72) return '#FBBF24';
    if (ratio > 0.38) return '#7DD3FC';
    return '#38BDF8';
  };
  const colColor = (idx: number, total: number) =>
    isCyber
      ? getCyberRgbKeyColor((idx + rgbColorStep) % total, total, rgbColorPreset)
      : isNeonLove
        ? loveColor(idx, total)
        : isBibleLightning
          ? bibleColor(idx, total)
          : undefined;

  // Stable per-character handler so KeyButton's memo can skip re-renders.
  const handleChar = useCallback(
    (ch: string) => onKeyPress(ch),
    [onKeyPress],
  );

  return (
    <View style={styles.container}>
      {/* Row 1 */}
      <View style={styles.row}>
        {rows[0].map((char, idx) => (
          <KeyButton
            key={char}
            label={char}
            char={char}
            onPress={handleChar}
            palette={palette}
            height={keyHeight}
            showBorder={showKeyBorders}
            vibration={vibration}
            animatedSmash={animatedSmash}
            neonColor={colColor(idx, rows[0].length)}
            rgbPulseAnim={rgbPulseAnim}
            rgbGlowIntensity={rgbGlowIntensity}
            keyboardFont={keyboardFont}
          />
        ))}
      </View>

      {/* Row 2 (includes ₦, $, €, £, ¥ in primary mode) */}
      <View style={styles.row}>
        {rows[1].map((char, idx) => (
          <KeyButton
            key={char}
            label={char}
            char={char}
            onPress={handleChar}
            palette={palette}
            height={keyHeight}
            isActive={char === '₦'}
            showBorder={showKeyBorders}
            vibration={vibration}
            animatedSmash={animatedSmash}
            neonColor={colColor(idx, rows[1].length)}
            rgbPulseAnim={rgbPulseAnim}
            rgbGlowIntensity={rgbGlowIntensity}
            keyboardFont={keyboardFont}
          />
        ))}
      </View>

      {/* Row 3 */}
      <View style={styles.row}>
        <KeyButton
          label={isSecondary ? '?123' : '=\\<'}
          onPress={onToggleSecondary}
          palette={palette}
          height={keyHeight}
          flex={1.45}
          isModifier
          showBorder={showKeyBorders}
          vibration={vibration}
          neonColor={isCyber ? CYBER_SPECIAL_COLORS.symbols : undefined}
          rgbPulseAnim={rgbPulseAnim}
          rgbGlowIntensity={rgbGlowIntensity}
          accessibilityLabel="Toggle more symbols"
        />

        {rows[2].map((char, idx) => (
          <KeyButton
            key={char}
            label={char}
            char={char}
            onPress={handleChar}
            palette={palette}
            height={keyHeight}
            showBorder={showKeyBorders}
            vibration={vibration}
            animatedSmash={animatedSmash}
            neonColor={colColor(idx + 1, rows[2].length + 2)}
            rgbPulseAnim={rgbPulseAnim}
            rgbGlowIntensity={rgbGlowIntensity}
            keyboardFont={keyboardFont}
          />
        ))}

        <KeyButton
          iconName="backspace-outline"
          iconSize={19}
          previewLabel="⌫"
          onPress={onBackspace}
          onLongPress={onBackspaceWord}
          palette={palette}
          height={keyHeight}
          flex={1.45}
          isModifier
          showBorder={showKeyBorders}
          vibration={vibration}
          neonColor={isCyber ? CYBER_SPECIAL_COLORS.backspace : undefined}
          neonTextColor={isCyber ? CYBER_SPECIAL_COLORS.backspace : undefined}
          rgbPulseAnim={rgbPulseAnim}
          rgbGlowIntensity={rgbGlowIntensity}
          accessibilityLabel="Backspace"
        />
      </View>

      {/* Row 4 */}
      <View style={styles.row}>
        <KeyButton
          label="ABC"
          onPress={onSwitchLetters}
          palette={palette}
          height={keyHeight}
          flex={1.55}
          isModifier
          showBorder={showKeyBorders}
          vibration={vibration}
          neonColor={isCyber ? CYBER_SPECIAL_COLORS.symbols : undefined}
          neonTextColor={isCyber ? CYBER_SPECIAL_COLORS.symbols : undefined}
          rgbPulseAnim={rgbPulseAnim}
          rgbGlowIntensity={rgbGlowIntensity}
          accessibilityLabel="Switch to letters"
        />
        <KeyButton
          label=","
          char=","
          onPress={handleChar}
          palette={palette}
          height={keyHeight}
          flex={0.95}
          isModifier
          showBorder={showKeyBorders}
          vibration={vibration}
          neonColor={isCyber ? CYBER_SPECIAL_COLORS.comma : undefined}
          rgbPulseAnim={rgbPulseAnim}
          rgbGlowIntensity={rgbGlowIntensity}
        />
        <KeyButton
          label="₦"
          char="₦"
          onPress={handleChar}
          palette={palette}
          height={keyHeight}
          flex={1.0}
          isModifier
          showBorder={showKeyBorders}
          vibration={vibration}
          neonColor={isCyber ? CYBER_SPECIAL_COLORS.emoji : undefined}
          neonTextColor={isCyber ? CYBER_SPECIAL_COLORS.emoji : undefined}
          rgbPulseAnim={rgbPulseAnim}
          rgbGlowIntensity={rgbGlowIntensity}
          accessibilityLabel="Naira symbol"
        />
        <KeyButton
          label={
            isNeonLove
              ? '♡   Space   ♡'
              : isPinkGlass
                ? '🌸  Space  🌸'
                : isBibleLightning
                  ? '⚡  Space  ⚡'
                  : 'Space'
          }
          char=" "
          onPress={handleChar}
          palette={palette}
          height={keyHeight}
          flex={4.0}
          isSpacebar
          showBorder={showKeyBorders}
          vibration={vibration}
          neonColor={
            isCyber
              ? CYBER_SPECIAL_COLORS.spaceBorder
              : isNeonLove
                ? '#60A5FA'
                : isBibleLightning
                  ? '#38BDF8'
                  : undefined
          }
          rgbPulseAnim={rgbPulseAnim}
          rgbGlowIntensity={rgbGlowIntensity}
        />
        <KeyButton
          label="."
          char="."
          onPress={handleChar}
          palette={palette}
          height={keyHeight}
          flex={0.95}
          isModifier
          showBorder={showKeyBorders}
          vibration={vibration}
          neonColor={isCyber ? CYBER_SPECIAL_COLORS.period : undefined}
          rgbPulseAnim={rgbPulseAnim}
          rgbGlowIntensity={rgbGlowIntensity}
        />
        <KeyButton
          iconName="keyboard-return"
          iconSize={19}
          previewLabel="↵"
          onPress={onEnter}
          palette={palette}
          height={keyHeight}
          flex={1.55}
          isAccent
          showBorder={showKeyBorders}
          vibration={vibration}
          neonColor={isCyber ? CYBER_SPECIAL_COLORS.enter : undefined}
          neonTextColor={isCyber ? CYBER_SPECIAL_COLORS.enter : undefined}
          rgbPulseAnim={rgbPulseAnim}
          rgbGlowIntensity={rgbGlowIntensity}
          accessibilityLabel="Enter"
        />
      </View>
    </View>
  );
});

const styles = StyleSheet.create({
  container: {
    paddingHorizontal: 4,
    paddingTop: 6,
    paddingBottom: 6,
    gap: 6,
  },
  row: {
    flexDirection: 'row',
    alignItems: 'center',
  },
});
