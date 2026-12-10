import { MaterialCommunityIcons } from '@expo/vector-icons';
import React from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';

import { KeyboardPalette } from '@/constants/keyboardTheme';
import {
  PredictionCandidate,
  UndoAutocorrectState,
} from '@/services/prediction/types';

interface SuggestionRowProps {
  suggestions: PredictionCandidate[];
  undoAutocorrect?: UndoAutocorrectState | null;
  unknownWordToAdd?: string | null;
  sentenceCompletion?: string | null;
  onSelectSuggestion: (candidate: PredictionCandidate) => void;
  onUndoAutocorrect?: () => void;
  onAddUnknownWord?: (word: string) => void;
  onAcceptSentenceCompletion?: (sentence: string) => void;
  onMoreOptions: () => void;
  palette: KeyboardPalette;
}

export function SuggestionRow({
  suggestions,
  undoAutocorrect,
  unknownWordToAdd,
  sentenceCompletion,
  onSelectSuggestion,
  onUndoAutocorrect,
  onAddUnknownWord,
  onAcceptSentenceCompletion,
  onMoreOptions,
  palette,
}: SuggestionRowProps) {
  const isCyberRgb = palette.mode === 'cyber_rgb';
  const isNeonLove = palette.mode === 'neon_love';
  const isPinkGlass = palette.mode === 'pink_glass';
  const isBibleLightning = palette.mode === 'bible_lightning';

  return (
    <View
      style={[
        styles.container,
        {
          backgroundColor: isCyberRgb
            ? '#030305'
            : isNeonLove
              ? 'rgba(8, 4, 18, 0.56)'
              : isPinkGlass
                ? 'rgba(255, 238, 245, 0.68)'
                : isBibleLightning
                  ? 'rgba(4, 10, 26, 0.62)'
                  : palette.keyboardBg,
          borderBottomColor: isCyberRgb
            ? 'rgba(0, 240, 255, 0.22)'
            : isNeonLove
              ? 'rgba(192, 132, 252, 0.34)'
              : isPinkGlass
                ? 'rgba(255, 255, 255, 0.78)'
                : isBibleLightning
                  ? 'rgba(56, 189, 248, 0.36)'
                  : palette.border,
        },
      ]}>
      {undoAutocorrect && onUndoAutocorrect ? (
        <>
          <Pressable
            onPress={onUndoAutocorrect}
            style={({ pressed }) => [
              styles.utilityChip,
              {
                backgroundColor: pressed
                  ? palette.keyPressedBg
                  : palette.accentSoft,
                borderColor: palette.accent,
              },
            ]}>
            <Text
              numberOfLines={1}
              style={[styles.utilityChipText, { color: palette.accent }]}>
              ↩ {undoAutocorrect.originalWord}
            </Text>
          </Pressable>
          <View style={[styles.divider, { backgroundColor: palette.border }]} />
        </>
      ) : null}

      {suggestions.slice(0, 3).map((item, index) => {
        const isPrimaryCyber = isCyberRgb && (item.isAutocorrect || index === 0);
        return (
          <React.Fragment key={`${item.text}-${index}`}>
            <Pressable
              onPress={() => onSelectSuggestion(item)}
              style={({ pressed }) => [
                styles.chip,
                isPrimaryCyber && {
                  backgroundColor: 'rgba(0, 240, 255, 0.12)',
                  borderColor: item.isAutocorrect ? '#D946EF' : 'rgba(0, 240, 255, 0.45)',
                  borderWidth: 1,
                },
                !isCyberRgb &&
                  item.isAutocorrect && {
                    backgroundColor: palette.accentSoft,
                  },
                pressed && {
                  backgroundColor: isCyberRgb
                    ? 'rgba(217, 70, 239, 0.22)'
                    : palette.keyModifierBg,
                },
              ]}>
              <View style={styles.chipInner}>
                {isPrimaryCyber ? (
                  <MaterialCommunityIcons
                    name={item.isAutocorrect ? 'check-decagram' : 'lightning-bolt'}
                    size={12}
                    color={item.isAutocorrect ? '#D946EF' : '#00F0FF'}
                    style={styles.cyberIcon}
                  />
                ) : null}
                <Text
                  numberOfLines={1}
                  style={[
                    styles.chipText,
                    {
                      color: isCyberRgb
                        ? '#FFFFFF'
                        : item.isAutocorrect
                          ? palette.accent
                          : palette.textPrimary,
                      fontWeight:
                        item.isAutocorrect || index === 0 ? '700' : '500',
                    },
                  ]}>
                  {item.isAutocorrect && !isCyberRgb ? `✓ ${item.text}` : item.text}
                </Text>
              </View>
            </Pressable>
            {index < suggestions.slice(0, 3).length - 1 ? (
              <View style={[styles.divider, { backgroundColor: palette.border }]} />
            ) : null}
          </React.Fragment>
        );
      })}

      {unknownWordToAdd && onAddUnknownWord && !undoAutocorrect ? (
        <>
          <View style={[styles.divider, { backgroundColor: palette.border }]} />
          <Pressable
            onPress={() => onAddUnknownWord(unknownWordToAdd)}
            style={({ pressed }) => [
              styles.utilityChip,
              {
                backgroundColor: pressed
                  ? palette.keyPressedBg
                  : palette.accentSoft,
                borderColor: palette.accent,
              },
            ]}>
            <Text
              numberOfLines={1}
              style={[styles.utilityChipText, { color: palette.accent }]}>
              + &ldquo;{unknownWordToAdd}&rdquo;
            </Text>
          </Pressable>
        </>
      ) : sentenceCompletion &&
        onAcceptSentenceCompletion &&
        suggestions.length < 3 ? (
        <>
          <View style={[styles.divider, { backgroundColor: palette.border }]} />
          <Pressable
            onPress={() => onAcceptSentenceCompletion(sentenceCompletion)}
            style={styles.chip}>
            <Text
              numberOfLines={1}
              style={[styles.chipText, { color: palette.accent }]}>
              {sentenceCompletion}
            </Text>
          </Pressable>
        </>
      ) : null}

      <View style={[styles.divider, { backgroundColor: palette.border }]} />

      <Pressable
        onPress={onMoreOptions}
        accessibilityLabel="More writing and reply options"
        style={({ pressed }) => [
          styles.moreBtn,
          {
            backgroundColor: pressed ? palette.keyModifierBg : 'transparent',
          },
        ]}>
        <MaterialCommunityIcons
          name="dots-horizontal"
          size={18}
          color={isCyberRgb ? '#00F0FF' : palette.textSecondary}
        />
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flexDirection: 'row',
    alignItems: 'center',
    height: 36,
    paddingHorizontal: 6,
    borderBottomWidth: StyleSheet.hairlineWidth,
  },
  chip: {
    flex: 1,
    height: 28,
    borderRadius: 6,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 6,
  },
  chipInner: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
  },
  cyberIcon: {
    marginRight: 4,
  },
  chipText: {
    fontSize: 12.5,
  },
  utilityChip: {
    height: 26,
    borderRadius: 6,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 8,
    maxWidth: 96,
  },
  utilityChipText: {
    fontSize: 11.5,
    fontWeight: '700',
  },
  divider: {
    width: StyleSheet.hairlineWidth,
    height: 16,
  },
  moreBtn: {
    width: 32,
    height: 28,
    borderRadius: 6,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
