import { MaterialCommunityIcons } from '@expo/vector-icons';
import React, { useEffect } from 'react';
import { Modal, Pressable, StyleSheet, Text, View } from 'react-native';
import * as Speech from 'expo-speech';

import type { KeyboardPalette } from '@/constants/keyboardTheme';
import type { IncomingPayment } from '@/hooks/useIncomingPayments';

const VISIBLE_MS = 4000;

async function announceVoice(amountNaira: number) {
  try {
    const text = `${amountNaira.toLocaleString('en-NG')} naira received`;
    const voices = await Speech.getAvailableVoicesAsync();
    const voice =
      voices.find((v) => v.language === 'en-NG') ??
      voices.find((v) => v.language.startsWith('en-GB')) ??
      voices.find((v) => v.language.startsWith('en')) ??
      null;
    Speech.stop();
    Speech.speak(text, {
      language: voice?.language ?? 'en-NG',
      rate: 0.95,
    });
  } catch {
    // TTS unavailable — popup still shows.
  }
}

interface PaymentToastProps {
  payment: IncomingPayment | null;
  palette: KeyboardPalette;
  onDismiss: () => void;
  onOpenWallet: () => void;
}

/**
 * Transient "money received" banner. Rendered as its own transparent Modal so
 * it floats above everything — including the full-screen panel modals.
 * Auto-dismisses after a few seconds; tap opens the wallet.
 */
export function PaymentToast({
  payment,
  palette,
  onDismiss,
  onOpenWallet,
}: PaymentToastProps) {
  useEffect(() => {
    if (!payment) return;
    void announceVoice(payment.amountNaira);
    const timer = setTimeout(onDismiss, VISIBLE_MS);
    return () => clearTimeout(timer);
  }, [payment, onDismiss]);

  const amount = `+₦${payment ? payment.amountNaira.toLocaleString('en-NG') : ''}`;

  return (
    <Modal
      visible={payment !== null}
      transparent
      animationType="fade"
      onRequestClose={onDismiss}
      statusBarTranslucent>
      <Pressable style={styles.backdrop} onPress={onDismiss}>
        <Pressable
          onPress={onOpenWallet}
          style={[
            styles.card,
            { backgroundColor: palette.cardBg, borderColor: palette.accent },
          ]}>
          <View style={[styles.iconWrap, { backgroundColor: '#16A34A22' }]}>
            <MaterialCommunityIcons
              name="cash-check"
              size={22}
              color="#22C55E"
            />
          </View>
          <View style={styles.textWrap}>
            <Text style={[styles.amount, { color: '#22C55E' }]}>{amount}</Text>
            <Text numberOfLines={1} style={[styles.sub, { color: palette.textSecondary }]}>
              {payment?.sender ? `from ${payment.sender}` : 'Payment received'}
            </Text>
          </View>
          <Text style={[styles.hint, { color: palette.textMuted }]}>View</Text>
        </Pressable>
      </Pressable>
    </Modal>
  );
}

const styles = StyleSheet.create({
  backdrop: {
    flex: 1,
    justifyContent: 'flex-start',
    paddingTop: 64,
    paddingHorizontal: 14,
  },
  card: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    paddingHorizontal: 14,
    paddingVertical: 12,
    borderRadius: 16,
    borderWidth: 1,
    shadowColor: '#000',
    shadowOpacity: 0.25,
    shadowRadius: 12,
    shadowOffset: { width: 0, height: 6 },
    elevation: 8,
  },
  iconWrap: {
    width: 38,
    height: 38,
    borderRadius: 19,
    alignItems: 'center',
    justifyContent: 'center',
  },
  textWrap: {
    flex: 1,
  },
  amount: {
    fontSize: 16,
    fontWeight: '800',
  },
  sub: {
    fontSize: 12,
    marginTop: 2,
  },
  hint: {
    fontSize: 11,
    fontWeight: '600',
  },
});
