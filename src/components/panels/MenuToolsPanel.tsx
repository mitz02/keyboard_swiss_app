import { MaterialCommunityIcons } from '@expo/vector-icons';
import React from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';

import { PanelHeader } from '@/components/common/PanelHeader';
import { KeyboardPalette } from '@/constants/keyboardTheme';
import { ToolbarPanelId } from '@/types/keyboard';

interface MenuToolsPanelProps {
  palette: KeyboardPalette;
  panelHeight?: number;
  onSelectPanel: (panel: ToolbarPanelId) => void;
  onBackToKeyboard: () => void;
}

const TOOL_TILES: {
  id: Exclude<ToolbarPanelId, 'none' | 'menu'>;
  title: string;
  subtitle: string;
  icon: keyof typeof MaterialCommunityIcons.glyphMap;
}[] = [
  {
    id: 'chat',
    title: 'Chat',
    subtitle: 'Open customer chat',
    icon: 'chat-outline',
  },
  {
    id: 'ai',
    title: 'AI Assistant',
    subtitle: 'Rewrite & reply',
    icon: 'creation',
  },
  {
    id: 'catalogue',
    title: 'Product Catalogue',
    subtitle: '3-col Marketplace grid',
    icon: 'storefront-outline',
  },
  {
    id: 'stock',
    title: 'Stock Manager',
    subtitle: 'Quantities & low-stock alerts',
    icon: 'package-variant-closed',
  },
  {
    id: 'debt',
    title: 'Customer Debt',
    subtitle: 'Credit, balances & reminders',
    icon: 'account-cash-outline',
  },
  {
    id: 'receipt',
    title: 'Receipt Generator',
    subtitle: 'Custom logo & WhatsApp share',
    icon: 'receipt-text-outline',
  },
  {
    id: 'send_money',
    title: 'Send & Receive',
    subtitle: '4-Char ID, Bank, QR, Voice',
    icon: 'cash-fast',
  },
  {
    id: 'airtime',
    title: 'Airtime & Data',
    subtitle: 'MTN, Airtel, Glo, 9mobile',
    icon: 'cellphone-wireless',
  },
  {
    id: 'quick_replies',
    title: 'Quick Replies',
    subtitle: 'Instant vendor templates',
    icon: 'flash-outline',
  },
  {
    id: 'clipboard',
    title: 'Clipboard',
    subtitle: 'Saved links & bank info',
    icon: 'clipboard-text-outline',
  },
  {
    id: 'voice',
    title: 'Voice Input',
    subtitle: 'Simulated dictation',
    icon: 'microphone-outline',
  },
  {
    id: 'emoji',
    title: 'Emojis',
    subtitle: 'Expressive reactions',
    icon: 'emoticon-happy-outline',
  },
  {
    id: 'settings',
    title: 'Settings',
    subtitle: 'Theme, height & keys',
    icon: 'cog-outline',
  },
];

export function MenuToolsPanel({
  palette,
  panelHeight,
  onSelectPanel,
  onBackToKeyboard,
}: MenuToolsPanelProps) {
  return (
    <View
      style={[
        styles.container,
        panelHeight ? { height: panelHeight } : { flex: 1 },
        { backgroundColor: palette.keyboardBg },
      ]}>
      <PanelHeader
        title="Keyboard Tools"
        subtitle="Vendor & AI Suite"
        palette={palette}
        onBack={onBackToKeyboard}
      />

      <ScrollView
        contentContainerStyle={styles.grid}
        showsVerticalScrollIndicator={false}>
        {TOOL_TILES.map((tile) => (
          <Pressable
            key={tile.id}
            onPress={() => onSelectPanel(tile.id)}
            style={({ pressed }) => [
              styles.tile,
              {
                backgroundColor: pressed ? palette.keyPressedBg : palette.cardBg,
                borderColor: palette.border,
              },
            ]}>
            <View style={[styles.iconBox, { backgroundColor: palette.accentSoft }]}>
              <MaterialCommunityIcons
                name={tile.icon}
                size={20}
                color={palette.accent}
              />
            </View>
            <Text
              numberOfLines={1}
              style={[styles.tileTitle, { color: palette.textPrimary }]}>
              {tile.title}
            </Text>
            <Text
              numberOfLines={1}
              style={[styles.tileSub, { color: palette.textMuted }]}>
              {tile.subtitle}
            </Text>
          </Pressable>
        ))}
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    width: '100%',
  },
  grid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    padding: 10,
    gap: 8,
  },
  tile: {
    width: '48.5%',
    padding: 10,
    borderRadius: 10,
    borderWidth: 1,
    gap: 4,
  },
  iconBox: {
    width: 34,
    height: 34,
    borderRadius: 8,
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: 2,
  },
  tileTitle: {
    fontSize: 13,
    fontWeight: '700',
  },
  tileSub: {
    fontSize: 11,
  },
});
