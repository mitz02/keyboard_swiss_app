import React, { useCallback } from 'react';
import { Animated, StyleSheet, View } from 'react-native';

import { NUMBER_ROW, QWERTY_ROWS } from '@/constants/keyboardLayout';
import {
  CYBER_SPECIAL_COLORS,
  getCyberRgbKeyColor,
  KeyboardPalette,
} from '@/constants/keyboardTheme';
import {
  KeyboardFontId,
  RgbColorPreset,
  RgbGlowIntensity,
  ShiftState,
} from '@/types/keyboard';

import { KeyButton } from './KeyButton';

const ROW_1_HINTS = ['1', '2', '3', '4', '5', '6', '7', '8', '9', '0'];
const ROW_2_HINTS = ['@', '#', '₦', '_', '&', '-', '+', '(', ')'];
const ROW_3_HINTS = ['*', '"', "'", ':', ';', '!', '?'];

interface LetterLayoutProps {
  palette: KeyboardPalette;
  keyHeight: number;
  shiftState: ShiftState;
  showNumberRow: boolean;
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
  onShiftPress: () => void;
  onEnter: () => void;
  onSwitchSymbols: () => void;
  onOpenEmoji: () => void;
}

export const LetterLayout = React.memo(function LetterLayout({
  palette,
  keyHeight,
  shiftState,
  showNumberRow,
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
  onShiftPress,
  onEnter,
  onSwitchSymbols,
  onOpenEmoji,
}: LetterLayoutProps) {
  const isUpper = shiftState !== 'off';
  const numberKeyHeight = Math.max(32, keyHeight - 10);
  const isCyber = palette.mode === 'cyber_rgb';
  const isNeonLove = palette.mode === 'neon_love';
  const isPinkGlass = palette.mode === 'pink_glass';
  const isBibleLightning = palette.mode === 'bible_lightning';
  const loveColor = (idx: number, total: number) => {
    const ratio = total <= 1 ? 0.5 : idx / (total - 1);
    if (ratio < 0.34) return '#60A5FA'; // Glowing cyan-blue left
    if (ratio > 0.68) return '#E879F9'; // Glowing magenta-violet right
    return '#C084FC'; // Cosmic violet center
  };
  const bibleColor = (idx: number, total: number) => {
    const ratio = total <= 1 ? 0.5 : idx / (total - 1);
    if (ratio > 0.72) return '#FBBF24'; // Celestial gold right
    if (ratio > 0.38) return '#7DD3FC'; // Ice-cyan center
    return '#38BDF8'; // Electric blue left
  };
  const colColor = (idx: number, total: number) =>
    isCyber
      ? getCyberRgbKeyColor((idx + rgbColorStep) % total, total, rgbColorPreset)
      : isNeonLove
        ? loveColor(idx, total)
        : isBibleLightning
          ? bibleColor(idx, total)
          : undefined;

  // One stable handler for every character key so KeyButton's memo can skip
  // re-rendering the whole keyboard on each keystroke.
  const handleChar = useCallback(
    (ch: string) => onKeyPress(ch),
    [onKeyPress],
  );

  return (
    <View style={styles.container}>
      {showNumberRow ? (
        <View style={styles.row}>
          {NUMBER_ROW.map((num, idx) => (
            <KeyButton
              key={num}
              label={num}
              char={num}
              onPress={handleChar}
              palette={palette}
              height={numberKeyHeight}
              showBorder={showKeyBorders}
              vibration={vibration}
              animatedSmash={animatedSmash}
              neonColor={colColor(idx, NUMBER_ROW.length)}
              rgbPulseAnim={rgbPulseAnim}
              rgbGlowIntensity={rgbGlowIntensity}
              keyboardFont={keyboardFont}
            />
          ))}
        </View>
      ) : null}

      {/* Row 1: Q - P */}
      <View style={styles.row}>
        {QWERTY_ROWS[0].map((letter, idx) => {
          const display = isUpper ? letter.toUpperCase() : letter;
          return (
            <KeyButton
              key={letter}
              label={display}
              subLabel={showNumberRow ? undefined : ROW_1_HINTS[idx]}
              char={display}
              onPress={handleChar}
              palette={palette}
              height={keyHeight}
              showBorder={showKeyBorders}
              vibration={vibration}
              animatedSmash={animatedSmash}
              neonColor={colColor(idx, QWERTY_ROWS[0].length)}
              rgbPulseAnim={rgbPulseAnim}
              rgbGlowIntensity={rgbGlowIntensity}
              keyboardFont={keyboardFont}
            />
          );
        })}
      </View>

      {/* Row 2: A - L */}
      <View style={[styles.row, styles.secondRow]}>
        {QWERTY_ROWS[1].map((letter, idx) => {
          const display = isUpper ? letter.toUpperCase() : letter;
          return (
            <KeyButton
              key={letter}
              label={display}
              subLabel={ROW_2_HINTS[idx]}
              char={display}
              onPress={handleChar}
              palette={palette}
              height={keyHeight}
              showBorder={showKeyBorders}
              vibration={vibration}
              animatedSmash={animatedSmash}
              neonColor={colColor(idx, QWERTY_ROWS[1].length)}
              rgbPulseAnim={rgbPulseAnim}
              rgbGlowIntensity={rgbGlowIntensity}
              keyboardFont={keyboardFont}
            />
          );
        })}
      </View>

      {/* Row 3: Shift + Z - M + Backspace */}
      <View style={styles.row}>
        <KeyButton
          iconName={
            shiftState === 'caps'
              ? 'apple-keyboard-caps'
              : shiftState === 'on'
                ? 'arrow-up-bold'
                : 'arrow-up-bold-outline'
          }
          iconSize={20}
          previewLabel={shiftState === 'caps' ? 'CAPS' : '⇧'}
          onPress={onShiftPress}
          palette={palette}
          height={keyHeight}
          flex={1.45}
          isModifier
          isActive={shiftState !== 'off'}
          showBorder={showKeyBorders}
          vibration={vibration}
          neonColor={
            isCyber
              ? CYBER_SPECIAL_COLORS.shift
              : isNeonLove || isBibleLightning
                ? '#38BDF8'
                : undefined
          }
          neonTextColor={isCyber ? CYBER_SPECIAL_COLORS.shift : undefined}
          rgbPulseAnim={rgbPulseAnim}
          rgbGlowIntensity={rgbGlowIntensity}
          accessibilityLabel="Shift"
        />

        {QWERTY_ROWS[2].map((letter, idx) => {
          const display = isUpper ? letter.toUpperCase() : letter;
          return (
            <KeyButton
              key={letter}
              label={display}
              subLabel={ROW_3_HINTS[idx]}
              char={display}
              onPress={handleChar}
              palette={palette}
              height={keyHeight}
              showBorder={showKeyBorders}
              vibration={vibration}
              animatedSmash={animatedSmash}
              neonColor={colColor(idx + 1, QWERTY_ROWS[2].length + 2)}
              rgbPulseAnim={rgbPulseAnim}
              rgbGlowIntensity={rgbGlowIntensity}
              keyboardFont={keyboardFont}
            />
          );
        })}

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
          neonColor={
            isCyber
              ? CYBER_SPECIAL_COLORS.backspace
              : isNeonLove
                ? '#EC4899'
                : isBibleLightning
                  ? '#60A5FA'
                  : undefined
          }
          neonTextColor={isCyber ? CYBER_SPECIAL_COLORS.backspace : undefined}
          rgbPulseAnim={rgbPulseAnim}
          rgbGlowIntensity={rgbGlowIntensity}
          accessibilityLabel="Backspace"
        />
      </View>

      {/* Row 4: ?123 , Emoji Space . Enter */}
      <View style={styles.row}>
        <KeyButton
          label="?123"
          onPress={onSwitchSymbols}
          palette={palette}
          height={keyHeight}
          flex={1.4}
          isModifier
          showBorder={showKeyBorders}
          vibration={vibration}
          neonColor={isCyber ? CYBER_SPECIAL_COLORS.symbols : undefined}
          neonTextColor={isCyber ? CYBER_SPECIAL_COLORS.symbols : undefined}
          rgbPulseAnim={rgbPulseAnim}
          rgbGlowIntensity={rgbGlowIntensity}
          accessibilityLabel="Switch to numbers and symbols"
        />
        <KeyButton
          label=","
          char=","
          onPress={handleChar}
          palette={palette}
          height={keyHeight}
          flex={0.9}
          isModifier
          showBorder={showKeyBorders}
          vibration={vibration}
          neonColor={isCyber ? CYBER_SPECIAL_COLORS.comma : undefined}
          rgbPulseAnim={rgbPulseAnim}
          rgbGlowIntensity={rgbGlowIntensity}
          accessibilityLabel="Comma"
        />
        <KeyButton
          iconName="emoticon-happy-outline"
          iconSize={19}
          previewLabel="☺"
          onPress={onOpenEmoji}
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
          accessibilityLabel="Emoji picker"
        />
        <KeyButton
          label={
            isNeonLove
              ? '♡   English   ♡'
              : isPinkGlass
                ? '🌸  English  🌸'
                : isBibleLightning
                  ? '⚡  English  ⚡'
                  : 'English'
          }
          char=" "
          onPress={handleChar}
          palette={palette}
          height={keyHeight}
          flex={4.2}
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
          keyboardFont={keyboardFont}
          accessibilityLabel="Space"
          style={styles.spaceKey}
        />
        <KeyButton
          label="."
          char="."
          onPress={handleChar}
          palette={palette}
          height={keyHeight}
          flex={0.9}
          isModifier
          showBorder={showKeyBorders}
          vibration={vibration}
          neonColor={isCyber ? CYBER_SPECIAL_COLORS.period : undefined}
          rgbPulseAnim={rgbPulseAnim}
          rgbGlowIntensity={rgbGlowIntensity}
          accessibilityLabel="Period"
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
          neonColor={
            isCyber
              ? CYBER_SPECIAL_COLORS.enter
              : isNeonLove
                ? '#E879F9'
                : isBibleLightning
                  ? '#FBBF24'
                  : undefined
          }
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
  secondRow: {
    paddingHorizontal: 12,
  },
  spaceKey: {
    opacity: 0.96,
  },
});
