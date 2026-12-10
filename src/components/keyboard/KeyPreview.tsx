import React, { useEffect, useState } from 'react';
import { Animated, StyleSheet, Text, View } from 'react-native';

import {
  KEYBOARD_FONT_STYLES,
  KeyboardPalette,
} from '@/constants/keyboardTheme';
import { KeyboardFontId } from '@/types/keyboard';

export interface KeyPreviewRect {
  x: number;
  y: number;
  width: number;
  height: number;
}

interface KeyPreviewProps {
  label: string;
  rect: KeyPreviewRect;
  palette: KeyboardPalette;
  keyboardFont?: KeyboardFontId;
}

const GAP_ABOVE_KEY = 14;
const MIN_BUBBLE_WIDTH = 54;
const MIN_BUBBLE_HEIGHT = 54;

function bubbleSurface(palette: KeyboardPalette): string {
  switch (palette.mode) {
    case 'pink_glass':
      return 'rgba(255, 255, 255, 0.97)';
    case 'neon_love':
      return 'rgba(24, 12, 48, 0.96)';
    case 'bible_lightning':
      return 'rgba(6, 14, 34, 0.96)';
    case 'cyber_rgb':
      return 'rgba(8, 10, 18, 0.97)';
    default:
      return palette.keyPressedBg;
  }
}

function bubbleText(palette: KeyboardPalette): string {
  return palette.mode === 'pink_glass' ? '#1A1220' : palette.keyText;
}

/**
 * Brief enlarged key popup shown above the pressed key (iOS-style),
 * offset by a small gap so it floats clear of the key itself.
 */
export function KeyPreview({
  label,
  rect,
  palette,
  keyboardFont = 'default',
}: KeyPreviewProps) {
  const [opacity] = useState(() => new Animated.Value(0));
  const [scale] = useState(() => new Animated.Value(0.55));

  useEffect(() => {
    Animated.parallel([
      Animated.timing(opacity, {
        toValue: 1,
        duration: 70,
        useNativeDriver: true,
      }),
      Animated.spring(scale, {
        toValue: 1,
        friction: 6,
        tension: 420,
        useNativeDriver: true,
      }),
    ]).start();
  }, [opacity, scale]);

  const fontCfg =
    KEYBOARD_FONT_STYLES[keyboardFont] ?? KEYBOARD_FONT_STYLES.default;
  const fontSize = label.length > 4 ? 15 : label.length > 1 ? 22 : 30;
  const bubbleWidth = Math.max(rect.width, MIN_BUBBLE_WIDTH);
  const bubbleHeight = Math.max(rect.height * 0.95, MIN_BUBBLE_HEIGHT);
  const left = rect.x + rect.width / 2 - bubbleWidth / 2;
  const top = Math.max(2, rect.y - bubbleHeight - GAP_ABOVE_KEY);

  const surface = bubbleSurface(palette);
  const textColor = bubbleText(palette);
  const accent = palette.accent;

  return (
    <Animated.View
      pointerEvents="none"
      style={[styles.wrap, { left, top, opacity, transform: [{ scale }] }]}>
      <View
        style={[
          styles.bubble,
          {
            width: bubbleWidth,
            height: bubbleHeight,
            backgroundColor: surface,
            borderColor: accent,
            shadowColor: accent,
          },
        ]}>
        <Text
          numberOfLines={1}
          style={[
            styles.label,
            {
              fontSize,
              color: textColor,
              fontFamily: fontCfg.fontFamily,
              fontWeight: fontCfg.fontWeight === '400' ? '600' : fontCfg.fontWeight,
            },
          ]}>
          {label}
        </Text>
      </View>
      <View style={[styles.tail, { borderTopColor: surface }]} />
    </Animated.View>
  );
}

const styles = StyleSheet.create({
  wrap: {
    position: 'absolute',
    zIndex: 1000,
    elevation: 20,
    alignItems: 'center',
  },
  bubble: {
    borderRadius: 12,
    borderWidth: 1.5,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 12,
    shadowOffset: { width: 0, height: 4 },
    shadowOpacity: 0.45,
    shadowRadius: 8,
    elevation: 10,
  },
  label: {
    includeFontPadding: false,
    textAlign: 'center',
  },
  tail: {
    width: 0,
    height: 0,
    marginTop: -1,
    borderLeftWidth: 7,
    borderRightWidth: 7,
    borderTopWidth: 9,
    borderLeftColor: 'transparent',
    borderRightColor: 'transparent',
    opacity: 0.95,
  },
});
