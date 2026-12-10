import { MaterialCommunityIcons } from '@expo/vector-icons';
import React from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';

import { PanelHeader } from '@/components/common/PanelHeader';
import { KeyboardPalette } from '@/constants/keyboardTheme';
import { ClipboardEntry } from '@/types/keyboard';

interface ClipboardPanelProps {
  palette: KeyboardPalette;
  panelHeight?: number;
  entries: ClipboardEntry[];
  currentText: string;
  onInsertEntry: (text: string) => void;
  onDeleteEntry: (id: string) => void;
  onSaveCurrentInput: () => void;
  onBackToKeyboard: () => void;
}

export function ClipboardPanel({
  palette,
  panelHeight,
  entries,
  currentText,
  onInsertEntry,
  onDeleteEntry,
  onSaveCurrentInput,
  onBackToKeyboard,
}: ClipboardPanelProps) {
  return (
    <View
      style={[
        styles.container,
        panelHeight ? { height: panelHeight } : { flex: 1 },
        { backgroundColor: palette.keyboardBg },
      ]}>
      <PanelHeader
        title="Clipboard"
        subtitle={`${entries.length} saved`}
        palette={palette}
        onBack={onBackToKeyboard}
        rightAction={
          currentText.trim() ? (
            <Pressable
              onPress={onSaveCurrentInput}
              style={({ pressed }) => [
                styles.saveBtn,
                {
                  backgroundColor: pressed
                    ? palette.accentPressed
                    : palette.accentSoft,
                },
              ]}>
              <Text style={[styles.saveBtnText, { color: palette.accent }]}>
                + Save
              </Text>
            </Pressable>
          ) : null
        }
      />

      <ScrollView
        contentContainerStyle={styles.list}
        showsVerticalScrollIndicator={false}>
        {entries.length === 0 ? (
          <View style={styles.emptyBox}>
            <MaterialCommunityIcons
              name="clipboard-outline"
              size={28}
              color={palette.textMuted}
            />
            <Text style={[styles.emptyText, { color: palette.textMuted }]}>
              Clipboard is empty.
            </Text>
          </View>
        ) : (
          entries.map((entry) => (
            <View
              key={entry.id}
              style={[
                styles.card,
                { backgroundColor: palette.cardBg, borderColor: palette.border },
              ]}>
              <Pressable
                onPress={() => onInsertEntry(entry.content)}
                style={styles.contentArea}>
                <View style={styles.metaRow}>
                  <MaterialCommunityIcons
                    name={entry.type === 'link' ? 'link-variant' : 'text-short'}
                    size={13}
                    color={entry.type === 'link' ? palette.accent : palette.textMuted}
                  />
                  <Text style={[styles.metaText, { color: palette.textMuted }]}>
                    {entry.type === 'link' ? 'Link' : 'Text'} • {entry.createdAt}
                  </Text>
                </View>
                <Text
                  numberOfLines={2}
                  style={[
                    styles.entryText,
                    {
                      color:
                        entry.type === 'link'
                          ? palette.accent
                          : palette.textPrimary,
                    },
                  ]}>
                  {entry.content}
                </Text>
              </Pressable>

              <View style={styles.actions}>
                <Pressable
                  onPress={() => onInsertEntry(entry.content)}
                  accessibilityLabel="Insert clipboard entry"
                  style={({ pressed }) => [
                    styles.iconBtn,
                    {
                      backgroundColor: pressed
                        ? palette.accentPressed
                        : palette.accentSoft,
                    },
                  ]}>
                  <MaterialCommunityIcons
                    name="content-paste"
                    size={16}
                    color={palette.accent}
                  />
                </Pressable>

                <Pressable
                  onPress={() => onDeleteEntry(entry.id)}
                  accessibilityLabel="Delete clipboard entry"
                  style={({ pressed }) => [
                    styles.iconBtn,
                    {
                      backgroundColor: pressed
                        ? palette.keyPressedBg
                        : palette.keyModifierBg,
                    },
                  ]}>
                  <MaterialCommunityIcons
                    name="trash-can-outline"
                    size={16}
                    color={palette.danger}
                  />
                </Pressable>
              </View>
            </View>
          ))
        )}
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    width: '100%',
  },
  saveBtn: {
    paddingHorizontal: 9,
    paddingVertical: 5,
    borderRadius: 7,
  },
  saveBtnText: {
    fontSize: 12,
    fontWeight: '700',
  },
  list: {
    padding: 10,
    gap: 8,
  },
  emptyBox: {
    alignItems: 'center',
    justifyContent: 'center',
    paddingVertical: 48,
    gap: 8,
  },
  emptyText: {
    fontSize: 13,
  },
  card: {
    flexDirection: 'row',
    alignItems: 'center',
    padding: 10,
    borderRadius: 10,
    borderWidth: 1,
    gap: 10,
  },
  contentArea: {
    flex: 1,
    gap: 4,
  },
  metaRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
  },
  metaText: {
    fontSize: 10.5,
    fontWeight: '500',
  },
  entryText: {
    fontSize: 12.5,
    lineHeight: 17,
  },
  actions: {
    flexDirection: 'row',
    gap: 6,
  },
  iconBtn: {
    width: 32,
    height: 32,
    borderRadius: 8,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
