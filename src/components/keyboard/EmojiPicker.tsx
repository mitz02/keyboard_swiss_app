import { MaterialCommunityIcons } from '@expo/vector-icons';
import React, { useState } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';

import { PanelHeader } from '@/components/common/PanelHeader';
import { EMOJI_CATEGORIES } from '@/constants/keyboardLayout';
import { KeyboardPalette } from '@/constants/keyboardTheme';

interface EmojiPickerProps {
  palette: KeyboardPalette;
  panelHeight: number;
  onSelectEmoji: (emoji: string) => void;
  onBackspace: () => void;
  onBackToKeyboard: () => void;
}

export function EmojiPicker({
  palette,
  panelHeight,
  onSelectEmoji,
  onBackspace,
  onBackToKeyboard,
}: EmojiPickerProps) {
  const [activeCatId, setActiveCatId] = useState<string>(EMOJI_CATEGORIES[0].id);

  const activeCategory =
    EMOJI_CATEGORIES.find((cat) => cat.id === activeCatId) ?? EMOJI_CATEGORIES[0];

  return (
    <View style={[styles.container, { height: panelHeight, backgroundColor: palette.keyboardBg }]}>
      <PanelHeader
        title="Emojis"
        subtitle={activeCategory.label}
        palette={palette}
        onBack={onBackToKeyboard}
        rightAction={
          <Pressable
            onPress={onBackspace}
            hitSlop={8}
            accessibilityLabel="Backspace"
            style={({ pressed }) => [
              styles.backspaceBtn,
              {
                backgroundColor: pressed ? palette.keyPressedBg : palette.keyModifierBg,
              },
            ]}>
            <MaterialCommunityIcons
              name="backspace-outline"
              size={17}
              color={palette.textPrimary}
            />
          </Pressable>
        }
      />

      <ScrollView
        contentContainerStyle={styles.grid}
        showsVerticalScrollIndicator={false}>
        {activeCategory.emojis.map((emoji, idx) => (
          <Pressable
            key={`${activeCategory.id}-${idx}`}
            onPress={() => onSelectEmoji(emoji)}
            style={({ pressed }) => [
              styles.emojiCell,
              {
                backgroundColor: pressed ? palette.keyPressedBg : 'transparent',
              },
            ]}>
            <Text style={styles.emojiText}>{emoji}</Text>
          </Pressable>
        ))}
      </ScrollView>

      <View
        style={[
          styles.categoryBar,
          {
            backgroundColor: palette.toolbarBg,
            borderTopColor: palette.border,
          },
        ]}>
        {EMOJI_CATEGORIES.map((cat) => {
          const isActive = cat.id === activeCategory.id;
          return (
            <Pressable
              key={cat.id}
              onPress={() => setActiveCatId(cat.id)}
              accessibilityLabel={cat.label}
              style={[
                styles.catTab,
                isActive && {
                  backgroundColor: palette.accentSoft,
                  borderColor: palette.accent,
                },
              ]}>
              <MaterialCommunityIcons
                name={cat.icon as keyof typeof MaterialCommunityIcons.glyphMap}
                size={18}
                color={isActive ? palette.accent : palette.textSecondary}
              />
            </Pressable>
          );
        })}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    width: '100%',
  },
  backspaceBtn: {
    paddingHorizontal: 10,
    paddingVertical: 5,
    borderRadius: 8,
  },
  grid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    paddingHorizontal: 8,
    paddingVertical: 8,
    justifyContent: 'space-between',
  },
  emojiCell: {
    width: '12.5%',
    aspectRatio: 1,
    alignItems: 'center',
    justifyContent: 'center',
    borderRadius: 8,
  },
  emojiText: {
    fontSize: 23,
  },
  categoryBar: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-around',
    paddingVertical: 6,
    paddingHorizontal: 8,
    borderTopWidth: StyleSheet.hairlineWidth,
  },
  catTab: {
    paddingHorizontal: 12,
    paddingVertical: 6,
    borderRadius: 8,
    borderWidth: 1,
    borderColor: 'transparent',
  },
});
