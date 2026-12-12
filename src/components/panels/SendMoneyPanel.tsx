import { MaterialCommunityIcons } from '@expo/vector-icons';
import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Animated,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';

import { PanelHeader } from '@/components/common/PanelHeader';
import { KeyboardPalette } from '@/constants/keyboardTheme';
import {
  ApiError,
  createTransfer,
  getBalance,
  lookupAccount,
} from '@/services/paymentsApi';
import {
  buildQrMatrix,
  formatPaymentReceipt,
  formatVoicePaymentReceipt,
  NIGERIAN_BANKS,
  parseVoicePaymentCommand,
  QUICK_SEND_AMOUNTS,
  VoicePaymentTransfer,
} from '@/services/paymentService';

export type PayMode = 'choose' | 'voice' | 'qr' | 'bank' | 'snap' | 'paste';

interface SendMoneyPanelProps {
  palette: KeyboardPalette;
  mode?: PayMode;
  onModeChange?: (mode: PayMode) => void;
  panelHeight?: number;
  onInsertToChat: (text: string) => void;
  onBackToKeyboard: () => void;
}

type QrTab = 'scan' | 'create';

const OPAY_GREEN = '#00B875';
const OPAY_GREEN_SOFT = 'rgba(0, 184, 117, 0.14)';

const MODES: {
  id: Exclude<PayMode, 'choose'>;
  label: string;
  shortLabel: string;
  icon: keyof typeof MaterialCommunityIcons.glyphMap;
}[] = [
  { id: 'voice', label: 'Voice', shortLabel: 'Voice', icon: 'microphone' },
  { id: 'qr', label: 'Scan', shortLabel: 'Scan', icon: 'qrcode' },
  { id: 'snap', label: 'Snap', shortLabel: 'Snap', icon: 'camera' },
  { id: 'paste', label: 'Paste', shortLabel: 'Paste', icon: 'content-paste' },
  { id: 'bank', label: 'Manual', shortLabel: 'Manual', icon: 'bank-transfer' },
];

// Sub-panel shown when the Pay panel is opened: pick how to pay.
const PAY_METHODS = [
  { id: 'voice', label: 'Voice Pay', hint: 'Speak', icon: 'microphone' },
  { id: 'qr', label: 'Scan to Pay', hint: 'Scan', icon: 'qrcode' },
  { id: 'snap', label: 'Snap to Pay', hint: 'Photograph', icon: 'camera' },
  {
    id: 'paste',
    label: 'Paste to Pay',
    hint: 'Copy and paste',
    icon: 'content-paste',
  },
  {
    id: 'bank',
    label: 'Manual Pay',
    hint: 'Enter details',
    icon: 'card-account-details-outline',
  },
] as const;

const VOICE_COMMAND_SAMPLES = [
  'Send 500k to Mum',
  'Send 40k to Mum and 10k to Dad',
  'Pay ₦15,000 to Amina Bello',
  'Transfer 25k to Zara and 8k to KoraGlow Store',
];

const RECENT_BENEFICIARIES = [
  { name: 'Mum', bankId: 'opay', accountNumber: '8034567890' },
  { name: 'Amina Bello', bankId: 'gtb', accountNumber: '0123456789' },
  { name: 'Chidi Okafor', bankId: 'access', accountNumber: '0987654321' },
];

// Sample payload used by the simulated "Paste from Clipboard" button.
const SIMULATED_CLIPBOARD_PAYMENT =
  'Pay ₦12,500 to Amina Bello · GTBank · 0123456789';

function parsePastedPayment(raw: string): {
  recipient: string | null;
  amount: number;
} {
  const text = raw.trim();
  if (!text) return { recipient: null, amount: 0 };

  const amountMatch = text.match(
    /₦\s*([\d,]+(?:\.\d+)?)|(\d+(?:\.\d+)?)\s*([kKmM])?/,
  );
  let amount = 0;
  if (amountMatch) {
    const num = parseFloat((amountMatch[1] ?? amountMatch[2]).replace(/,/g, ''));
    const suffix = (amountMatch[3] ?? '').toLowerCase();
    amount = Math.round(
      num * (suffix === 'k' ? 1000 : suffix === 'm' ? 1_000_000 : 1),
    );
  }

  const toMatch = text.match(/\bto\b\s+([^·,\n]+)/i);
  const recipient = toMatch ? toMatch[1].trim() : null;

  return { recipient, amount };
}

