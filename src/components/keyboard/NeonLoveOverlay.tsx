import React, { useEffect, useState } from 'react';
import { Animated, Easing, StyleSheet, Text, View } from 'react-native';

export interface NeonLoveBurst {
  id: number;
  xPercent: number;
  color: string;
  symbol: string;
}

interface NeonLoveOverlayProps {
  bursts: NeonLoveBurst[];
}

const AMBIENT_MOTES = [
  { id: 'm1', x: '12%', y: '18%', symbol: '🦋', color: '#38BDF8', size: 16, delay: 0 },
  { id: 'm2', x: '82%', y: '16%', symbol: '🦋', color: '#E879F9', size: 15, delay: 700 },
  { id: 'm3', x: '26%', y: '68%', symbol: '♡', color: '#EC4899', size: 14, delay: 350 },
  { id: 'm4', x: '72%', y: '62%', symbol: '♡', color: '#38BDF8', size: 15, delay: 1100 },
  { id: 'm5', x: '48%', y: '14%', symbol: '♡', color: '#F472B6', size: 13, delay: 500 },
  { id: 'm6', x: '90%', y: '44%', symbol: '✦', color: '#C084FC', size: 12, delay: 900 },
  { id: 'm7', x: '8%', y: '48%', symbol: '♡', color: '#A855F7', size: 13, delay: 1400 },
] as const;

function AmbientMote({
  x,
  y,
  symbol,
  color,
  size,
  delay,
}: (typeof AMBIENT_MOTES)[number]) {
  const [anim] = useState(() => new Animated.Value(0));

  useEffect(() => {
    const loop = Animated.loop(
      Animated.sequence([
        Animated.delay(delay),
        Animated.timing(anim, {
          toValue: 1,
          duration: 2800,
          easing: Easing.inOut(Easing.sin),
          useNativeDriver: true,
        }),
        Animated.timing(anim, {
          toValue: 0,
          duration: 2800,
          easing: Easing.inOut(Easing.sin),
          useNativeDriver: true,
        }),
      ]),
    );
    loop.start();
    return () => loop.stop();
  }, [anim, delay]);

  const translateY = anim.interpolate({
    inputRange: [0, 1],
    outputRange: [4, -8],
  });
  const opacity = anim.interpolate({
    inputRange: [0, 0.5, 1],
    outputRange: [0.35, 0.85, 0.4],
  });
  const scale = anim.interpolate({
    inputRange: [0, 0.5, 1],
    outputRange: [0.9, 1.15, 0.95],
  });

  return (
    <Animated.Text
      style={[
        styles.ambientMote,
        {
          left: x,
          top: y,
          color,
          fontSize: size,
          textShadowColor: color,
          opacity,
          transform: [{ translateY }, { scale }],
        },
      ]}>
      {symbol}
    </Animated.Text>
  );
}

function TypingBurstItem({ burst }: { burst: NeonLoveBurst }) {
  const [progress] = useState(() => new Animated.Value(0));

  useEffect(() => {
    Animated.timing(progress, {
      toValue: 1,
      duration: 780,
      easing: Easing.out(Easing.cubic),
      useNativeDriver: true,
    }).start();
  }, [progress]);

  const translateY = progress.interpolate({
    inputRange: [0, 1],
    outputRange: [0, -76],
  });
  const scale = progress.interpolate({
    inputRange: [0, 0.25, 1],
    outputRange: [0.6, 1.35, 0.85],
  });
  const opacity = progress.interpolate({
    inputRange: [0, 0.15, 0.75, 1],
    outputRange: [0, 0.95, 0.6, 0],
  });

  return (
    <Animated.View
      style={[
        styles.burstContainer,
        {
          left: `${burst.xPercent}%`,
          opacity,
          transform: [{ translateY }, { scale }],
        },
      ]}>
      <View
        style={[
          styles.glowHalo,
          {
            backgroundColor: burst.color,
            shadowColor: burst.color,
          },
        ]}
      />
      <Text
        style={[
          styles.burstSymbol,
          {
            color: burst.color,
            textShadowColor: burst.color,
          },
        ]}>
        {burst.symbol}
      </Text>
    </Animated.View>
  );
}

export function NeonLoveOverlay({ bursts }: NeonLoveOverlayProps) {
  const [auraAnim] = useState(() => new Animated.Value(0));

  useEffect(() => {
    const loop = Animated.loop(
      Animated.sequence([
        Animated.timing(auraAnim, {
          toValue: 1,
          duration: 3400,
          easing: Easing.inOut(Easing.sin),
          useNativeDriver: true,
        }),
        Animated.timing(auraAnim, {
          toValue: 0,
          duration: 3400,
          easing: Easing.inOut(Easing.sin),
          useNativeDriver: true,
        }),
      ]),
    );
    loop.start();
    return () => loop.stop();
  }, [auraAnim]);

  const auraOpacity = auraAnim.interpolate({
    inputRange: [0, 1],
    outputRange: [0.12, 0.28],
  });

  return (
    <View pointerEvents="none" style={styles.overlay}>
      {/* Soft breathing neon aura */}
      <Animated.View style={[styles.auraLeft, { opacity: auraOpacity }]} />
      <Animated.View style={[styles.auraRight, { opacity: auraOpacity }]} />

      {/* Ambient floating butterflies & hearts */}
      {AMBIENT_MOTES.map((mote) => (
        <AmbientMote key={mote.id} {...mote} />
      ))}

      {/* Typing-reactive neon hearts/butterflies/sparkles */}
      {bursts.map((burst) => (
        <TypingBurstItem key={burst.id} burst={burst} />
      ))}
    </View>
  );
}

const styles = StyleSheet.create({
  overlay: {
    position: 'absolute',
    top: 0,
    right: 0,
    bottom: 0,
    left: 0,
    overflow: 'hidden',
  },
  auraLeft: {
    position: 'absolute',
    left: -30,
    top: 10,
    width: 150,
    height: 150,
    borderRadius: 75,
    backgroundColor: '#38BDF8',
  },
  auraRight: {
    position: 'absolute',
    right: -30,
    bottom: 10,
    width: 160,
    height: 160,
    borderRadius: 80,
    backgroundColor: '#EC4899',
  },
  ambientMote: {
    position: 'absolute',
    textShadowOffset: { width: 0, height: 0 },
    textShadowRadius: 8,
  },
  burstContainer: {
    position: 'absolute',
    bottom: 24,
    alignItems: 'center',
    justifyContent: 'center',
  },
  glowHalo: {
    position: 'absolute',
    width: 26,
    height: 26,
    borderRadius: 13,
    opacity: 0.28,
    shadowOffset: { width: 0, height: 0 },
    shadowOpacity: 0.9,
    shadowRadius: 10,
  },
  burstSymbol: {
    fontSize: 18,
    fontWeight: '700',
    textShadowOffset: { width: 0, height: 0 },
    textShadowRadius: 10,
  },
});
