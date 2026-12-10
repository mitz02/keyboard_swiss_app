import React, { useEffect, useState } from 'react';
import { Animated, Easing, StyleSheet, Text, View } from 'react-native';

export interface PinkGlassBurst {
  id: number;
  xPercent: number;
  color: string;
  symbol: string;
}

interface PinkGlassOverlayProps {
  bursts: PinkGlassBurst[];
}

const AMBIENT_PETALS = [
  { id: 'p1', x: '10%', y: '14%', symbol: '🌸', color: '#F472B6', size: 15, delay: 0 },
  { id: 'p2', x: '84%', y: '18%', symbol: '✨', color: '#FB7185', size: 13, delay: 600 },
  { id: 'p3', x: '22%', y: '70%', symbol: '♡', color: '#EC4899', size: 14, delay: 300 },
  { id: 'p4', x: '74%', y: '64%', symbol: '🌸', color: '#F472B6', size: 14, delay: 950 },
  { id: 'p5', x: '50%', y: '12%', symbol: '✦', color: '#DB2777', size: 12, delay: 450 },
  { id: 'p6', x: '90%', y: '46%', symbol: '♡', color: '#F472B6', size: 13, delay: 1150 },
  { id: 'p7', x: '8%', y: '50%', symbol: '✨', color: '#EC4899', size: 13, delay: 800 },
] as const;

function AmbientPetal({
  x,
  y,
  symbol,
  color,
  size,
  delay,
}: (typeof AMBIENT_PETALS)[number]) {
  const [anim] = useState(() => new Animated.Value(0));

  useEffect(() => {
    const loop = Animated.loop(
      Animated.sequence([
        Animated.delay(delay),
        Animated.timing(anim, {
          toValue: 1,
          duration: 3000,
          easing: Easing.inOut(Easing.sin),
          useNativeDriver: true,
        }),
        Animated.timing(anim, {
          toValue: 0,
          duration: 3000,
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
    outputRange: [-5, 7],
  });
  const translateX = anim.interpolate({
    inputRange: [0, 0.5, 1],
    outputRange: [-3, 4, -3],
  });
  const opacity = anim.interpolate({
    inputRange: [0, 0.5, 1],
    outputRange: [0.38, 0.85, 0.42],
  });

  return (
    <Animated.Text
      style={[
        styles.ambientPetal,
        {
          left: x,
          top: y,
          color,
          fontSize: size,
          opacity,
          transform: [{ translateY }, { translateX }],
        },
      ]}>
      {symbol}
    </Animated.Text>
  );
}

function PinkBurstItem({ burst }: { burst: PinkGlassBurst }) {
  const [progress] = useState(() => new Animated.Value(0));

  useEffect(() => {
    Animated.timing(progress, {
      toValue: 1,
      duration: 750,
      easing: Easing.out(Easing.cubic),
      useNativeDriver: true,
    }).start();
  }, [progress]);

  const translateY = progress.interpolate({
    inputRange: [0, 1],
    outputRange: [0, -72],
  });
  const scale = progress.interpolate({
    inputRange: [0, 0.25, 1],
    outputRange: [0.65, 1.32, 0.88],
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
          styles.pearlHalo,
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
            textShadowColor: '#FFFFFF',
          },
        ]}>
        {burst.symbol}
      </Text>
    </Animated.View>
  );
}

export function PinkGlassOverlay({ bursts }: PinkGlassOverlayProps) {
  const [shimmer] = useState(() => new Animated.Value(0));

  useEffect(() => {
    const loop = Animated.loop(
      Animated.sequence([
        Animated.timing(shimmer, {
          toValue: 1,
          duration: 3600,
          easing: Easing.inOut(Easing.sin),
          useNativeDriver: true,
        }),
        Animated.timing(shimmer, {
          toValue: 0,
          duration: 3600,
          easing: Easing.inOut(Easing.sin),
          useNativeDriver: true,
        }),
      ]),
    );
    loop.start();
    return () => loop.stop();
  }, [shimmer]);

  const shimmerOpacity = shimmer.interpolate({
    inputRange: [0, 1],
    outputRange: [0.16, 0.34],
  });

  return (
    <View pointerEvents="none" style={styles.overlay}>
      <Animated.View style={[styles.glowOrbLeft, { opacity: shimmerOpacity }]} />
      <Animated.View style={[styles.glowOrbRight, { opacity: shimmerOpacity }]} />

      {AMBIENT_PETALS.map((petal) => (
        <AmbientPetal key={petal.id} {...petal} />
      ))}

      {bursts.map((burst) => (
        <PinkBurstItem key={burst.id} burst={burst} />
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
  glowOrbLeft: {
    position: 'absolute',
    left: -25,
    top: -10,
    width: 150,
    height: 150,
    borderRadius: 75,
    backgroundColor: '#F9A8D4',
  },
  glowOrbRight: {
    position: 'absolute',
    right: -25,
    bottom: -10,
    width: 160,
    height: 160,
    borderRadius: 80,
    backgroundColor: '#FBCFE8',
  },
  ambientPetal: {
    position: 'absolute',
    textShadowColor: 'rgba(255, 255, 255, 0.85)',
    textShadowOffset: { width: 0, height: 0 },
    textShadowRadius: 6,
  },
  burstContainer: {
    position: 'absolute',
    bottom: 24,
    alignItems: 'center',
    justifyContent: 'center',
  },
  pearlHalo: {
    position: 'absolute',
    width: 24,
    height: 24,
    borderRadius: 12,
    opacity: 0.25,
    shadowOffset: { width: 0, height: 0 },
    shadowOpacity: 0.8,
    shadowRadius: 8,
  },
  burstSymbol: {
    fontSize: 17,
    fontWeight: '700',
    textShadowOffset: { width: 0, height: 0 },
    textShadowRadius: 6,
  },
});
