import { MaterialCommunityIcons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import React, { ComponentRef, useRef, useState } from 'react';
import {
  Animated,
  Platform,
  Pressable,
  StyleProp,
  StyleSheet,
  Text,
  ViewStyle,
} from 'react-native';

import { useKeyPreview } from '@/components/keyboard/KeyPreviewContext';
import {
  KEYBOARD_FONT_STYLES,
  KeyboardPalette,
} from '@/constants/keyboardTheme';
import { KeyboardFontId, RgbGlowIntensity } from '@/types/keyboard';

function hexToRgba(hex: string, alpha: number): string {
  const clean = hex.replace('#', '');
  if (clean.length !== 6) return hex;
  const r = parseInt(clean.slice(0, 2), 16);
  const g = parseInt(clean.slice(2, 4), 16);
  const b = parseInt(clean.slice(4, 6), 16);
  return `rgba(${r}, ${g}, ${b}, ${alpha})`;
}

interface KeyButtonProps {
  label?: string;
  /** Character dispatched to `onPress` — keep it a primitive so memo works. */
  char?: string;
  iconName?: keyof typeof MaterialCommunityIcons.glyphMap;
  iconSize?: number;
  subLabel?: string;
  onPress: (char: string) => void;
  onLongPress?: () => void;
  palette: KeyboardPalette;
  height: number;
  flex?: number;
  isModifier?: boolean;
  isAccent?: boolean;
  isActive?: boolean;
  isSpacebar?: boolean;
  showBorder?: boolean;
  vibration?: boolean;
  animatedSmash?: boolean;
  neonColor?: string;
  neonTextColor?: string;
  rgbPulseAnim?: Animated.Value;
  rgbGlowIntensity?: RgbGlowIntensity;
  keyboardFont?: KeyboardFontId;
  accessibilityLabel?: string;
  style?: StyleProp<ViewStyle>;
  previewLabel?: string;
}

export const KeyButton = React.memo(function KeyButton({
  label,
  char,
  iconName,
  iconSize = 19,
  subLabel,
  onPress,
  onLongPress,
  palette,
  height,
  flex = 1,
  isModifier = false,
  isAccent = false,
  isActive = false,
  isSpacebar = false,
  showBorder = true,
  vibration = true,
  animatedSmash = false,
  neonColor,
  neonTextColor,
  rgbPulseAnim,
  rgbGlowIntensity = 'vivid',
  keyboardFont = 'default',
  accessibilityLabel,
  style,
  previewLabel,
}: KeyButtonProps) {
  const [smashAnim] = useState(() => new Animated.Value(0));
  const keyRef = useRef<ComponentRef<typeof Pressable>>(null);
  const keyPreview = useKeyPreview();
  const isCyberRgb = palette.mode === 'cyber_rgb';
  const isNeonLove = palette.mode === 'neon_love';
  const isPinkGlass = palette.mode === 'pink_glass';
  const isBibleLightning = palette.mode === 'bible_lightning';
  const effectiveNeon = neonColor ?? palette.accent;
  const vividGlow = rgbGlowIntensity === 'vivid';
  const fontCfg = KEYBOARD_FONT_STYLES[keyboardFont] ?? KEYBOARD_FONT_STYLES.default;

  const triggerHaptic = () => {
    if (vibration && Platform.OS !== 'web') {
      requestAnimationFrame(() => {
        void Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light);
      });
    }
  };

  const triggerSmash = () => {
    if (!animatedSmash) return;
    smashAnim.setValue(1);
    Animated.spring(smashAnim, {
      toValue: 0,
      friction: 6,
      tension: 380,
      useNativeDriver: true,
    }).start();
  };

  const emitPreview = () => {
    if (!keyPreview || !keyRef.current) return;
    const text = previewLabel ?? label;
    if (!text || isSpacebar) return;
    const node = keyRef.current;
    const container = keyPreview.containerRef.current;
    if (!container) return;
    node.measureInWindow((kx: number, ky: number, kw: number, kh: number) => {
      container.measureInWindow((cx: number, cy: number) => {
        keyPreview.show(text, {
          x: kx - cx,
          y: ky - cy,
          width: kw,
          height: kh,
        });
      });
    });
  };

  const handlePressIn = () => {
    if (!onLongPress) {
      onPress(char ?? '');
    }
    triggerHaptic();
    triggerSmash();
    emitPreview();
  };

  const handlePress = () => {
    if (onLongPress) {
      onPress(char ?? '');
    }
  };

  const handleLongPress = () => {
    if (!onLongPress) return;
    triggerHaptic();
    triggerSmash();
    onLongPress();
  };

  const scaleX = smashAnim.interpolate({
    inputRange: [0, 1],
    outputRange: [1, 1.14],
  });
  const scaleY = smashAnim.interpolate({
    inputRange: [0, 1],
    outputRange: [1, 0.84],
  });

  return (
    <Animated.View
      style={[
        styles.wrapper,
        { flex },
        animatedSmash && { transform: [{ scaleX }, { scaleY }] },
        isCyberRgb && rgbPulseAnim ? { opacity: rgbPulseAnim } : null,
      ]}>
      <Pressable
        ref={keyRef}
        onPressIn={handlePressIn}
        onPress={handlePress}
        onLongPress={onLongPress ? handleLongPress : undefined}
        delayLongPress={240}
        hitSlop={{ top: 4, bottom: 4, left: 3, right: 3 }}
        accessibilityLabel={accessibilityLabel ?? label ?? 'Key'}
        style={({ pressed }) => {
          if (isCyberRgb) {
            const glassBg = pressed
              ? hexToRgba(effectiveNeon, vividGlow ? 0.28 : 0.18)
              : isAccent
                ? hexToRgba(effectiveNeon, 0.24)
                : isActive
                  ? hexToRgba(effectiveNeon, 0.22)
                  : isSpacebar
                    ? 'rgba(7, 7, 12, 0.96)'
                    : isModifier
                      ? 'rgba(12, 12, 20, 0.95)'
                      : 'rgba(9, 10, 15, 0.94)';

            const borderCol = pressed
              ? '#FFFFFF'
              : isSpacebar
                ? hexToRgba(effectiveNeon, vividGlow ? 0.58 : 0.42)
                : hexToRgba(
                    effectiveNeon,
                    isModifier || isAccent || isActive
                      ? vividGlow
                        ? 0.95
                        : 0.78
                      : vividGlow
                        ? 0.8
                        : 0.58,
                  );

            return [
              styles.key,
              styles.cyberKey,
              {
                height,
                backgroundColor: glassBg,
                borderColor: showBorder || isActive || isSpacebar ? borderCol : 'transparent',
                borderWidth: isModifier || isAccent || isActive ? 1.45 : 1.15,
                shadowColor: effectiveNeon,
                shadowOpacity: pressed ? 0.95 : vividGlow ? 0.52 : 0.28,
                shadowRadius: pressed ? 10 : vividGlow ? 6 : 3,
                elevation: pressed ? 6 : vividGlow ? 3 : 1,
                transform: [{ scale: pressed ? 0.97 : 1 }],
              },
              style,
            ];
          }

          if (isNeonLove) {
            const loveNeon = neonColor ?? '#C084FC';
            const loveBg = pressed
              ? hexToRgba(loveNeon, 0.44)
              : isAccent
                ? 'rgba(217, 70, 239, 0.52)'
                : isActive
                  ? hexToRgba(loveNeon, 0.34)
                  : isSpacebar
                    ? 'rgba(12, 8, 28, 0.38)'
                    : isModifier
                      ? 'rgba(18, 10, 40, 0.42)'
                      : 'rgba(14, 9, 32, 0.32)';

            return [
              styles.key,
              styles.neonLoveKey,
              {
                height,
                backgroundColor: loveBg,
                borderColor: pressed
                  ? '#FFFFFF'
                  : hexToRgba(loveNeon, isAccent || isModifier ? 0.92 : 0.72),
                borderWidth: isAccent || isModifier ? 1.5 : 1.2,
                shadowColor: loveNeon,
                shadowOpacity: pressed ? 0.95 : 0.65,
                shadowRadius: pressed ? 11 : 7,
                elevation: pressed ? 6 : 3,
                transform: [{ scale: pressed ? 0.96 : 1 }],
              },
              style,
            ];
          }

          if (isBibleLightning) {
            const boltNeon = neonColor ?? '#38BDF8';
            const boltBg = pressed
              ? hexToRgba(boltNeon, 0.42)
              : isAccent
                ? 'rgba(251, 191, 36, 0.32)'
                : isActive
                  ? hexToRgba(boltNeon, 0.32)
                  : isSpacebar
                    ? 'rgba(5, 11, 28, 0.40)'
                    : isModifier
                      ? 'rgba(9, 18, 44, 0.44)'
                      : 'rgba(6, 13, 32, 0.34)';

            return [
              styles.key,
              styles.cyberKey,
              {
                height,
                backgroundColor: boltBg,
                borderColor: pressed
                  ? '#FFFFFF'
                  : hexToRgba(boltNeon, isAccent || isModifier ? 0.92 : 0.72),
                borderWidth: isAccent || isModifier ? 1.45 : 1.15,
                shadowColor: boltNeon,
                shadowOpacity: pressed ? 0.95 : 0.6,
                shadowRadius: pressed ? 10 : 7,
                elevation: pressed ? 6 : 3,
                transform: [{ scale: pressed ? 0.96 : 1 }],
              },
              style,
            ];
          }

          if (isPinkGlass) {
            const glassBg = pressed
              ? isAccent
                ? 'rgba(219, 39, 119, 0.92)'
                : 'rgba(255, 255, 255, 0.86)'
              : isAccent
                ? 'rgba(236, 72, 153, 0.82)'
                : isActive
                  ? 'rgba(244, 114, 182, 0.42)'
                  : isSpacebar
                    ? 'rgba(255, 245, 250, 0.62)'
                    : isModifier
                      ? 'rgba(255, 214, 232, 0.62)'
                      : 'rgba(255, 244, 249, 0.54)';

            return [
              styles.key,
              styles.pinkGlassKey,
              {
                height,
                backgroundColor: glassBg,
                borderColor: pressed
                  ? '#EC4899'
                  : isAccent
                    ? 'rgba(255, 255, 255, 0.75)'
                    : isActive
                      ? '#EC4899'
                      : 'rgba(255, 255, 255, 0.88)',
                borderWidth: 1.15,
                shadowColor: '#F472B6',
                shadowOpacity: pressed ? 0.55 : 0.28,
                shadowRadius: pressed ? 8 : 5,
                elevation: pressed ? 4 : 2,
                transform: [{ scale: pressed ? 0.96 : 1 }],
              },
              style,
            ];
          }

          let bg = isModifier ? palette.keyModifierBg : palette.keyBg;
          if (isActive) bg = palette.accentSoft;
          if (isAccent) bg = palette.accent;
          if (pressed) {
            bg = isAccent
              ? palette.accentPressed
              : isModifier
                ? palette.keyModifierPressedBg
                : palette.keyPressedBg;
          }

          return [
            styles.key,
            {
              height,
              backgroundColor: bg,
              borderColor: isActive
                ? palette.accent
                : showBorder
                  ? palette.keyBorder
                  : 'transparent',
              borderWidth: showBorder || isActive ? 1 : 0,
              transform: [{ scale: pressed ? 0.96 : 1 }],
            },
            style,
          ];
        }}>
      {iconName ? (
        <MaterialCommunityIcons
          name={iconName}
          size={iconSize}
          color={
            isNeonLove || isBibleLightning
              ? '#FFFFFF'
              : isCyberRgb
                ? neonTextColor ?? (isActive ? effectiveNeon : '#FFFFFF')
                : isAccent
                  ? palette.accentText
                  : isActive
                    ? palette.accent
                    : palette.keyText
          }
        />
      ) : (
        <Text
          numberOfLines={1}
          style={[
            styles.label,
            isModifier && styles.modifierLabel,
            (isNeonLove || isBibleLightning) && styles.neonLoveLabel,
            !isModifier && {
              fontFamily: fontCfg.fontFamily,
              fontWeight: fontCfg.fontWeight,
              fontStyle: fontCfg.fontStyle,
              letterSpacing: fontCfg.letterSpacing,
            },
            {
              color: isNeonLove || isBibleLightning
                ? '#FFFFFF'
                : isCyberRgb
                  ? neonTextColor ?? (isActive ? effectiveNeon : '#FFFFFF')
                  : isAccent
                    ? palette.accentText
                    : isActive
                      ? palette.accent
                      : palette.keyText,
            },
          ]}>
          {label}
        </Text>
      )}
      {subLabel ? (
        <Text style={[styles.subLabel, { color: palette.keySubtext }]}>
          {subLabel}
        </Text>
      ) : null}
      </Pressable>
    </Animated.View>
  );
});

const styles = StyleSheet.create({
  wrapper: {
    marginHorizontal: 2,
  },
  key: {
    width: '100%',
    borderRadius: 6,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 2,
  },
  cyberKey: {
    borderRadius: 6,
    shadowOffset: { width: 0, height: 0 },
  },
  neonLoveKey: {
    borderRadius: 6,
    shadowOffset: { width: 0, height: 0 },
  },
  pinkGlassKey: {
    borderRadius: 6,
    shadowOffset: { width: 0, height: 2 },
  },
  neonLoveLabel: {
    fontWeight: '700',
    textShadowColor: 'rgba(0, 0, 0, 0.75)',
    textShadowOffset: { width: 0, height: 1 },
    textShadowRadius: 3,
  },
  label: {
    fontSize: 22,
    fontWeight: '400',
    includeFontPadding: false,
    paddingTop: 2,
  },
  modifierLabel: {
    fontSize: 13.5,
    fontWeight: '600',
    paddingTop: 0,
  },
  subLabel: {
    position: 'absolute',
    top: 2,
    right: 4,
    fontSize: 9.5,
    fontWeight: '500',
    opacity: 0.75,
  },
});
