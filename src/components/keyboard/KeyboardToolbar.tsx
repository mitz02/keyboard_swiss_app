import { MaterialCommunityIcons } from '@expo/vector-icons';
import React from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';

import { KeyboardPalette } from '@/constants/keyboardTheme';
import { ToolbarPanelId } from '@/types/keyboard';

interface ToolbarItem {
  id: Exclude<ToolbarPanelId, 'none'>;
  label: string;
  icon: keyof typeof MaterialCommunityIcons.glyphMap;
  highlight?: boolean;
}

const TOOLBAR_ITEMS: ToolbarItem[] = [
  { id: 'menu', label: 'Tools', icon: 'apps' },
  { id: 'chat', label: 'Chat', icon: 'chat-outline' },
  { id: 'ai', label: 'AI', icon: 'creation', highlight: true },
  { id: 'catalogue', label: 'Catalogue', icon: 'storefront-outline' },
  { id: 'stock', label: 'Stock', icon: 'package-variant-closed' },
  { id: 'debt', label: 'Debt', icon: 'account-cash-outline' },
  { id: 'receipt', label: 'Receipt', icon: 'receipt-text-outline' },
  { id: 'send_money', label: 'Pay', icon: 'cash-fast' },
  { id: 'wallet', label: 'Wallet', icon: 'wallet-outline' },
  { id: 'airtime', label: 'Airtime', icon: 'cellphone-wireless' },
  { id: 'quick_replies', label: 'Replies', icon: 'flash-outline' },
  { id: 'voice', label: 'Voice', icon: 'microphone-outline' },
  { id: 'clipboard', label: 'Clipboard', icon: 'clipboard-text-outline' },
  { id: 'emoji', label: 'Emoji', icon: 'emoticon-happy-outline' },
  { id: 'settings', label: 'Settings', icon: 'cog-outline' },
];

interface KeyboardToolbarProps {
  activePanel: ToolbarPanelId;
  onSelectPanel: (panel: ToolbarPanelId) => void;
  palette: KeyboardPalette;
}

export function KeyboardToolbar({
  activePanel,
  onSelectPanel,
  palette,
}: KeyboardToolbarProps) {
  return (
    <View
      style={[
        styles.container,
        {
          backgroundColor: palette.toolbarBg,
          borderTopColor: palette.border,
          borderBottomColor: palette.border,
        },
      ]}>
      <ScrollView
        horizontal
        showsHorizontalScrollIndicator={false}
        contentContainerStyle={styles.scrollContent}>
        {TOOLBAR_ITEMS.map((item) => {
          const isActive = activePanel === item.id;
          return (
            <Pressable
              key={item.id}
              onPress={() => onSelectPanel(isActive ? 'none' : item.id)}
              accessibilityLabel={item.label}
              style={({ pressed }) => [
                styles.item,
                {
                  backgroundColor: isActive
                    ? palette.accentSoft
                    : pressed
                      ? palette.keyModifierBg
                      : 'transparent',
                  borderColor: isActive ? palette.accent : 'transparent',
                },
              ]}>
              <MaterialCommunityIcons
                name={item.icon}
                size={18}
                color={
                  isActive || item.highlight
                    ? palette.accent
                    : palette.textSecondary
                }
              />
              <Text
                style={[
                  styles.label,
                  {
                    color: isActive
                      ? palette.accent
                      : item.highlight
                        ? palette.textPrimary
                        : palette.textSecondary,
                  },
                ]}>
                {item.label}
              </Text>
            </Pressable>
          );
        })}
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    borderTopWidth: StyleSheet.hairlineWidth,
    borderBottomWidth: StyleSheet.hairlineWidth,
    paddingVertical: 5,
  },
  scrollContent: {
    paddingHorizontal: 8,
    alignItems: 'center',
    gap: 4,
  },
  item: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 8,
    borderWidth: 1,
    gap: 5,
  },
  label: {
    fontSize: 12,
    fontWeight: '600',
  },
});
