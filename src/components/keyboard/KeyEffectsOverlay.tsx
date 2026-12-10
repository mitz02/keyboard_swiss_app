import React, { useEffect, useState } from 'react';
import { Animated, StyleSheet, Text, View } from 'react-native';

import { KeyEffectStyle } from '@/types/keyboard';

export interface KeyBurst {
  id: number;
  label: string;
  xPercent: number;
  effectStyle: KeyEffectStyle;
}

interface KeyEffectsOverlayProps {
  bursts: KeyBurst[];
  accentColor: string;
}

const FIRE_POOL = ['🔥', '⚡', '💥', '✨'];
const EMOJI_POOL = ['💚', '🌟', '💎', '🥳', '🚀', '✨'];

function BurstParticle({
  burst,
  accentColor,
}: {
  burst: KeyBurst;
  accentColor: string;
}) {
  const [progress] = useState(() => new Animated.Value(0));
  const [driftX] = useState(() => ((burst.id % 5) - 2) * 14);
  const [glyph] = useState(() => {
    if (burst.effectStyle === 'fire') {
      return FIRE_POOL[burst.id % FIRE_POOL.length];
    }
    if (burst.effectStyle === 'emoji') {
      return EMOJI_POOL[burst.id % EMOJI_POOL.length];
    }
    if (burst.effectStyle === 'smash') {
      return burst.label.trim() ? burst.label : '💥';
    }
    const mix = [...FIRE_POOL, ...EMOJI_POOL];
    return mix[burst.id % mix.length];
  });

  useEffect(() => {
    Animated.timing(progress, {
      toValue: 1,
      duration: 620,
      useNativeDriver: true,
    }).start();
  }, [progress]);

  const translateY = progress.interpolate({
    inputRange: [0, 1],
    outputRange: [12, -68],
  });

  const translateX = progress.interpolate({
    inputRange: [0, 1],
    outputRange: [0, driftX],
  });

  const scale = progress.interpolate({
    inputRange: [0, 0.25, 0.7, 1],
    outputRange: [0.5, 1.35, 1.05, 0.65],
  });

  const opacity = progress.interpolate({
    inputRange: [0, 0.15, 0.75, 1],
    outputRange: [0, 1, 0.9, 0],
  });

  const ringScale = progress.interpolate({
    inputRange: [0, 1],
    outputRange: [0.4, 2.2],
  });

  const ringOpacity = progress.interpolate({
    inputRange: [0, 0.3, 1],
    outputRange: [0.85, 0.45, 0],
  });

  return (
    <View
      pointerEvents="none"
      style={[styles.burstAnchor, { left: `${burst.xPercent}%` }]}>
      <Animated.View
        style={[
          styles.smashRing,
          {
            borderColor: accentColor,
            opacity: ringOpacity,
            transform: [{ scale: ringScale }],
          },
        ]}
      />
      <Animated.View
        style={{
          opacity,
          transform: [{ translateY }, { translateX }, { scale }],
        }}>
        <Text style={[styles.glyphText, { color: accentColor }]}>{glyph}</Text>
      </Animated.View>
    </View>
  );
}

export function KeyEffectsOverlay({
  bursts,
  accentColor,
}: KeyEffectsOverlayProps) {
  if (bursts.length === 0) return null;

  return (
    <View pointerEvents="none" style={styles.overlay}>
      {bursts.map((burst) => (
        <BurstParticle
          key={burst.id}
          burst={burst}
          accentColor={accentColor}
        />
      ))}
    </View>
  );
}

const styles = StyleSheet.create({
  overlay: {
    position: 'absolute',
    left: 0,
    right: 0,
    top: -10,
    height: 70,
    zIndex: 50,
    overflow: 'visible',
  },
  burstAnchor: {
    position: 'absolute',
    top: 12,
    alignItems: 'center',
    justifyContent: 'center',
  },
  smashRing: {
    position: 'absolute',
    width: 24,
    height: 24,
    borderRadius: 12,
    borderWidth: 2,
  },
  glyphText: {
    fontSize: 20,
    fontWeight: '900',
  },
});