export function SendMoneyPanel({
  palette,
  mode: controlledMode,
  onModeChange,
  panelHeight,
  onInsertToChat,
  onBackToKeyboard,
}: SendMoneyPanelProps) {
  const [internalMode, setInternalMode] = useState<PayMode>('choose');
  const mode = controlledMode ?? internalMode;

  const setMode = (next: PayMode) => {
    setScannedTarget(null);
    setSnapResult(null);
    setPasteText('');
    if (onModeChange) {
      onModeChange(next);
    } else {
      setInternalMode(next);
    }
  };

  const [qrTab, setQrTab] = useState<QrTab>('scan');
  const [amountText, setAmountText] = useState('10000');
  const [note, setNote] = useState('');

  // Bank transfer state (OPay-style)
  const [accountNumber, setAccountNumber] = useState('');
  const [selectedBankId, setSelectedBankId] = useState('opay');

  // Real payments state
  const [walletBalance, setWalletBalance] = useState<number | null>(null);
  const [lookupName, setLookupName] = useState<string | null>(null);
  const [lookupError, setLookupError] = useState<string | null>(null);
  const [sending, setSending] = useState(false);
  const [sendError, setSendError] = useState<string | null>(null);

  // Voice pay state
  const [voiceActive, setVoiceActive] = useState(false);
  const [voiceSeconds, setVoiceSeconds] = useState(0);
  const [voiceSampleIdx, setVoiceSampleIdx] = useState(0);
  const [voiceTranscript, setVoiceTranscript] = useState<string | null>(null);
  const [voiceTransfers, setVoiceTransfers] = useState<VoicePaymentTransfer[]>(
    [],
  );
  const [micPulse] = useState(() => new Animated.Value(1));
  const voiceTimerRef = useRef<ReturnType<typeof setInterval> | null>(null);

  // Scan QR state
  const [scannedTarget, setScannedTarget] = useState<{
    name: string;
    koraId: string;
    amount: number;
  } | null>(null);
  const [scanLaser] = useState(() => new Animated.Value(0));

  // Snap to Pay (photograph) state
  const [snapResult, setSnapResult] = useState<{
    name: string;
    koraId: string;
    amount: number;
  } | null>(null);

  // Paste to Pay state
  const [pasteText, setPasteText] = useState('');

  // Receipt state
  const [receiptText, setReceiptText] = useState<string | null>(null);

  useEffect(() => {
    if (mode !== 'voice' || !voiceActive) {
      micPulse.setValue(1);
      return;
    }
    const loop = Animated.loop(
      Animated.sequence([
        Animated.timing(micPulse, {
          toValue: 1.24,
          duration: 650,
          useNativeDriver: true,
        }),
        Animated.timing(micPulse, {
          toValue: 1,
          duration: 650,
          useNativeDriver: true,
        }),
      ]),
    );
    loop.start();
    return () => loop.stop();
  }, [mode, voiceActive, micPulse]);

  useEffect(() => {
    if (!voiceActive) {
      if (voiceTimerRef.current) {
        clearInterval(voiceTimerRef.current);
        voiceTimerRef.current = null;
      }
      return;
    }

    const sample = VOICE_COMMAND_SAMPLES[voiceSampleIdx];
    const words = sample.split(' ');
    let wordCount = 0;

    voiceTimerRef.current = setInterval(() => {
      setVoiceSeconds((prev) => prev + 1);
      wordCount = Math.min(words.length, wordCount + 2);
      const partial = words.slice(0, wordCount).join(' ');
      setVoiceTranscript(partial);

      if (wordCount >= words.length) {
        if (voiceTimerRef.current) {
          clearInterval(voiceTimerRef.current);
          voiceTimerRef.current = null;
        }
        setVoiceActive(false);
        setVoiceTransfers(parseVoicePaymentCommand(sample));
      }
    }, 450);

    return () => {
      if (voiceTimerRef.current) {
        clearInterval(voiceTimerRef.current);
        voiceTimerRef.current = null;
      }
    };
  }, [voiceActive, voiceSampleIdx]);

  useEffect(() => {
    if (mode !== 'qr' || qrTab !== 'scan' || scannedTarget) {
      scanLaser.setValue(0);
      return;
    }
    const loop = Animated.loop(
      Animated.sequence([
        Animated.timing(scanLaser, {
          toValue: 1,
          duration: 1400,
          useNativeDriver: true,
        }),
        Animated.timing(scanLaser, {
          toValue: 0,
          duration: 1400,
          useNativeDriver: true,
        }),
      ]),
    );
    loop.start();
    return () => loop.stop();
  }, [mode, qrTab, scannedTarget, scanLaser]);

  const parsedAmount = useMemo(() => {
    const num = parseInt(amountText.replace(/[^0-9]/g, ''), 10);
    return Number.isNaN(num) ? 0 : num;
  }, [amountText]);

  const selectedBank =
    NIGERIAN_BANKS.find((b) => b.id === selectedBankId) ?? NIGERIAN_BANKS[0];

  const resolvedBankName = lookupName;

  useEffect(() => {
    void getBalance()
      .then((b) => setWalletBalance(b.balanceNaira))
      .catch(() => {});
  }, []);

  useEffect(() => {
    const digits = accountNumber.replace(/\D/g, '');
    const isValid = digits.length === 10;
    let cancelled = false;
    const timer = setTimeout(() => {
      if (cancelled) return;
      if (!isValid) {
        setLookupName(null);
        setLookupError(null);
        return;
      }
      setLookupError(null);
      lookupAccount(selectedBank.code, digits)
        .then((res) => {
          if (cancelled) return;
          const name = res.account?.account_name;
          if (name) {
            setLookupName(name);
          } else {
            setLookupName(null);
            setLookupError('Account not found');
          }
        })
        .catch((e) => {
          if (cancelled) return;
          setLookupName(null);
          setLookupError(e instanceof ApiError ? e.message : 'Account lookup failed');
        });
    }, isValid ? 500 : 0);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [accountNumber, selectedBank.code]);

  const qrMatrix = useMemo(
    () => buildQrMatrix(`KORA:KR7X:${parsedAmount}:${note}`),
    [parsedAmount, note],
  );

  const voiceTotal = useMemo(
    () => voiceTransfers.reduce((sum, t) => sum + t.amount, 0),
    [voiceTransfers],
  );

  const startVoiceRecording = (nextSample = false) => {
    if (nextSample) {
      setVoiceSampleIdx((prev) => (prev + 1) % VOICE_COMMAND_SAMPLES.length);
    }
    setVoiceSeconds(0);
    setVoiceTranscript('');
    setVoiceTransfers([]);
    setVoiceActive(true);
  };

  const handleToggleVoiceMic = () => {
    if (voiceActive) {
      // Stop early and parse whatever was captured (or full sample if empty)
      const sample = VOICE_COMMAND_SAMPLES[voiceSampleIdx];
      const textToUse =
        voiceTranscript && voiceTranscript.trim().length > 0
          ? voiceTranscript
          : sample;
      setVoiceActive(false);
      setVoiceTranscript(textToUse);
      setVoiceTransfers(parseVoicePaymentCommand(textToUse));
      return;
    }

    startVoiceRecording(Boolean(voiceTranscript));
  };

  const handleSendVoicePayment = () => {
    if (voiceTransfers.length === 0) return;
    setReceiptText(formatVoicePaymentReceipt(voiceTransfers));
  };

  const triggerPayment = (
    recipient: string,
    methodLabel: string,
    amt: number,
  ) => {
    if (amt <= 0) return;
    setReceiptText(
      formatPaymentReceipt({
        recipient,
        methodLabel,
        amountNaira: amt,
        note: note.trim() || undefined,
      }),
    );
  };

  const handleBankTransfer = async () => {
    if (!resolvedBankName || parsedAmount <= 0 || sending) return;
    setSending(true);
    setSendError(null);
    try {
      const result = await createTransfer({
        amountNaira: parsedAmount,
        bankCode: selectedBank.code,
        accountNumber,
        accountName: resolvedBankName,
        remark: note.trim() || undefined,
      });
      if (typeof result.balanceNaira === 'number') {
        setWalletBalance(result.balanceNaira);
      }
      const status = result.transfer.status;
      const statusLine =
        status === 'success'
          ? 'Transfer Successful'
          : status === 'pending'
            ? 'Transfer Pending Confirmation'
            : `Transfer ${status}`;
      setReceiptText(
        [
          `Status: ${statusLine}`,
          `To: ${resolvedBankName}`,
          `Bank: ${selectedBank.name} • ${accountNumber}`,
          `Amount: ₦${parsedAmount.toLocaleString('en-NG')}`,
          `Ref: ${result.transfer.transactionReference}`,
          typeof result.balanceNaira === 'number'
            ? `Wallet balance: ₦${result.balanceNaira.toLocaleString('en-NG')}`
            : null,
        ]
          .filter(Boolean)
          .join('\n'),
      );
    } catch (e) {
      setSendError(
        e instanceof ApiError || e instanceof Error
          ? e.message
          : 'Transfer failed',
      );
    } finally {
      setSending(false);
    }
  };

  const containerStyle = panelHeight
    ? { height: panelHeight }
    : { flex: 1 as const };

  // Receipt screen (compact & scrollable when in keyboard-height Voice mode)
  if (receiptText) {
    const isCompact = Boolean(panelHeight);
    return (
      <View
        style={[
          styles.container,
          containerStyle,
          { backgroundColor: isCompact ? palette.keyboardBg : palette.screenBg },
        ]}>
        {isCompact ? (
          <View
            style={[
              styles.voiceHeader,
              {
                backgroundColor: palette.toolbarBg,
                borderBottomColor: palette.border,
              },
            ]}>
            <View style={styles.voiceHeaderLeft}>
              <MaterialCommunityIcons
                name="check-decagram"
                size={18}
                color={OPAY_GREEN}
              />
              <Text
                style={[styles.voiceHeaderTitle, { color: palette.textPrimary }]}>
                Payment Sent
              </Text>
            </View>
            <Pressable
              onPress={() => {
                setReceiptText(null);
                onBackToKeyboard();
              }}
              hitSlop={8}
              style={({ pressed }) => [
                styles.closeBtn,
                {
                  backgroundColor: pressed
                    ? palette.keyPressedBg
                    : palette.keyModifierBg,
                },
              ]}>
              <MaterialCommunityIcons
                name="close"
                size={18}
                color={palette.textPrimary}
              />
            </Pressable>
          </View>
        ) : (
          <PanelHeader
            title="Payment Complete"
            subtitle="Transaction Receipt"
            palette={palette}
            onBack={() => setReceiptText(null)}
          />
        )}

        <ScrollView
          contentContainerStyle={[
            styles.receiptContainer,
            isCompact && styles.receiptContainerCompact,
          ]}
          showsVerticalScrollIndicator={false}>
          <View
            style={[
              styles.receiptCard,
              isCompact && styles.receiptCardCompact,
              { backgroundColor: palette.cardBg, borderColor: OPAY_GREEN },
            ]}>
            <View
              style={[
                styles.successCircle,
                isCompact && styles.successCircleCompact,
                { backgroundColor: OPAY_GREEN_SOFT },
              ]}>
              <MaterialCommunityIcons
                name="check-decagram"
                size={isCompact ? 26 : 36}
                color={OPAY_GREEN}
              />
            </View>
            <Text
              style={[
                styles.receiptTitle,
                isCompact && { fontSize: 15 },
                { color: palette.textPrimary },
              ]}>
              Transfer Successful
            </Text>
            <Text
              style={[
                styles.receiptBody,
                isCompact && { fontSize: 12, lineHeight: 17 },
                { color: palette.textSecondary },
              ]}>
              {receiptText}
            </Text>

            <View
              style={[
                styles.receiptActions,
                isCompact && styles.receiptActionsCompact,
              ]}>
              <Pressable
                onPress={() => {
                  onInsertToChat(receiptText);
                  setReceiptText(null);
                  onBackToKeyboard();
                }}
                style={[
                  styles.primaryBtn,
                  isCompact && styles.compactActionBtn,
                  { backgroundColor: OPAY_GREEN },
                ]}>
                <Text style={[styles.primaryBtnText, { color: '#FFFFFF' }]}>
                  Send Receipt to Chat
                </Text>
              </Pressable>

              <Pressable
                onPress={() => {
                  setReceiptText(null);
                  setVoiceTranscript(null);
                  setVoiceTransfers([]);
                  setMode('choose');
                }}
                style={[
                  styles.secondaryBtn,
                  isCompact && styles.compactActionBtn,
                  {
                    backgroundColor: palette.keyModifierBg,
                    borderColor: palette.border,
                  },
                ]}>
                <Text
                  style={[styles.secondaryBtnText, { color: palette.textPrimary }]}>
                  New Payment
                </Text>
              </Pressable>
            </View>
          </View>
        </ScrollView>
      </View>
    );
  }

  // PAY METHOD CHOOSER — sub-panel shown when the Pay panel opens
  if (mode === 'choose') {
    return (
      <View
        style={[
          styles.container,
          containerStyle,
          { backgroundColor: palette.keyboardBg },
        ]}>
        <View
          style={[
            styles.voiceHeader,
            {
              backgroundColor: palette.toolbarBg,
              borderBottomColor: palette.border,
            },
          ]}>
          <View style={styles.voiceHeaderLeft}>
            <MaterialCommunityIcons
              name="cash-fast"
              size={18}
              color={palette.accent}
            />
            <Text
              style={[styles.voiceHeaderTitle, { color: palette.textPrimary }]}>
              Payment Method
            </Text>
          </View>

          <Pressable
            onPress={onBackToKeyboard}
            hitSlop={8}
            accessibilityLabel="Close payment methods"
            style={({ pressed }) => [
              styles.closeBtn,
              {
                backgroundColor: pressed
                  ? palette.keyPressedBg
                  : palette.keyModifierBg,
              },
            ]}>
            <MaterialCommunityIcons
              name="close"
              size={18}
              color={palette.textPrimary}
            />
          </Pressable>
        </View>

        <ScrollView
          style={styles.fullScroll}
          contentContainerStyle={styles.methodList}
          showsVerticalScrollIndicator={false}>
          {PAY_METHODS.map((m) => (
            <Pressable
              key={m.id}
              onPress={() => setMode(m.id)}
              style={({ pressed }) => [
                styles.methodRow,
                {
                  backgroundColor: pressed
                    ? palette.keyPressedBg
                    : palette.cardBg,
                  borderColor: pressed ? palette.accent : palette.border,
                },
              ]}>
              <View
                style={[
                  styles.methodIcon,
                  { backgroundColor: palette.accentSoft },
                ]}>
                <MaterialCommunityIcons
                  name={m.icon}
                  size={20}
                  color={palette.accent}
                />
              </View>
              <View style={styles.methodInfo}>
                <Text
                  style={[
                    styles.methodLabel,
                    { color: palette.textPrimary },
                  ]}>
                  {m.label}
                </Text>
                <Text style={[styles.methodHint, { color: palette.textMuted }]}>
                  {m.hint}
                </Text>
              </View>
              <MaterialCommunityIcons
                name="chevron-right"
                size={22}
                color={palette.textMuted}
              />
            </Pressable>
          ))}
        </ScrollView>
      </View>
    );
  }

  // VOICE MODE — exact keyboard height, "Voice to Text" style
  if (mode === 'voice') {
    const canSend = !voiceActive && voiceTransfers.length > 0;
    const statusLabel = voiceActive
      ? `Recording… 0:${String(voiceSeconds).padStart(2, '0')} — tap to stop`
      : voiceTranscript
        ? `“${voiceTranscript}”`
        : 'Tap mic & say e.g. “Send 500k to Mum”';

    return (
      <View
        style={[
          styles.container,
          containerStyle,
          { backgroundColor: palette.keyboardBg },
        ]}>
        {/* Compact Voice-to-Text style header with Voice | QR | Bank switcher */}
        <View
          style={[
            styles.voiceHeader,
            {
              backgroundColor: palette.toolbarBg,
              borderBottomColor: palette.border,
            },
          ]}>
          <View style={styles.voiceHeaderLeft}>
            <MaterialCommunityIcons
              name="microphone"
              size={18}
              color={voiceActive ? '#EF4444' : palette.accent}
            />
            <Text
              style={[styles.voiceHeaderTitle, { color: palette.textPrimary }]}>
              Voice Pay
            </Text>
          </View>

          <Pressable
            onPress={() => setMode('choose')}
            accessibilityLabel="Change payment method"
            style={({ pressed }) => [
              styles.voiceModePill,
              {
                backgroundColor: pressed
                  ? palette.keyPressedBg
                  : palette.keyModifierBg,
              },
            ]}>
            <MaterialCommunityIcons
              name="swap-horizontal"
              size={13}
              color={palette.textSecondary}
            />
            <Text
              style={[
                styles.voiceModePillText,
                { color: palette.textSecondary },
              ]}>
              Methods
            </Text>
          </Pressable>

          <Pressable
            onPress={onBackToKeyboard}
            hitSlop={8}
            accessibilityLabel="Close voice pay"
            style={({ pressed }) => [
              styles.closeBtn,
              {
                backgroundColor: pressed
                  ? palette.keyPressedBg
                  : palette.keyModifierBg,
              },
            ]}>
            <MaterialCommunityIcons
              name="close"
              size={18}
              color={palette.textPrimary}
            />
          </Pressable>
        </View>

        {/* Body matching VoicePanel ("Voice to Text") + Send button */}
        <View style={styles.voiceBody}>
          <View style={styles.voiceMicSection}>
            <Animated.View
              style={[
                styles.pulseRing,
                {
                  backgroundColor: voiceActive
                    ? 'rgba(239, 68, 68, 0.22)'
                    : palette.accentSoft,
                  transform: [{ scale: micPulse }],
                },
              ]}
            />
            <Pressable
              onPress={handleToggleVoiceMic}
              accessibilityLabel={
                voiceActive ? 'Stop recording command' : 'Record payment command'
              }
              style={({ pressed }) => [
                styles.micButton,
                {
                  backgroundColor: voiceActive ? '#EF4444' : palette.accent,
                  opacity: pressed ? 0.88 : 1,
                },
              ]}>
              <MaterialCommunityIcons
                name={voiceActive ? 'stop' : 'microphone'}
                size={26}
                color="#FFFFFF"
              />
            </Pressable>
          </View>

          <Text
            numberOfLines={1}
            style={[styles.voiceStatusText, { color: palette.textPrimary }]}>
            {statusLabel}
          </Text>

          {voiceTransfers.length > 0 ? (
            <ScrollView
              horizontal
              showsHorizontalScrollIndicator={false}
              contentContainerStyle={styles.parsedChipsRow}>
              {voiceTransfers.map((t, idx) => (
                <View
                  key={`${t.recipient}-${idx}`}
                  style={[
                    styles.parsedChip,
                    {
                      backgroundColor: palette.accentSoft,
                      borderColor: palette.accent,
                    },
                  ]}>
                  <Text
                    style={[
                      styles.parsedChipText,
                      { color: palette.textPrimary },
                    ]}>
                    {t.recipient} ·{' '}
                    <Text style={{ color: palette.accent, fontWeight: '800' }}>
                      ₦{t.amount.toLocaleString('en-NG')}
                    </Text>
                  </Text>
                </View>
              ))}
            </ScrollView>
          ) : (
            <Text style={[styles.voiceHintText, { color: palette.textMuted }]}>
              Record your command, then tap Send.
            </Text>
          )}

          <View style={styles.voiceBottomRow}>
            {voiceTranscript && !voiceActive ? (
              <Pressable
                onPress={() => startVoiceRecording(true)}
                style={[
                  styles.reRecordBtn,
                  {
                    backgroundColor: palette.keyModifierBg,
                    borderColor: palette.border,
                  },
                ]}>
                <MaterialCommunityIcons
                  name="refresh"
                  size={15}
                  color={palette.textPrimary}
                />
                <Text
                  style={[styles.reRecordText, { color: palette.textPrimary }]}>
                  Retry
                </Text>
              </Pressable>
            ) : null}

            <Pressable
              disabled={!canSend}
              onPress={handleSendVoicePayment}
              style={({ pressed }) => [
                styles.voiceSendBtn,
                {
                  backgroundColor: canSend
                    ? pressed
                      ? palette.accentPressed
                      : palette.accent
                    : palette.keyModifierBg,
                },
              ]}>
              <MaterialCommunityIcons
                name="send"
                size={16}
                color={canSend ? palette.accentText : palette.textMuted}
              />
              <Text
                style={[
                  styles.voiceSendBtnText,
                  {
                    color: canSend ? palette.accentText : palette.textMuted,
                  },
                ]}>
                {canSend
                  ? `Send ₦${voiceTotal.toLocaleString('en-NG')}`
                  : 'Send'}
              </Text>
            </Pressable>
          </View>
        </View>
      </View>
    );
  }

  // FULL-PAGE AMOUNT SECTION (shared by QR Create & OPay Bank Transfer)
  const renderAmountSection = () => (
    <View style={styles.section}>
      <Text style={[styles.sectionLabel, { color: palette.textMuted }]}>
        AMOUNT (₦)
      </Text>
      <View
        style={[
          styles.amountInputCard,
          { backgroundColor: palette.cardBg, borderColor: palette.border },
        ]}>
        <Text style={[styles.nairaPrefix, { color: OPAY_GREEN }]}>₦</Text>
        <TextInput
          value={amountText}
          onChangeText={setAmountText}
          keyboardType="numeric"
          placeholder="0.00"
          placeholderTextColor={palette.textMuted}
          style={[styles.amountInput, { color: palette.textPrimary }]}
        />
        {amountText.length > 0 ? (
          <Pressable onPress={() => setAmountText('')} hitSlop={8}>
            <MaterialCommunityIcons
              name="close-circle"
              size={18}
              color={palette.textMuted}
            />
          </Pressable>
        ) : null}
      </View>

      <ScrollView
        horizontal
        showsHorizontalScrollIndicator={false}
        contentContainerStyle={styles.quickAmtRow}>
        {QUICK_SEND_AMOUNTS.map((amt) => {
          const active = parsedAmount === amt;
          return (
            <Pressable
              key={amt}
              onPress={() => setAmountText(String(amt))}
              style={[
                styles.quickAmtChip,
                {
                  backgroundColor: active ? OPAY_GREEN_SOFT : palette.cardBg,
                  borderColor: active ? OPAY_GREEN : palette.border,
                },
              ]}>
              <Text
                style={[
                  styles.quickAmtText,
                  { color: active ? OPAY_GREEN : palette.textPrimary },
                ]}>
                ₦{amt.toLocaleString('en-NG')}
              </Text>
            </Pressable>
          );
        })}
      </ScrollView>
    </View>
  );

  // MODE 2: QR CODE (Full Page)
  const renderQrMode = () => (
    <ScrollView
      style={styles.fullScroll}
      contentContainerStyle={styles.fullScrollContent}
      showsVerticalScrollIndicator={false}>
      <View style={styles.qrTabRow}>
        {(
          [
            { id: 'scan' as QrTab, label: 'Scan QR', icon: 'qrcode-scan' },
            { id: 'create' as QrTab, label: 'Create QR', icon: 'qrcode-plus' },
          ]
        ).map((t) => {
          const active = qrTab === t.id;
          return (
            <Pressable
              key={t.id}
              onPress={() => {
                setQrTab(t.id);
                setScannedTarget(null);
              }}
              style={[
                styles.qrTabBtn,
                {
                  backgroundColor: active ? palette.accent : palette.cardBg,
                  borderColor: active ? palette.accent : palette.border,
                },
              ]}>
              <MaterialCommunityIcons
                name={t.icon as keyof typeof MaterialCommunityIcons.glyphMap}
                size={16}
                color={active ? palette.accentText : palette.textPrimary}
              />
              <Text
                style={[
                  styles.qrTabText,
                  { color: active ? palette.accentText : palette.textPrimary },
                ]}>
                {t.label}
              </Text>
            </Pressable>
          );
        })}
      </View>

      {qrTab === 'create' ? (
        <View style={styles.createQrWrap}>
          <View
            style={[
              styles.qrCard,
              { backgroundColor: palette.cardBg, borderColor: palette.border },
            ]}>
            <Text style={[styles.qrVendorTitle, { color: palette.textPrimary }]}>
              KoraGlow Ventures • ID: KR7X
            </Text>
            <Text style={[styles.qrAmountTag, { color: palette.accent }]}>
              {parsedAmount > 0
                ? `₦${parsedAmount.toLocaleString('en-NG')}`
                : 'Open Amount'}
            </Text>

            <View style={styles.qrWhiteFrame}>
              {qrMatrix.map((row, rIdx) => (
                <View key={`r-${rIdx}`} style={styles.qrRow}>
                  {row.map((filled, cIdx) => (
                    <View
                      key={`c-${cIdx}`}
                      style={[
                        styles.qrCell,
                        { backgroundColor: filled ? '#111827' : '#FFFFFF' },
                      ]}
                    />
                  ))}
                </View>
              ))}
            </View>

            <Text style={[styles.helperText, { color: palette.textMuted }]}>
              Customers can scan this QR or pay via ID: KR7X
            </Text>
          </View>

          {renderAmountSection()}

          <TextInput
            value={note}
            onChangeText={setNote}
            placeholder="Optional note (e.g. Leather Handbag)"
            placeholderTextColor={palette.textMuted}
            style={[
              styles.noteInput,
              {
                backgroundColor: palette.cardBg,
                borderColor: palette.border,
                color: palette.textPrimary,
              },
            ]}
          />

          <Pressable
            onPress={() => {
              const msg = `💳 *Pay KoraGlow Ventures*\nKora ID: KR7X\nAmount: ${
                parsedAmount > 0
                  ? `₦${parsedAmount.toLocaleString('en-NG')}`
                  : 'Any amount'
              }${note.trim() ? `\nFor: ${note.trim()}` : ''}\nScan our QR or pay with ID KR7X!`;
              onInsertToChat(msg);
              onBackToKeyboard();
            }}
            style={[styles.primaryBtn, { backgroundColor: palette.accent }]}>
            <Text style={[styles.primaryBtnText, { color: palette.accentText }]}>
              Share Payment QR to Chat
            </Text>
          </Pressable>
        </View>
      ) : (
        <View style={styles.scanWrap}>
          {!scannedTarget ? (
            <>
              <View style={styles.viewfinder}>
                <View style={[styles.cornerTL, { borderColor: palette.accent }]} />
                <View style={[styles.cornerTR, { borderColor: palette.accent }]} />
                <View style={[styles.cornerBL, { borderColor: palette.accent }]} />
                <View style={[styles.cornerBR, { borderColor: palette.accent }]} />
                <MaterialCommunityIcons
                  name="qrcode"
                  size={76}
                  color="rgba(255,255,255,0.22)"
                />
                <Animated.View
                  style={[
                    styles.laser,
                    {
                      backgroundColor: palette.accent,
                      transform: [
                        {
                          translateY: scanLaser.interpolate({
                            inputRange: [0, 1],
                            outputRange: [-64, 64],
                          }),
                        },
                      ],
                    },
                  ]}
                />
              </View>

              <Text style={[styles.helperText, { color: palette.textMuted }]}>
                Align QR code inside frame or tap a sample QR below
              </Text>

              <View style={styles.simScanRow}>
                <Pressable
                  onPress={() =>
                    setScannedTarget({
                      name: 'Amina Bello',
                      koraId: 'AB4K',
                      amount: 12500,
                    })
                  }
                  style={[
                    styles.simScanBtn,
                    {
                      backgroundColor: palette.cardBg,
                      borderColor: palette.accent,
                    },
                  ]}>
                  <Text
                    style={[styles.simScanTitle, { color: palette.textPrimary }]}>
                    Amina&apos;s QR
                  </Text>
                  <Text style={[styles.simScanAmt, { color: palette.accent }]}>
                    ₦12,500
                  </Text>
                </Pressable>

                <Pressable
                  onPress={() =>
                    setScannedTarget({
                      name: 'KoraGlow Store',
                      koraId: 'KR7X',
                      amount: 35000,
                    })
                  }
                  style={[
                    styles.simScanBtn,
                    {
                      backgroundColor: palette.cardBg,
                      borderColor: palette.accent,
                    },
                  ]}>
                  <Text
                    style={[styles.simScanTitle, { color: palette.textPrimary }]}>
                    Store QR
                  </Text>
                  <Text style={[styles.simScanAmt, { color: palette.accent }]}>
                    ₦35,000
                  </Text>
                </Pressable>
              </View>
            </>
          ) : (
            <View
              style={[
                styles.scannedCard,
                { backgroundColor: palette.cardBg, borderColor: palette.accent },
              ]}>
              <Text style={[styles.scannedBadge, { color: palette.accent }]}>
                QR CODE DETECTED
              </Text>
              <Text style={[styles.scannedName, { color: palette.textPrimary }]}>
                {scannedTarget.name} ({scannedTarget.koraId})
              </Text>
              <Text style={[styles.scannedAmount, { color: palette.accent }]}>
                ₦{scannedTarget.amount.toLocaleString('en-NG')}
              </Text>

              <View style={styles.receiptActions}>
                <Pressable
                  onPress={() =>
                    triggerPayment(
                      `${scannedTarget.name} (${scannedTarget.koraId})`,
                      'QR Scan',
                      scannedTarget.amount,
                    )
                  }
                  style={[styles.primaryBtn, { backgroundColor: palette.accent }]}>
                  <Text
                    style={[styles.primaryBtnText, { color: palette.accentText }]}>
                    Pay Now
                  </Text>
                </Pressable>

                <Pressable
                  onPress={() => setScannedTarget(null)}
                  style={[
                    styles.secondaryBtn,
                    {
                      backgroundColor: palette.keyModifierBg,
                      borderColor: palette.border,
                    },
                  ]}>
                  <Text
                    style={[
                      styles.secondaryBtnText,
                      { color: palette.textPrimary },
                    ]}>
                    Scan Again
                  </Text>
                </Pressable>
              </View>
            </View>
          )}
        </View>
      )}
    </ScrollView>
  );

  // MODE 3: NORMAL BANK TRANSFER — Full Page, OPay-Style Design
  const renderBankMode = () => {
    const tenDigits = accountNumber.replace(/\D/g, '').length === 10;
    const canPay = Boolean(resolvedBankName) && parsedAmount > 0 && !sending;
    const insufficient =
      walletBalance !== null && parsedAmount > walletBalance;
    return (
      <View style={styles.bankWrapper}>
        <ScrollView
          style={styles.fullScroll}
          contentContainerStyle={styles.fullScrollContent}
          showsVerticalScrollIndicator={false}>
          {/* OPay-style top quick beneficiaries */}
          <View style={styles.section}>
            <Text style={[styles.sectionLabel, { color: palette.textMuted }]}>
              RECENT BENEFICIARIES
            </Text>
            <ScrollView
              horizontal
              showsHorizontalScrollIndicator={false}
              contentContainerStyle={styles.beneficiaryRow}>
              {RECENT_BENEFICIARIES.map((b) => {
                const bank =
                  NIGERIAN_BANKS.find((bk) => bk.id === b.bankId) ??
                  NIGERIAN_BANKS[0];
                const isSelected =
                  accountNumber === b.accountNumber &&
                  selectedBankId === b.bankId;
                return (
                  <Pressable
                    key={b.accountNumber}
                    onPress={() => {
                      setAccountNumber(b.accountNumber);
                      setSelectedBankId(b.bankId);
                    }}
                    style={[
                      styles.beneficiaryChip,
                      {
                        backgroundColor: isSelected
                          ? OPAY_GREEN_SOFT
                          : palette.cardBg,
                        borderColor: isSelected ? OPAY_GREEN : palette.border,
                      },
                    ]}>
                    <View
                      style={[
                        styles.beneficiaryAvatar,
                        { backgroundColor: bank.color },
                      ]}>
                      <Text style={styles.beneficiaryAvatarText}>
                        {b.name.charAt(0)}
                      </Text>
                    </View>
                    <View>
                      <Text
                        style={[
                          styles.beneficiaryName,
                          { color: palette.textPrimary },
                        ]}>
                        {b.name}
                      </Text>
                      <Text
                        style={[
                          styles.beneficiarySub,
                          { color: palette.textMuted },
                        ]}>
                        {bank.name} · {b.accountNumber.slice(-4)}
                      </Text>
                    </View>
                  </Pressable>
                );
              })}
            </ScrollView>
          </View>

          {/* OPay-style Recipient Account Card */}
          <View
            style={[
              styles.opayCard,
              { backgroundColor: palette.cardBg, borderColor: palette.border },
            ]}>
            <View style={styles.opayCardHeader}>
              <Text style={[styles.opayCardTitle, { color: palette.textPrimary }]}>
                Recipient Account
              </Text>
              <View style={styles.opayFreeBadge}>
                <MaterialCommunityIcons
                  name="lightning-bolt"
                  size={12}
                  color={OPAY_GREEN}
                />
                <Text style={styles.opayFreeBadgeText}>Instant · Free</Text>
              </View>
            </View>

            <View
              style={[
                styles.opayInputRow,
                { backgroundColor: palette.inputBg, borderColor: palette.border },
              ]}>
              <MaterialCommunityIcons
                name="card-account-details-outline"
                size={20}
                color={OPAY_GREEN}
              />
              <TextInput
                value={accountNumber}
                onChangeText={(t) =>
                  setAccountNumber(t.replace(/\D/g, '').slice(0, 10))
                }
                keyboardType="numeric"
                maxLength={10}
                placeholder="Enter 10-digit account number"
                placeholderTextColor={palette.textMuted}
                style={[styles.bankNumInput, { color: palette.textPrimary }]}
              />
              <Text style={[styles.idCounter, { color: palette.textMuted }]}>
                {accountNumber.length}/10
              </Text>
            </View>

            <Text style={[styles.sectionLabel, { color: palette.textMuted }]}>
              SELECT BANK
            </Text>
            <View style={styles.bankGrid}>
              {NIGERIAN_BANKS.map((bank) => {
                const active = bank.id === selectedBankId;
                return (
                  <Pressable
                    key={bank.id}
                    onPress={() => setSelectedBankId(bank.id)}
                    style={[
                      styles.bankTile,
                      {
                        backgroundColor: active
                          ? OPAY_GREEN_SOFT
                          : palette.inputBg,
                        borderColor: active ? OPAY_GREEN : palette.border,
                      },
                    ]}>
                    <View
                      style={[styles.bankDot, { backgroundColor: bank.color }]}>
                      <Text style={styles.bankDotText}>{bank.shortCode}</Text>
                    </View>
                    <Text
                      numberOfLines={1}
                      style={[
                        styles.bankName,
                        {
                          color: active ? OPAY_GREEN : palette.textPrimary,
                        },
                      ]}>
                      {bank.name}
                    </Text>
                  </Pressable>
                );
              })}
            </View>

            {lookupError ? (
              <Text style={[styles.helperText, { color: '#DC2626' }]}>
                {lookupError}
              </Text>
            ) : resolvedBankName ? (
              <View style={styles.opayVerifiedBanner}>
                <MaterialCommunityIcons
                  name="check-circle"
                  size={18}
                  color={OPAY_GREEN}
                />
                <View style={{ flex: 1 }}>
                  <Text
                    style={[
                      styles.opayVerifiedName,
                      { color: palette.textPrimary },
                    ]}>
                    {resolvedBankName}
                  </Text>
                  <Text style={styles.opayVerifiedBank}>
                    {selectedBank.name} • {accountNumber}
                  </Text>
                </View>
              </View>
            ) : tenDigits ? (
              <View style={styles.opayVerifiedBanner}>
                <ActivityIndicator size="small" color={OPAY_GREEN} />
                <View style={{ flex: 1 }}>
                  <Text
                    style={[
                      styles.opayVerifiedName,
                      { color: palette.textPrimary },
                    ]}>
                    Checking account…
                  </Text>
                </View>
              </View>
            ) : (
              <Text style={[styles.helperText, { color: palette.textMuted }]}>
                Enter 10 digits to verify account name
              </Text>
            )}
          </View>

          {/* OPay-style Amount & Remark Card */}
          <View
            style={[
              styles.opayCard,
              { backgroundColor: palette.cardBg, borderColor: palette.border },
            ]}>
            {renderAmountSection()}

            <TextInput
              value={note}
              onChangeText={setNote}
              placeholder="Remark (Optional, e.g. Order #204)"
              placeholderTextColor={palette.textMuted}
              style={[
                styles.noteInput,
                {
                  backgroundColor: palette.inputBg,
                  borderColor: palette.border,
                  color: palette.textPrimary,
                },
              ]}
            />
          </View>
        </ScrollView>

        {/* Sticky OPay-style Confirm Footer */}
        <View
          style={[
            styles.opayFooter,
            {
              backgroundColor: palette.headerBg,
              borderTopColor: palette.border,
            },
          ]}>
          <View style={styles.opayFeeRow}>
            <Text style={[styles.opayFeeLabel, { color: palette.textMuted }]}>
              Transfer Fee
            </Text>
            <Text style={styles.opayFeeValue}>₦0.00 (Free)</Text>
          </View>
          {walletBalance !== null ? (
            <View style={styles.opayFeeRow}>
              <Text style={[styles.opayFeeLabel, { color: palette.textMuted }]}>
                Wallet Balance
              </Text>
              <Text
                style={[
                  styles.opayFeeValue,
                  { color: insufficient ? '#DC2626' : OPAY_GREEN },
                ]}>
                ₦{walletBalance.toLocaleString('en-NG')}
                {insufficient ? ' · insufficient' : ''}
              </Text>
            </View>
          ) : null}
          {sendError ? (
            <Text
              style={{
                color: '#DC2626',
                fontSize: 12,
                textAlign: 'center',
                marginBottom: 6,
              }}>
              {sendError}
            </Text>
          ) : null}
          <Pressable
            disabled={!canPay}
            onPress={() => void handleBankTransfer()}
            style={({ pressed }) => [
              styles.primaryBtn,
              {
                backgroundColor: sending
                  ? '#009E63'
                  : canPay
                    ? pressed
                      ? '#009E63'
                      : OPAY_GREEN
                    : palette.keyModifierBg,
              },
            ]}>
            {sending ? (
              <ActivityIndicator size="small" color="#FFFFFF" />
            ) : (
              <Text
                style={[
                  styles.primaryBtnText,
                  { color: canPay ? '#FFFFFF' : palette.textMuted },
                ]}>
                {canPay
                  ? `Send ₦${parsedAmount.toLocaleString('en-NG')}`
                  : tenDigits && !lookupError
                    ? 'Verifying Account…'
                    : 'Enter Account & Amount'}
              </Text>
            )}
          </Pressable>
        </View>
      </View>
    );
  };

  // MODE: SNAP TO PAY — photograph a QR/bill, confirm detected details
  const renderSnapMode = () => (
    <ScrollView
      style={styles.fullScroll}
      contentContainerStyle={styles.fullScrollContent}
      showsVerticalScrollIndicator={false}>
      {!snapResult ? (
        <View style={styles.snapWrap}>
          <View style={styles.viewfinder}>
            <View style={[styles.cornerTL, { borderColor: palette.accent }]} />
            <View style={[styles.cornerTR, { borderColor: palette.accent }]} />
            <View style={[styles.cornerBL, { borderColor: palette.accent }]} />
            <View style={[styles.cornerBR, { borderColor: palette.accent }]} />
            <MaterialCommunityIcons
              name="camera"
              size={72}
              color="rgba(255,255,255,0.28)"
            />
          </View>

          <Text style={[styles.helperText, { color: palette.textMuted }]}>
            Photograph the payment QR code or bank bill to read the details
          </Text>

          <Pressable
            onPress={() =>
              setSnapResult({
                name: 'Chidi Okafor',
                koraId: 'CH4K',
                amount: 8500,
              })
            }
            style={[styles.primaryBtn, { backgroundColor: palette.accent }]}>
            <Text
              style={[styles.primaryBtnText, { color: palette.accentText }]}>
              Take Photo
            </Text>
          </Pressable>
        </View>
      ) : (
        <View
          style={[
            styles.scannedCard,
            { backgroundColor: palette.cardBg, borderColor: palette.accent },
          ]}>
          <Text style={[styles.scannedBadge, { color: palette.accent }]}>
            PHOTO CAPTURED
          </Text>
          <Text style={[styles.scannedName, { color: palette.textPrimary }]}>
            {snapResult.name} ({snapResult.koraId})
          </Text>
          <Text style={[styles.scannedAmount, { color: palette.accent }]}>
            ₦{snapResult.amount.toLocaleString('en-NG')}
          </Text>

          <View style={styles.receiptActions}>
            <Pressable
              onPress={() =>
                triggerPayment(
                  `${snapResult.name} (${snapResult.koraId})`,
                  'Snap to Pay',
                  snapResult.amount,
                )
              }
              style={[styles.primaryBtn, { backgroundColor: palette.accent }]}>
              <Text
                style={[styles.primaryBtnText, { color: palette.accentText }]}>
                Pay Now
              </Text>
            </Pressable>

            <Pressable
              onPress={() => setSnapResult(null)}
              style={[
                styles.secondaryBtn,
                {
                  backgroundColor: palette.keyModifierBg,
                  borderColor: palette.border,
                },
              ]}>
              <Text
                style={[
                  styles.secondaryBtnText,
                  { color: palette.textPrimary },
                ]}>
                Retake
              </Text>
            </Pressable>
          </View>
        </View>
      )}
    </ScrollView>
  );

  // MODE: PASTE TO PAY — paste copied payment details, confirm & pay
  const renderPasteMode = () => {
    const parsed = parsePastedPayment(pasteText);
    const canPay = parsed.amount > 0;

    return (
      <ScrollView
        style={styles.fullScroll}
        contentContainerStyle={styles.fullScrollContent}
        showsVerticalScrollIndicator={false}>
        <View style={styles.section}>
          <Text style={[styles.sectionLabel, { color: palette.textMuted }]}>
            PASTED PAYMENT DETAILS
          </Text>
          <TextInput
            value={pasteText}
            onChangeText={setPasteText}
            multiline
            placeholder="Paste payment details, e.g. Pay ₦12,500 to Amina Bello"
            placeholderTextColor={palette.textMuted}
            style={[
              styles.pasteInput,
              {
                backgroundColor: palette.cardBg,
                borderColor: pasteText ? palette.accent : palette.border,
                color: palette.textPrimary,
              },
            ]}
          />

          <View style={styles.pasteBtnRow}>
            <Pressable
              onPress={() => setPasteText(SIMULATED_CLIPBOARD_PAYMENT)}
              style={[
                styles.pasteBtn,
                { backgroundColor: palette.accent },
              ]}>
              <MaterialCommunityIcons
                name="content-paste"
                size={15}
                color={palette.accentText}
              />
              <Text
                style={[styles.pasteBtnText, { color: palette.accentText }]}>
                Paste from Clipboard
              </Text>
            </Pressable>

            <Pressable
              disabled={!pasteText}
              onPress={() => setPasteText('')}
              style={[
                styles.pasteBtn,
                {
                  backgroundColor: pasteText
                    ? palette.keyModifierBg
                    : 'transparent',
                  borderColor: palette.border,
                  borderWidth: 1,
                },
              ]}>
              <MaterialCommunityIcons
                name="close-circle-outline"
                size={15}
                color={pasteText ? palette.textPrimary : palette.textMuted}
              />
              <Text
                style={[
                  styles.pasteBtnText,
                  {
                    color: pasteText ? palette.textPrimary : palette.textMuted,
                  },
                ]}>
                Clear
              </Text>
            </Pressable>
          </View>
        </View>

        {pasteText.trim() ? (
          <View
            style={[
              styles.scannedCard,
              { backgroundColor: palette.cardBg, borderColor: palette.accent },
            ]}>
            <Text style={[styles.scannedBadge, { color: palette.accent }]}>
              DETAILS DETECTED
            </Text>
            <Text style={[styles.scannedName, { color: palette.textPrimary }]}>
              {parsed.recipient ?? 'Recipient not detected'}
            </Text>
            <Text style={[styles.scannedAmount, { color: palette.accent }]}>
              {parsed.amount > 0
                ? `₦${parsed.amount.toLocaleString('en-NG')}`
                : 'Amount not detected'}
            </Text>

            <Pressable
              disabled={!canPay}
              onPress={() =>
                triggerPayment(
                  parsed.recipient ?? 'Pasted recipient',
                  'Paste to Pay',
                  parsed.amount,
                )
              }
              style={[
                styles.primaryBtn,
                {
                  backgroundColor: canPay ? palette.accent : palette.keyModifierBg,
                },
              ]}>
              <Text
                style={[
                  styles.primaryBtnText,
                  { color: canPay ? palette.accentText : palette.textMuted },
                ]}>
                {canPay ? 'Pay Now' : 'Enter Amount to Pay'}
              </Text>
            </Pressable>
          </View>
        ) : (
          <Text style={[styles.helperText, { color: palette.textMuted }]}>
            Copy payment details anywhere, then paste them here
          </Text>
        )}
      </ScrollView>
    );
  };

  // FULL-PAGE WRAPPER FOR QR & BANK TRANSFER
  return (
    <View
      style={[
        styles.container,
        containerStyle,
        { backgroundColor: palette.screenBg },
      ]}>
      <PanelHeader
        title="Send Money"
        subtitle="Voice · Scan · Snap · Paste · Manual"
        palette={palette}
        onBack={onBackToKeyboard}
      />

      <View
        style={[
          styles.modeBar,
          { backgroundColor: palette.headerBg, borderBottomColor: palette.border },
        ]}>
        {MODES.map((m) => {
          const active = m.id === mode;
          return (
            <Pressable
              key={m.id}
              onPress={() => setMode(m.id)}
              style={[
                styles.modeTab,
                {
                  backgroundColor: active
                    ? m.id === 'bank'
                      ? OPAY_GREEN
                      : palette.accent
                    : 'transparent',
                },
              ]}>
              <MaterialCommunityIcons
                name={m.icon}
                size={16}
                color={active ? '#FFFFFF' : palette.textPrimary}
              />
              <Text
                numberOfLines={1}
                style={[
                  styles.modeTabText,
                  { color: active ? '#FFFFFF' : palette.textPrimary },
                ]}>
                {m.label}
              </Text>
            </Pressable>
          );
        })}
      </View>

      {mode === 'qr'
        ? renderQrMode()
        : mode === 'snap'
          ? renderSnapMode()
          : mode === 'paste'
            ? renderPasteMode()
            : renderBankMode()}
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    width: '100%',
    overflow: 'hidden',
  },
  // Voice (keyboard-height) styles
  voiceHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 10,
    paddingVertical: 7,
    borderBottomWidth: StyleSheet.hairlineWidth,
    gap: 6,
  },
  voiceHeaderLeft: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
  },
  voiceHeaderTitle: {
    fontSize: 13,
    fontWeight: '700',
  },
  voiceModePills: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
  },
  voiceModePill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    paddingHorizontal: 8,
    paddingVertical: 5,
    borderRadius: 12,
  },
  voiceModePillText: {
    fontSize: 11,
    fontWeight: '700',
  },
  closeBtn: {
    width: 28,
    height: 28,
    borderRadius: 14,
    alignItems: 'center',
    justifyContent: 'center',
  },
  voiceBody: {
    flex: 1,
    paddingHorizontal: 14,
    paddingVertical: 8,
    alignItems: 'center',
    justifyContent: 'space-evenly',
  },
  voiceMicSection: {
    alignItems: 'center',
    justifyContent: 'center',
    width: 64,
    height: 64,
  },
  pulseRing: {
    position: 'absolute',
    width: 64,
    height: 64,
    borderRadius: 32,
  },
  micButton: {
    width: 54,
    height: 54,
    borderRadius: 27,
    alignItems: 'center',
    justifyContent: 'center',
  },
  voiceStatusText: {
    fontSize: 12.5,
    fontWeight: '700',
    textAlign: 'center',
  },
  voiceHintText: {
    fontSize: 11,
    textAlign: 'center',
  },
  parsedChipsRow: {
    gap: 6,
    paddingHorizontal: 4,
    alignItems: 'center',
  },
  parsedChip: {
    paddingHorizontal: 10,
    paddingVertical: 4,
    borderRadius: 12,
    borderWidth: 1,
  },
  parsedChipText: {
    fontSize: 12,
    fontWeight: '600',
  },
  voiceBottomRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    width: '100%',
  },
  reRecordBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    paddingHorizontal: 12,
    paddingVertical: 10,
    borderRadius: 10,
    borderWidth: 1,
  },
  reRecordText: {
    fontSize: 12.5,
    fontWeight: '700',
  },
  voiceSendBtn: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 6,
    paddingVertical: 10,
    borderRadius: 10,
  },
  voiceSendBtnText: {
    fontSize: 13.5,
    fontWeight: '800',
  },
  // Full-page mode bar
  modeBar: {
    flexDirection: 'row',
    gap: 6,
    paddingHorizontal: 12,
    paddingVertical: 8,
    borderBottomWidth: StyleSheet.hairlineWidth,
  },
  modeTab: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    gap: 3,
    paddingVertical: 8,
    borderRadius: 10,
  },
  modeTabText: {
    fontSize: 10.5,
    fontWeight: '800',
  },
  fullScroll: {
    flex: 1,
  },
  fullScrollContent: {
    padding: 14,
    gap: 14,
    paddingBottom: 24,
  },
  section: {
    gap: 8,
  },
  sectionLabel: {
    fontSize: 11,
    fontWeight: '700',
    letterSpacing: 0.6,
  },
  // OPay-style Bank Transfer
  bankWrapper: {
    flex: 1,
  },
  beneficiaryRow: {
    gap: 8,
  },
  beneficiaryChip: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    paddingHorizontal: 10,
    paddingVertical: 8,
    borderRadius: 12,
    borderWidth: 1,
  },
  beneficiaryAvatar: {
    width: 30,
    height: 30,
    borderRadius: 15,
    alignItems: 'center',
    justifyContent: 'center',
  },
  beneficiaryAvatarText: {
    color: '#FFFFFF',
    fontSize: 12,
    fontWeight: '800',
  },
  beneficiaryName: {
    fontSize: 12.5,
    fontWeight: '700',
  },
  beneficiarySub: {
    fontSize: 10.5,
    fontWeight: '600',
  },
  opayCard: {
    borderRadius: 16,
    borderWidth: 1,
    padding: 14,
    gap: 12,
  },
  opayCardHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  opayCardTitle: {
    fontSize: 14.5,
    fontWeight: '800',
  },
  opayFreeBadge: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 3,
    backgroundColor: OPAY_GREEN_SOFT,
    paddingHorizontal: 8,
    paddingVertical: 3,
    borderRadius: 10,
  },
  opayFreeBadgeText: {
    color: OPAY_GREEN,
    fontSize: 11,
    fontWeight: '700',
  },
  opayInputRow: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 12,
    height: 48,
    borderRadius: 12,
    borderWidth: 1,
    gap: 8,
  },
  bankNumInput: {
    flex: 1,
    fontSize: 16,
    fontWeight: '700',
    letterSpacing: 1.5,
  },
  idCounter: {
    fontSize: 11.5,
    fontWeight: '600',
  },
  bankGrid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 7,
  },
  bankTile: {
    width: '23.5%',
    alignItems: 'center',
    paddingVertical: 9,
    paddingHorizontal: 4,
    borderRadius: 12,
    borderWidth: 1.5,
    gap: 5,
  },
  bankDot: {
    width: 30,
    height: 30,
    borderRadius: 15,
    alignItems: 'center',
    justifyContent: 'center',
  },
  bankDotText: {
    color: '#FFFFFF',
    fontSize: 9,
    fontWeight: '900',
  },
  bankName: {
    fontSize: 11,
    fontWeight: '700',
  },
  opayVerifiedBanner: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    padding: 11,
    borderRadius: 12,
    backgroundColor: OPAY_GREEN_SOFT,
    borderWidth: 1,
    borderColor: OPAY_GREEN,
  },
  opayVerifiedName: {
    fontSize: 13,
    fontWeight: '800',
  },
  opayVerifiedBank: {
    fontSize: 11.5,
    color: OPAY_GREEN,
    fontWeight: '700',
  },
  opayFooter: {
    paddingHorizontal: 14,
    paddingTop: 10,
    paddingBottom: 14,
    borderTopWidth: StyleSheet.hairlineWidth,
    gap: 8,
  },
  opayFeeRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  opayFeeLabel: {
    fontSize: 12,
    fontWeight: '600',
  },
  opayFeeValue: {
    fontSize: 12,
    fontWeight: '800',
    color: OPAY_GREEN,
  },
  // Amount & shared inputs
  amountInputCard: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 14,
    height: 54,
    borderRadius: 12,
    borderWidth: 1,
    gap: 6,
  },
  nairaPrefix: {
    fontSize: 22,
    fontWeight: '800',
  },
  amountInput: {
    flex: 1,
    fontSize: 24,
    fontWeight: '800',
  },
  quickAmtRow: {
    gap: 7,
  },
  quickAmtChip: {
    paddingHorizontal: 12,
    paddingVertical: 7,
    borderRadius: 14,
    borderWidth: 1,
  },
  quickAmtText: {
    fontSize: 12.5,
    fontWeight: '700',
  },
  noteInput: {
    height: 44,
    borderRadius: 12,
    borderWidth: 1,
    paddingHorizontal: 12,
    fontSize: 13.5,
  },
  helperText: {
    fontSize: 12,
    textAlign: 'center',
  },
  // QR styles
  qrTabRow: {
    flexDirection: 'row',
    gap: 8,
  },
  qrTabBtn: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 6,
    paddingVertical: 10,
    borderRadius: 12,
    borderWidth: 1,
  },
  qrTabText: {
    fontSize: 13,
    fontWeight: '800',
  },
  scanWrap: {
    gap: 14,
    alignItems: 'center',
    paddingTop: 8,
  },
  viewfinder: {
    width: 220,
    height: 220,
    borderRadius: 20,
    backgroundColor: '#11161B',
    alignItems: 'center',
    justifyContent: 'center',
    overflow: 'hidden',
  },
  cornerTL: {
    position: 'absolute',
    top: 16,
    left: 16,
    width: 28,
    height: 28,
    borderTopWidth: 3.5,
    borderLeftWidth: 3.5,
    borderTopLeftRadius: 8,
  },
  cornerTR: {
    position: 'absolute',
    top: 16,
    right: 16,
    width: 28,
    height: 28,
    borderTopWidth: 3.5,
    borderRightWidth: 3.5,
    borderTopRightRadius: 8,
  },
  cornerBL: {
    position: 'absolute',
    bottom: 16,
    left: 16,
    width: 28,
    height: 28,
    borderBottomWidth: 3.5,
    borderLeftWidth: 3.5,
    borderBottomLeftRadius: 8,
  },
  cornerBR: {
    position: 'absolute',
    bottom: 16,
    right: 16,
    width: 28,
    height: 28,
    borderBottomWidth: 3.5,
    borderRightWidth: 3.5,
    borderBottomRightRadius: 8,
  },
  laser: {
    position: 'absolute',
    width: 180,
    height: 2.5,
    borderRadius: 2,
  },
  simScanRow: {
    flexDirection: 'row',
    gap: 10,
    width: '100%',
  },
  simScanBtn: {
    flex: 1,
    padding: 14,
    borderRadius: 12,
    borderWidth: 1.5,
    alignItems: 'center',
    gap: 4,
  },
  simScanTitle: {
    fontSize: 13,
    fontWeight: '700',
  },
  simScanAmt: {
    fontSize: 15,
    fontWeight: '800',
  },
  scannedCard: {
    width: '100%',
    padding: 18,
    borderRadius: 16,
    borderWidth: 1.5,
    alignItems: 'center',
    gap: 8,
  },
  scannedBadge: {
    fontSize: 11,
    fontWeight: '800',
    letterSpacing: 0.8,
  },
  scannedName: {
    fontSize: 16,
    fontWeight: '700',
  },
  scannedAmount: {
    fontSize: 26,
    fontWeight: '900',
    marginBottom: 6,
  },
  createQrWrap: {
    gap: 14,
  },
  qrCard: {
    borderRadius: 16,
    borderWidth: 1,
    padding: 16,
    alignItems: 'center',
    gap: 8,
  },
  qrVendorTitle: {
    fontSize: 14.5,
    fontWeight: '700',
  },
  qrAmountTag: {
    fontSize: 20,
    fontWeight: '900',
  },
  qrWhiteFrame: {
    backgroundColor: '#FFFFFF',
    padding: 12,
    borderRadius: 12,
    gap: 2,
  },
  qrRow: {
    flexDirection: 'row',
    gap: 2,
  },
  qrCell: {
    width: 11,
    height: 11,
    borderRadius: 1.5,
  },
  // Payment method chooser (sub-panel)
  methodList: {
    padding: 12,
    gap: 8,
    paddingBottom: 20,
  },
  methodRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
    padding: 11,
    borderRadius: 14,
    borderWidth: 1,
  },
  methodIcon: {
    width: 40,
    height: 40,
    borderRadius: 12,
    alignItems: 'center',
    justifyContent: 'center',
  },
  methodInfo: {
    flex: 1,
    gap: 2,
  },
  methodLabel: {
    fontSize: 14,
    fontWeight: '700',
  },
  methodHint: {
    fontSize: 11.5,
    fontWeight: '500',
  },
  snapWrap: {
    gap: 14,
    alignItems: 'center',
    paddingTop: 8,
  },
  pasteInput: {
    minHeight: 92,
    borderRadius: 12,
    borderWidth: 1,
    paddingHorizontal: 12,
    paddingVertical: 10,
    fontSize: 13.5,
    textAlignVertical: 'top',
  },
  pasteBtnRow: {
    flexDirection: 'row',
    gap: 8,
  },
  pasteBtn: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 6,
    paddingVertical: 11,
    borderRadius: 12,
  },
  pasteBtnText: {
    fontSize: 12.5,
    fontWeight: '700',
  },
  // Buttons & Receipts
  primaryBtn: {
    width: '100%',
    paddingVertical: 14,
    borderRadius: 12,
    alignItems: 'center',
  },
  primaryBtnText: {
    fontSize: 14,
    fontWeight: '800',
  },
  secondaryBtn: {
    width: '100%',
    paddingVertical: 12,
    borderRadius: 12,
    borderWidth: 1,
    alignItems: 'center',
  },
  secondaryBtnText: {
    fontSize: 13,
    fontWeight: '700',
  },
  compactActionBtn: {
    flex: 1,
    width: undefined,
    paddingVertical: 9,
    borderRadius: 10,
  },
  receiptContainer: {
    flexGrow: 1,
    padding: 16,
    justifyContent: 'center',
  },
  receiptContainerCompact: {
    padding: 10,
  },
  receiptCard: {
    borderRadius: 16,
    borderWidth: 1.5,
    padding: 20,
    alignItems: 'center',
    gap: 12,
  },
  receiptCardCompact: {
    padding: 12,
    gap: 6,
  },
  successCircle: {
    width: 68,
    height: 68,
    borderRadius: 34,
    alignItems: 'center',
    justifyContent: 'center',
  },
  successCircleCompact: {
    width: 42,
    height: 42,
    borderRadius: 21,
  },
  receiptTitle: {
    fontSize: 18,
    fontWeight: '800',
  },
  receiptBody: {
    fontSize: 13.5,
    lineHeight: 20,
    textAlign: 'center',
  },
  receiptActions: {
    width: '100%',
    gap: 8,
    marginTop: 6,
  },
  receiptActionsCompact: {
    flexDirection: 'row',
    gap: 8,
    marginTop: 2,
  },
});
