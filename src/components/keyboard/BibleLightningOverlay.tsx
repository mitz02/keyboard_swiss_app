import React, { useEffect, useState } from 'react';
import { Animated, Easing, StyleSheet, Text, View } from 'react-native';

export interface BibleLightningBurst {
  id: number;
  xPercent: number;
  color: string;
  symbol: string;
}

interface BibleLightningOverlayProps {
  bursts: BibleLightningBurst[];
}

const AMBIENT_SPARKS = [
  { id: 's1', x: '14%', y: '16%', symbol: '⚡', color: '#38BDF8', size: 14, delay: 0 },
  { id: 's2', x: '84%', y: '18%', symbol: '✦', color: '#FBBF24', size: 13, delay: 550 },
  { id: 's3', x: '24%', y: '68%', symbol: '✧', color: '#7DD3FC', size: 13, delay: 300 },
  { id: 's4', x: '76%', y: '64%', symbol: '⚡', color: '#60A5FA', size: 14, delay: 900 },
  { id: 's5', x: '50%', y: '12%', symbol: '✦', color: '#FDE68A', size: 12, delay: 450 },
  { id: 's6', x: '90%', y: '48%', symbol: '✧', color: '#38BDF8', size: 12, delay: 1100 },
  { id: 's7', x: '8%', y: '48%', symbol: '✦', color: '#FBBF24', size: 12, delay: 750 },
] as const;

function AmbientSpark({
  x,
  y,
  symbol,
  color,
  size,
  delay,
}: (typeof AMBIENT_SPARKS)[number]) {
  const [anim] = useState(() => new Animated.Value(0));

  useEffect(() => {
    const loop = Animated.loop(
      Animated.sequence([
        Animated.delay(delay),
        Animated.timing(anim, {
          toValue: 1,
          duration: 2400,
          easing: Easing.inOut(Easing.sin),
          useNativeDriver: true,
        }),
        Animated.timing(anim, {
          toValue: 0,
          duration: 2400,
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
    outputRange: [3, -6],
  });
  const opacity = anim.interpolate({
    inputRange: [0, 0.45, 1],
    outputRange: [0.3, 0.92, 0.35],
  });
  const scale = anim.interpolate({
    inputRange: [0, 0.5, 1],
    outputRange: [0.85, 1.2, 0.9],
  });

  return (
    <Animated.Text
      style={[
        styles.ambientSpark,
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

function LightningBurstItem({ burst }: { burst: BibleLightningBurst }) {
  const [progress] = useState(() => new Animated.Value(0));

  useEffect(() => {
    Animated.timing(progress, {
      toValue: 1,
      duration: 680,
      easing: Easing.out(Easing.cubic),
      useNativeDriver: true,
    }).start();
  }, [progress]);

  const translateY = progress.interpolate({
    inputRange: [0, 1],
    outputRange: [0, -68],
  });
  const scale = progress.interpolate({
    inputRange: [0, 0.2, 1],
    outputRange: [0.6, 1.4, 0.85],
  });
  const opacity = progress.interpolate({
    inputRange: [0, 0.12, 0.7, 1],
    outputRange: [0, 1, 0.65, 0],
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
          styles.electricHalo,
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

export function BibleLightningOverlay({ bursts }: BibleLightningOverlayProps) {
  const [flashAnim] = useState(() => new Animated.Value(0));

  useEffect(() => {
    const loop = Animated.loop(
      Animated.sequence([
        Animated.timing(flashAnim, {
          toValue: 1,
          duration: 2800,
          easing: Easing.inOut(Easing.sin),
          useNativeDriver: true,
        }),
        Animated.timing(flashAnim, {
          toValue: 0,
          duration: 2800,
          easing: Easing.inOut(Easing.sin),
          useNativeDriver: true,
        }),
      ]),
    );
    loop.start();
    return () => loop.stop();
  }, [flashAnim]);

  const blueAuraOpacity = flashAnim.interpolate({
    inputRange: [0, 1],
    outputRange: [0.14, 0.34],
  });
  const goldAuraOpacity = flashAnim.interpolate({
    inputRange: [0, 1],
    outputRange: [0.22, 0.1],
  });

  return (
    <View pointerEvents="none" style={styles.overlay}>
      <Animated.View style={[styles.blueAura, { opacity: blueAuraOpacity }]} />
      <Animated.View style={[styles.goldAura, { opacity: goldAuraOpacity }]} />

      {AMBIENT_SPARKS.map((spark) => (
        <AmbientSpark key={spark.id} {...spark} />
      ))}

      {bursts.map((burst) => (
        <LightningBurstItem key={burst.id} burst={burst} />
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
  blueAura: {
    position: 'absolute',
    left: -20,
    top: 8,
    width: 170,
    height: 170,
    borderRadius: 85,
    backgroundColor: '#38BDF8',
  },
  goldAura: {
    position: 'absolute',
    right: -20,
    bottom: 8,
    width: 150,
    height: 150,
    borderRadius: 75,
    backgroundColor: '#FBBF24',
  },
  ambientSpark: {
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
  electricHalo: {
    position: 'absolute',
    width: 26,
    height: 26,
    borderRadius: 13,
    opacity: 0.32,
    shadowOffset: { width: 0, height: 0 },
    shadowOpacity: 0.95,
    shadowRadius: 10,
  },
  burstSymbol: {
    fontSize: 17,
    fontWeight: '700',
    textShadowOffset: { width: 0, height: 0 },
    textShadowRadius: 10,
  },
});
