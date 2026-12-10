import { MaterialCommunityIcons } from '@expo/vector-icons';
import React, { useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';

import { PanelHeader } from '@/components/common/PanelHeader';
import { KeyboardPalette } from '@/constants/keyboardTheme';
import { AI_ACTIONS, runAIAction } from '@/services/aiService';
import { AIActionType, AIResult } from '@/types/keyboard';

interface AIAssistantPanelProps {
  palette: KeyboardPalette;
  panelHeight?: number;
  currentText: string;
  lastCustomerMessage?: string;
  onInsertText: (text: string, replaceAll?: boolean) => void;
  onCopyText: (text: string) => void;
  onBackToKeyboard: () => void;
}

export function AIAssistantPanel({
  palette,
  panelHeight,
  currentText,
  lastCustomerMessage,
  onInsertText,
  onCopyText,
  onBackToKeyboard,
}: AIAssistantPanelProps) {
  const [loadingAction, setLoadingAction] = useState<AIActionType | null>(null);
  const [result, setResult] = useState<AIResult | null>(null);
  const [copiedFlag, setCopiedFlag] = useState(false);

  const handleSelectAction = async (action: AIActionType) => {
    setLoadingAction(action);
    setCopiedFlag(false);
    try {
      const res = await runAIAction(action, currentText, lastCustomerMessage);
      setResult(res);
    } finally {
      setLoadingAction(null);
    }
  };

  const handleCopy = () => {
    if (!result) return;
    onCopyText(result.generatedText);
    setCopiedFlag(true);
  };

  return (
    <View
      style={[
        styles.container,
        panelHeight ? { height: panelHeight } : { flex: 1 },
        { backgroundColor: palette.keyboardBg },
      ]}>
      <PanelHeader
        title="AI Writing Assistant"
        subtitle="Mock AI • Ready for API"
        palette={palette}
        onBack={onBackToKeyboard}
      />

      {result ? (
        <ScrollView
          contentContainerStyle={styles.resultContainer}
          showsVerticalScrollIndicator={false}>
          <View
            style={[
              styles.resultCard,
              { backgroundColor: palette.cardBg, borderColor: palette.accent },
            ]}>
            <View style={styles.resultTop}>
              <View style={styles.badgeRow}>
                <MaterialCommunityIcons
                  name="creation"
                  size={14}
                  color={palette.accent}
                />
                <Text style={[styles.badgeLabel, { color: palette.accent }]}>
                  {AI_ACTIONS.find((a) => a.id === result.action)?.label ?? 'AI Result'}
                </Text>
              </View>
              <Pressable
                onPress={() => setResult(null)}
                hitSlop={8}
                accessibilityLabel="Dismiss AI result">
                <MaterialCommunityIcons
                  name="close"
                  size={18}
                  color={palette.textMuted}
                />
              </Pressable>
            </View>

            <Text style={[styles.resultText, { color: palette.textPrimary }]}>
              {result.generatedText}
            </Text>

            {result.note ? (
              <Text style={[styles.noteText, { color: palette.textMuted }]}>
                {result.note}
              </Text>
            ) : null}

            <View style={styles.actionRow}>
              <Pressable
                onPress={() => {
                  onInsertText(result.generatedText, true);
                  setResult(null);
                }}
                style={({ pressed }) => [
                  styles.primaryBtn,
                  {
                    backgroundColor: pressed
                      ? palette.accentPressed
                      : palette.accent,
                  },
                ]}>
                <Text style={[styles.primaryBtnText, { color: palette.accentText }]}>
                  Replace Input
                </Text>
              </Pressable>

              <Pressable
                onPress={() => {
                  onInsertText(result.generatedText, false);
                  setResult(null);
                }}
                style={({ pressed }) => [
                  styles.secondaryBtn,
                  {
                    backgroundColor: pressed
                      ? palette.keyPressedBg
                      : palette.keyModifierBg,
                    borderColor: palette.border,
                  },
                ]}>
                <Text style={[styles.secondaryBtnText, { color: palette.textPrimary }]}>
                  Append
                </Text>
              </Pressable>

              <Pressable
                onPress={handleCopy}
                style={({ pressed }) => [
                  styles.secondaryBtn,
                  {
                    backgroundColor: pressed
                      ? palette.keyPressedBg
                      : palette.keyModifierBg,
                    borderColor: palette.border,
                  },
                ]}>
                <Text style={[styles.secondaryBtnText, { color: palette.textPrimary }]}>
                  {copiedFlag ? 'Copied!' : 'Copy'}
                </Text>
              </Pressable>
            </View>
          </View>
        </ScrollView>
      ) : (
        <ScrollView
          contentContainerStyle={styles.actionsContent}
          showsVerticalScrollIndicator={false}>
          <View
            style={[
              styles.contextBox,
              { backgroundColor: palette.inputBg, borderColor: palette.border },
            ]}>
            <Text style={[styles.contextLabel, { color: palette.textMuted }]}>
              {currentText.trim()
                ? 'Active draft:'
                : 'Empty draft — AI will use a smart vendor template:'}
            </Text>
            <Text
              numberOfLines={2}
              style={[styles.contextPreview, { color: palette.textSecondary }]}>
              {currentText.trim() || 'Tap any AI action below to generate a message.'}
            </Text>
          </View>

          {loadingAction ? (
            <View style={styles.loadingBox}>
              <ActivityIndicator color={palette.accent} />
              <Text style={[styles.loadingText, { color: palette.textSecondary }]}>
                Generating suggestion...
              </Text>
            </View>
          ) : (
            <View style={styles.grid}>
              {AI_ACTIONS.map((action) => (
                <Pressable
                  key={action.id}
                  onPress={() => handleSelectAction(action.id)}
                  style={({ pressed }) => [
                    styles.actionCard,
                    {
                      backgroundColor: pressed
                        ? palette.keyPressedBg
                        : palette.cardBg,
                      borderColor: palette.border,
                    },
                  ]}>
                  <View
                    style={[
                      styles.actionIcon,
                      { backgroundColor: palette.accentSoft },
                    ]}>
                    <MaterialCommunityIcons
                      name={action.icon as keyof typeof MaterialCommunityIcons.glyphMap}
                      size={17}
                      color={palette.accent}
                    />
                  </View>
                  <View style={styles.actionText}>
                    <Text
                      numberOfLines={1}
                      style={[styles.actionLabel, { color: palette.textPrimary }]}>
                      {action.label}
                    </Text>
                    <Text
                      numberOfLines={1}
                      style={[styles.actionDesc, { color: palette.textMuted }]}>
                      {action.description}
                    </Text>
                  </View>
                </Pressable>
              ))}
            </View>
          )}
        </ScrollView>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    width: '100%',
  },
  actionsContent: {
    padding: 10,
    gap: 8,
  },
  contextBox: {
    paddingHorizontal: 10,
    paddingVertical: 7,
    borderRadius: 9,
    borderWidth: 1,
    gap: 2,
  },
  contextLabel: {
    fontSize: 10.5,
    fontWeight: '600',
  },
  contextPreview: {
    fontSize: 12,
  },
  loadingBox: {
    paddingVertical: 32,
    alignItems: 'center',
    gap: 10,
  },
  loadingText: {
    fontSize: 12.5,
    fontWeight: '500',
  },
  grid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 7,
  },
  actionCard: {
    width: '48.8%',
    flexDirection: 'row',
    alignItems: 'center',
    padding: 8,
    borderRadius: 10,
    borderWidth: 1,
    gap: 8,
  },
  actionIcon: {
    width: 30,
    height: 30,
    borderRadius: 8,
    alignItems: 'center',
    justifyContent: 'center',
  },
  actionText: {
    flex: 1,
    gap: 1,
  },
  actionLabel: {
    fontSize: 12,
    fontWeight: '700',
  },
  actionDesc: {
    fontSize: 10,
  },
  resultContainer: {
    padding: 10,
  },
  resultCard: {
    borderRadius: 12,
    borderWidth: 1,
    padding: 12,
    gap: 10,
  },
  resultTop: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  badgeRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
  },
  badgeLabel: {
    fontSize: 12,
    fontWeight: '700',
  },
  resultText: {
    fontSize: 13.5,
    lineHeight: 19,
  },
  noteText: {
    fontSize: 10.5,
  },
  actionRow: {
    flexDirection: 'row',
    gap: 8,
    marginTop: 2,
  },
  primaryBtn: {
    flex: 1.4,
    paddingVertical: 9,
    borderRadius: 8,
    alignItems: 'center',
  },
  primaryBtnText: {
    fontSize: 12.5,
    fontWeight: '700',
  },
  secondaryBtn: {
    flex: 1,
    paddingVertical: 9,
    borderRadius: 8,
    borderWidth: 1,
    alignItems: 'center',
  },
  secondaryBtnText: {
    fontSize: 12.5,
    fontWeight: '600',
  },
});
