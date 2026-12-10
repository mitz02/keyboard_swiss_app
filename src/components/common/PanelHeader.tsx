import { MaterialCommunityIcons } from '@expo/vector-icons';
import React from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';

import { KeyboardPalette } from '@/constants/keyboardTheme';

interface PanelHeaderProps {
  title: string;
  subtitle?: string;
  palette: KeyboardPalette;
  onBack: () => void;
  rightAction?: React.ReactNode;
}

export function PanelHeader({
  title,
  subtitle,
  palette,
  onBack,
  rightAction,
}: PanelHeaderProps) {
  return (
    <View
      style={[
        styles.container,
        {
          borderBottomColor: palette.border,
          backgroundColor: palette.toolbarBg,
        },
      ]}>
      <Pressable
        onPress={onBack}
        hitSlop={8}
        accessibilityLabel="Back to keyboard"
        style={({ pressed }) => [
          styles.backButton,
          {
            backgroundColor: pressed ? palette.keyPressedBg : palette.keyModifierBg,
          },
        ]}>
        <MaterialCommunityIcons
          name="keyboard-outline"
          size={17}
          color={palette.textPrimary}
        />
        <Text style={[styles.backLabel, { color: palette.textPrimary }]}>Keys</Text>
      </Pressable>

      <View style={styles.titleBlock}>
        <Text
          numberOfLines={1}
          style={[styles.title, { color: palette.textPrimary }]}>
          {title}
        </Text>
        {subtitle ? (
          <Text
            numberOfLines={1}
            style={[styles.subtitle, { color: palette.textMuted }]}>
            {subtitle}
          </Text>
        ) : null}
      </View>

      <View style={styles.rightSlot}>{rightAction}</View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 10,
    paddingVertical: 8,
    borderBottomWidth: StyleSheet.hairlineWidth,
    gap: 8,
  },
  backButton: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    paddingHorizontal: 9,
    paddingVertical: 5,
    borderRadius: 8,
  },
  backLabel: {
    fontSize: 12,
    fontWeight: '600',
  },
  titleBlock: {
    flex: 1,
    alignItems: 'center',
  },
  title: {
    fontSize: 14,
    fontWeight: '700',
    letterSpacing: 0.1,
  },
  subtitle: {
    fontSize: 11,
    marginTop: 1,
  },
  rightSlot: {
    minWidth: 56,
    alignItems: 'flex-end',
  },
});
