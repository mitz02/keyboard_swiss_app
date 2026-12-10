import { MaterialCommunityIcons } from '@expo/vector-icons';
import React, { useMemo, useRef, useState } from 'react';
import {
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';

import { KeyboardPalette } from '@/constants/keyboardTheme';
import {
  AIRTIME_TIERS,
  DATA_BUNDLES,
  formatVtuChatMessage,
  NETWORK_PROVIDERS,
} from '@/services/airtimeService';
import { DataBundle, NetworkProviderId } from '@/types/keyboard';

interface AirtimeDataPanelProps {
  palette: KeyboardPalette;
  onInsertToChat: (text: string) => void;
  onBackToKeyboard: () => void;
}

const RECENT_NUMBERS = ['0816 6411 207', '0803 456 7890', '0809 876 5432'];

export function AirtimeDataPanel({
  palette,
  onInsertToChat,
  onBackToKeyboard,
}: AirtimeDataPanelProps) {
  const [mode, setMode] = useState<'airtime' | 'data'>('airtime');
  const [network, setNetwork] = useState<NetworkProviderId>('mtn');
  const [showNetworkPicker, setShowNetworkPicker] = useState(false);
  const [showNumberPicker, setShowNumberPicker] = useState(false);
  const [showHistory, setShowHistory] = useState(false);

  const [phone, setPhone] = useState('0816 6411 207');
  const [selectedAmount, setSelectedAmount] = useState<number>(1000);
  const [customAmount, setCustomAmount] = useState('');
  const [useVoucher, setUseVoucher] = useState(false);
  const [selectedBundle, setSelectedBundle] = useState<DataBundle | null>(
    DATA_BUNDLES[0],
  );
  const [historyList, setHistoryList] = useState<
    { id: string; summary: string; time: string }[]
  >([
    {
      id: 'h-1',
      summary: '₦1,000 MTN Airtime → 0816 6411 207',
      time: 'Today, 14:10',
    },
    {
      id: 'h-2',
      summary: '₦1,500 Airtel 5GB Data → 0803 456 7890',
      time: 'Yesterday',
    },
  ]);
  const [simulatedReceipt, setSimulatedReceipt] = useState<string | null>(null);
  const [payStep, setPayStep] = useState<'form' | 'confirm' | 'pin'>('form');
  const [pinDigits, setPinDigits] = useState('');
  const payRefCounter = useRef(0);

  const activeProvider =
    NETWORK_PROVIDERS.find((p) => p.id === network) ?? NETWORK_PROVIDERS[0];

  const bundlesForNetwork = useMemo(
    () => DATA_BUNDLES.filter((b) => b.network === network),
    [network],
  );

  const activeBundle =
    bundlesForNetwork.find((b) => b.id === selectedBundle?.id) ??
    bundlesForNetwork[0];

  const customDigits = customAmount.replace(/[^0-9]/g, '');
  const hasCustomAmount = customDigits.length > 0;

  const effectiveAirtimeAmount = useMemo(() => {
    const parsed = parseInt(customDigits, 10);
    return !Number.isNaN(parsed) && parsed > 0 ? parsed : selectedAmount;
  }, [customDigits, selectedAmount]);

  const finalPayAmount =
    mode === 'airtime'
      ? Math.max(0, effectiveAirtimeAmount - (useVoucher ? 70 : 0))
      : activeBundle?.priceNaira ?? 0;

  const customAmountValid =
    !hasCustomAmount || effectiveAirtimeAmount >= 100;

  const canPay =
    phone.replace(/\D/g, '').length >= 10 &&
    (mode === 'airtime'
      ? customAmountValid && (hasCustomAmount || effectiveAirtimeAmount >= 50)
      : Boolean(activeBundle));

  const completePayment = (ref: string) => {
    const itemDesc =
      mode === 'airtime'
        ? `₦${effectiveAirtimeAmount.toLocaleString('en-NG')} ${activeProvider.name} Airtime`
        : `${activeProvider.name} ${activeBundle?.size ?? ''} Data`;
    const discountNote =
      mode === 'airtime' && useVoucher ? ' (₦70 Voucher Applied)' : '';
    const receipt = `✅ Top-Up Successful\n${itemDesc}${discountNote}\nRecipient: ${phone}\nPaid: ₦${finalPayAmount.toLocaleString('en-NG')}\nRef: ${ref}`;

    setHistoryList((prev) => [
      { id: ref, summary: `${itemDesc} → ${phone}`, time: 'Just now' },
      ...prev,
    ]);
    setSimulatedReceipt(receipt);
    setPayStep('form');
    setPinDigits('');
  };

  const handlePay = () => {
    if (!canPay) return;
    setPinDigits('');
    setPayStep('confirm');
  };

  const handleConfirmPay = () => {
    setPinDigits('');
    setPayStep('pin');
  };

  const handlePinPress = (digit: string) => {
    if (pinDigits.length >= 4) return;
    const next = pinDigits + digit;
    setPinDigits(next);
    if (next.length === 4) {
      payRefCounter.current += 1;
      const ref = `VTU-${String(payRefCounter.current).padStart(6, '0')}`;
      setTimeout(() => completePayment(ref), 250);
    }
  };

  const handlePinBackspace = () => {
    setPinDigits((prev) => prev.slice(0, -1));
  };

  const handleInsertQuote = () => {
    const msg = formatVtuChatMessage({
      mode,
      networkName: activeProvider.name,
      phone: phone.trim(),
      amountNaira: finalPayAmount,
      bundleLabel: activeBundle
        ? `${activeBundle.size} (${activeBundle.validity})`
        : undefined,
    });
    onInsertToChat(msg);
    onBackToKeyboard();
  };

  return (
    <View style={[styles.container, { backgroundColor: palette.screenBg }]}>
      {/* Top Bar (< Airtime | History) */}
      <View
        style={[
          styles.topHeader,
          { backgroundColor: palette.headerBg },
        ]}>
        <View style={styles.headerLeft}>
          <Pressable
            onPress={onBackToKeyboard}
            hitSlop={10}
            accessibilityLabel="Back to keyboard"
            style={styles.backIconBtn}>
            <MaterialCommunityIcons
              name="chevron-left"
              size={24}
              color={palette.textPrimary}
            />
          </Pressable>
          <Text style={[styles.headerTitle, { color: palette.textPrimary }]}>
            {mode === 'airtime' ? 'Airtime' : 'Data Bundles'}
          </Text>
        </View>

        <Pressable
          onPress={() => {
            if (payStep !== 'form') {
              setPayStep('form');
              setPinDigits('');
              return;
            }
            setShowHistory((prev) => !prev);
          }}
          hitSlop={8}>
          <Text style={[styles.historyLink, { color: palette.accent }]}>
            {payStep !== 'form'
              ? 'Back'
              : showHistory
                ? 'Top up'
                : 'History'}
          </Text>
        </Pressable>
      </View>

      {payStep === 'confirm' ? (
        <View style={styles.flowScroll}>
          <View
            style={[
              styles.flowCard,
              { backgroundColor: palette.cardBg, borderColor: palette.border },
            ]}>
            <Text style={[styles.flowTitle, { color: palette.textPrimary }]}>
              Confirm Top-Up
            </Text>
            <Text style={[styles.flowSubtitle, { color: palette.textMuted }]}>
              Review details before entering your PIN
            </Text>

            <View
              style={[
                styles.flowRow,
                { borderBottomColor: palette.border },
              ]}>
              <Text style={[styles.flowLabel, { color: palette.textMuted }]}>
                Type
              </Text>
              <Text style={[styles.flowValue, { color: palette.textPrimary }]}>
                {mode === 'airtime' ? 'Airtime' : 'Data Bundle'}
              </Text>
            </View>
            <View
              style={[
                styles.flowRow,
                { borderBottomColor: palette.border },
              ]}>
              <Text style={[styles.flowLabel, { color: palette.textMuted }]}>
                Network
              </Text>
              <Text style={[styles.flowValue, { color: palette.textPrimary }]}>
                {activeProvider.name}
              </Text>
            </View>
            <View
              style={[
                styles.flowRow,
                { borderBottomColor: palette.border },
              ]}>
              <Text style={[styles.flowLabel, { color: palette.textMuted }]}>
                Recipient
              </Text>
              <Text style={[styles.flowValue, { color: palette.textPrimary }]}>
                {phone}
              </Text>
            </View>
            {mode === 'airtime' ? (
              <View
                style={[
                  styles.flowRow,
                  { borderBottomColor: palette.border },
                ]}>
                <Text style={[styles.flowLabel, { color: palette.textMuted }]}>
                  Amount
                </Text>
                <Text style={[styles.flowValue, { color: palette.textPrimary }]}>
                  ₦{effectiveAirtimeAmount.toLocaleString('en-NG')}
                </Text>
              </View>
            ) : (
              <View
                style={[
                  styles.flowRow,
                  { borderBottomColor: palette.border },
                ]}>
                <Text style={[styles.flowLabel, { color: palette.textMuted }]}>
                  Plan
                </Text>
                <Text style={[styles.flowValue, { color: palette.textPrimary }]}>
                  {activeBundle?.size} ({activeBundle?.validity})
                </Text>
              </View>
            )}
            {mode === 'airtime' && useVoucher ? (
              <View
                style={[
                  styles.flowRow,
                  { borderBottomColor: palette.border },
                ]}>
                <Text style={[styles.flowLabel, { color: palette.textMuted }]}>
                  Voucher
                </Text>
                <Text style={[styles.flowValue, { color: palette.accent }]}>
                  -₦70 Applied
                </Text>
              </View>
            ) : null}
            <View style={[styles.flowRow, { borderBottomWidth: 0 }]}>
              <Text style={[styles.flowLabel, { color: palette.textMuted }]}>
                You Pay
              </Text>
              <Text
                style={[
                  styles.flowTotal,
                  { color: palette.accent },
                ]}>
                ₦{finalPayAmount.toLocaleString('en-NG')}
              </Text>
            </View>
          </View>

          <Pressable
            onPress={handleConfirmPay}
            style={({ pressed }) => [
              styles.flowPrimaryBtn,
              {
                backgroundColor: pressed
                  ? palette.accentPressed
                  : palette.accent,
              },
            ]}>
            <Text style={styles.flowPrimaryBtnText}>
              Confirm — Enter PIN
            </Text>
          </Pressable>
          <Pressable
            onPress={() => setPayStep('form')}
            style={styles.flowSecondaryBtn}>
            <Text style={[styles.flowSecondaryBtnText, { color: palette.textMuted }]}>
              Cancel
            </Text>
          </Pressable>
        </View>
      ) : payStep === 'pin' ? (
        <View style={styles.flowScroll}>
          <View
            style={[
              styles.flowCard,
              { backgroundColor: palette.cardBg, borderColor: palette.border },
            ]}>
            <MaterialCommunityIcons
              name="shield-lock-outline"
              size={40}
              color={palette.accent}
              style={styles.pinIcon}
            />
            <Text style={[styles.flowTitle, { color: palette.textPrimary }]}>
              Enter Transaction PIN
            </Text>
            <Text style={[styles.flowSubtitle, { color: palette.textMuted }]}>
              Enter your 4-digit PIN to authorize{' '}
              ₦{finalPayAmount.toLocaleString('en-NG')}
            </Text>

            <View style={styles.pinDotsRow}>
              {[0, 1, 2, 3].map((i) => (
                <View
                  key={i}
                  style={[
                    styles.pinDot,
                    {
                      backgroundColor:
                        i < pinDigits.length
                          ? palette.accent
                          : palette.inputBg,
                      borderColor:
                        i < pinDigits.length
                          ? palette.accent
                          : palette.border,
                    },
                  ]}
                />
              ))}
            </View>
          </View>

          <View style={styles.pinPad}>
            {['1', '2', '3', '4', '5', '6', '7', '8', '9', '', '0', '⌫'].map(
              (key, idx) => {
                if (key === '') {
                  return <View key={`empty-${idx}`} style={styles.pinKeySpacer} />;
                }
                return (
                  <Pressable
                    key={key}
                    onPress={() =>
                      key === '⌫' ? handlePinBackspace() : handlePinPress(key)
                    }
                    style={({ pressed }) => [
                      styles.pinKey,
                      {
                        backgroundColor: pressed
                          ? palette.accentSoft
                          : palette.cardBg,
                        borderColor: palette.border,
                      },
                    ]}>
                    <Text
                      style={[
                        styles.pinKeyText,
                        { color: palette.textPrimary },
                      ]}>
                      {key}
                    </Text>
                  </Pressable>
                );
              },
            )}
          </View>

          <Pressable
            onPress={() => {
              setPayStep('form');
              setPinDigits('');
            }}
            style={styles.flowSecondaryBtn}>
            <Text
              style={[styles.flowSecondaryBtnText, { color: palette.textMuted }]}>
              Cancel
            </Text>
          </Pressable>
        </View>
      ) : showHistory ? (
        <ScrollView
          contentContainerStyle={styles.historyScroll}
          showsVerticalScrollIndicator={false}>
          <Text style={[styles.sectionTitle, { color: palette.textPrimary }]}>
            Recent Top-Ups
          </Text>
          {historyList.map((item) => (
            <Pressable
              key={item.id}
              onPress={() => {
                onInsertToChat(`✅ ${item.summary}`);
                onBackToKeyboard();
              }}
              style={[
                styles.historyCard,
                { backgroundColor: palette.cardBg, borderColor: palette.border },
              ]}>
              <View
                style={[styles.historyIcon, { backgroundColor: palette.accentSoft }]}>
                <MaterialCommunityIcons
                  name="check-circle-outline"
                  size={18}
                  color={palette.accent}
                />
              </View>
              <View style={styles.historyInfo}>
                <Text
                  style={[styles.historySummary, { color: palette.textPrimary }]}>
                  {item.summary}
                </Text>
                <Text style={[styles.historyTime, { color: palette.textMuted }]}>
                  {item.time} • Tap to insert in chat
                </Text>
              </View>
            </Pressable>
          ))}
        </ScrollView>
      ) : (
        <ScrollView
          contentContainerStyle={styles.scroll}
          showsVerticalScrollIndicator={false}>
          {/* Promo Banner (Matches image top card) */}
          <View style={[styles.promoCard, { backgroundColor: '#122219' }]}>
            <View style={styles.promoContent}>
              <Text style={[styles.promoSmall, { color: palette.accent }]}>
                TV Expired?
              </Text>
              <Text style={styles.promoTitle}>
                Bring The Entertainment Back
              </Text>
            </View>
            <View style={[styles.promoDot, { backgroundColor: palette.accent }]} />
          </View>

          {/* Network + Phone Number Input Bar */}
          <View
            style={[
              styles.phoneBar,
              {
                backgroundColor: palette.cardBg,
                borderBottomColor: palette.border,
              },
            ]}>
            <Pressable
              onPress={() => {
                setShowNetworkPicker((prev) => !prev);
                setShowNumberPicker(false);
              }}
              style={styles.networkBtn}>
              <View
                style={[
                  styles.networkCircle,
                  { backgroundColor: activeProvider.color },
                ]}>
                <Text style={styles.networkCircleText}>
                  {activeProvider.shortCode}
                </Text>
              </View>
              <MaterialCommunityIcons
                name="menu-down"
                size={18}
                color={palette.textMuted}
              />
            </Pressable>

            <TextInput
              value={phone}
              onChangeText={setPhone}
              keyboardType="phone-pad"
              placeholder="0800 000 0000"
              placeholderTextColor={palette.textMuted}
              style={[styles.phoneTextInput, { color: palette.textPrimary }]}
            />

            <Pressable
              onPress={() => {
                setShowNumberPicker((prev) => !prev);
                setShowNetworkPicker(false);
              }}
              hitSlop={8}
              style={styles.caretBtn}>
              <MaterialCommunityIcons
                name="chevron-down"
                size={20}
                color={palette.textMuted}
              />
            </Pressable>

            <Pressable
              onPress={() => setShowNumberPicker((prev) => !prev)}
              style={[
                styles.contactCircle,
                { backgroundColor: palette.accent },
              ]}>
              <MaterialCommunityIcons
                name="account"
                size={18}
                color="#FFFFFF"
              />
            </Pressable>
          </View>

          {/* Optional Network Picker Drawer */}
          {showNetworkPicker ? (
            <View
              style={[
                styles.dropdownRow,
                { backgroundColor: palette.cardBg, borderColor: palette.border },
              ]}>
              {NETWORK_PROVIDERS.map((prov) => {
                const active = prov.id === network;
                return (
                  <Pressable
                    key={prov.id}
                    onPress={() => {
                      setNetwork(prov.id);
                      setShowNetworkPicker(false);
                    }}
                    style={[
                      styles.dropdownPill,
                      {
                        backgroundColor: active
                          ? palette.accentSoft
                          : palette.inputBg,
                        borderColor: active ? palette.accent : palette.border,
                      },
                    ]}>
                    <View
                      style={[
                        styles.miniDot,
                        { backgroundColor: prov.color },
                      ]}
                    />
                    <Text
                      style={[
                        styles.dropdownPillText,
                        {
                          color: active ? palette.accent : palette.textPrimary,
                        },
                      ]}>
                      {prov.name}
                    </Text>
                  </Pressable>
                );
              })}
            </View>
          ) : null}

          {/* Optional Recent Customer Numbers Drawer */}
          {showNumberPicker ? (
            <View
              style={[
                styles.dropdownRow,
                { backgroundColor: palette.cardBg, borderColor: palette.border },
              ]}>
              {RECENT_NUMBERS.map((num) => (
                <Pressable
                  key={num}
                  onPress={() => {
                    setPhone(num);
                    setShowNumberPicker(false);
                  }}
                  style={[
                    styles.dropdownPill,
                    {
                      backgroundColor:
                        phone === num ? palette.accentSoft : palette.inputBg,
                      borderColor:
                        phone === num ? palette.accent : palette.border,
                    },
                  ]}>
                  <Text
                    style={[
                      styles.dropdownPillText,
                      { color: palette.textPrimary },
                    ]}>
                    {num}
                  </Text>
                </Pressable>
              ))}
            </View>
          ) : null}

          {/* Emerald USSD Banner Strip */}
          <View
            style={[
              styles.ussdBanner,
              { backgroundColor: palette.accentSoft, borderColor: palette.accent },
            ]}>
            <View>
              <Text style={[styles.ussdSub, { color: palette.textPrimary }]}>
                Low on Airtime?
              </Text>
              <Text style={[styles.ussdBold, { color: palette.textPrimary }]}>
                Simply Dial
              </Text>
            </View>
            <View style={styles.ussdCodePill}>
              <Text style={styles.ussdCodeText}>*955*3*amount#</Text>
            </View>
          </View>

          {/* Main Top Up White/Dark Card */}
          <View
            style={[
              styles.topUpCard,
              { backgroundColor: palette.cardBg, borderColor: palette.border },
            ]}>
            {/* Top up header + Airtime/Data switcher */}
            <View style={styles.topUpHeader}>
              <Text style={[styles.topUpTitle, { color: palette.textPrimary }]}>
                Top up
              </Text>
              <View
                style={[
                  styles.modeSwitch,
                  { backgroundColor: palette.inputBg, borderColor: palette.border },
                ]}>
                {(['airtime', 'data'] as const).map((tab) => {
                  const active = mode === tab;
                  return (
                    <Pressable
                      key={tab}
                      onPress={() => {
                        setMode(tab);
                        setSimulatedReceipt(null);
                      }}
                      style={[
                        styles.modeBtn,
                        active && { backgroundColor: palette.accent },
                      ]}>
                      <Text
                        style={[
                          styles.modeBtnText,
                          {
                            color: active
                              ? palette.accentText
                              : palette.textSecondary,
                          },
                        ]}>
                        {tab === 'airtime' ? 'Airtime' : 'Data'}
                      </Text>
                    </Pressable>
                  );
                })}
              </View>
            </View>

            {/* Super Value Pack / Instant Discount Card */}
            <Pressable
              onPress={() => setUseVoucher((prev) => !prev)}
              style={[
                styles.valuePackWrap,
                {
                  backgroundColor: palette.accentSoft,
                  borderColor: useVoucher ? palette.accent : 'transparent',
                },
              ]}>
              <Text style={[styles.valuePackHeading, { color: palette.accent }]}>
                Super Value Pack
              </Text>
              <View
                style={[
                  styles.voucherCard,
                  { backgroundColor: palette.cardBg, borderColor: palette.border },
                ]}>
                <View
                  style={[
                    styles.discountBadge,
                    { backgroundColor: palette.accent },
                  ]}>
                  <Text style={styles.discountBadgeText}>Instant discount</Text>
                </View>

                <View style={styles.voucherBody}>
                  <MaterialCommunityIcons
                    name={
                      useVoucher
                        ? 'check-circle'
                        : 'checkbox-blank-circle-outline'
                    }
                    size={20}
                    color={useVoucher ? palette.accent : palette.textMuted}
                  />
                  <View style={styles.voucherTextCol}>
                    <Text
                      numberOfLines={1}
                      style={[
                        styles.voucherTitle,
                        { color: palette.textPrimary },
                      ]}>
                      Airtime Voucher Package
                    </Text>
                    <Text
                      numberOfLines={1}
                      style={[styles.voucherSub, { color: palette.textMuted }]}>
                      Airtimex6 Datax1 Bundle • Total 8 &gt;
                    </Text>
                  </View>

                  <View style={styles.voucherRight}>
                    <Text
                      style={[styles.useNowText, { color: palette.accent }]}>
                      {useVoucher ? 'Applied' : 'Use now'}
                    </Text>
                    <Text
                      style={[styles.offAmountText, { color: palette.accent }]}>
                      ₦70 Off
                    </Text>
                  </View>
                </View>
              </View>
            </Pressable>

            {mode === 'airtime' ? (
              <>
                {/* 3x2 Cashback Amount Grid */}
                <View style={styles.tierGrid}>
                  {AIRTIME_TIERS.map((tier) => {
                    const active =
                      !customAmount && selectedAmount === tier.amount;
                    return (
                      <Pressable
                        key={tier.amount}
                        onPress={() => {
                          setSelectedAmount(tier.amount);
                          setCustomAmount('');
                        }}
                        style={[
                          styles.tierCard,
                          {
                            backgroundColor: active
                              ? palette.accentSoft
                              : palette.inputBg,
                            borderColor: active
                              ? palette.accent
                              : palette.border,
                          },
                        ]}>
                        <Text
                          style={[
                            styles.tierAmount,
                            { color: palette.textPrimary },
                          ]}>
                          ₦{tier.amount.toLocaleString('en-NG')}
                        </Text>
                        <Text
                          numberOfLines={1}
                          style={[
                            styles.tierCashback,
                            { color: palette.accent },
                          ]}>
                          {tier.cashback}
                        </Text>
                      </Pressable>
                    );
                  })}
                </View>

                {/* Bottom Custom Amount + Pay Pill Button */}
                <View
                  style={[
                    styles.payRow,
                    { borderTopColor: palette.border },
                  ]}>
                  <View style={styles.customInputWrap}>
                    <Text
                      style={[
                        styles.customNaira,
                        { color: palette.textPrimary },
                      ]}>
                      ₦
                    </Text>
                    <TextInput
                      value={customAmount}
                      onChangeText={setCustomAmount}
                      keyboardType="numeric"
                      placeholder="100-500,000"
                      placeholderTextColor={palette.textMuted}
                      style={[
                        styles.customInput,
                        { color: palette.textPrimary },
                      ]}
                    />
                  </View>

                  <Pressable
                    onPress={handlePay}
                    disabled={!canPay}
                    style={({ pressed }) => [
                      styles.payPillBtn,
                      {
                        backgroundColor: !canPay
                          ? palette.accentSoft
                          : pressed
                            ? palette.accentPressed
                            : palette.accent,
                      },
                    ]}>
                    <Text
                      style={[
                        styles.payPillText,
                        {
                          color: canPay ? '#FFFFFF' : palette.accent,
                        },
                      ]}>
                      Pay
                    </Text>
                  </Pressable>
                </View>
              </>
            ) : (
              <>
                {/* Data Bundles Grid */}
                <View style={styles.bundleGrid}>
                  {bundlesForNetwork.map((bundle) => {
                    const active = activeBundle?.id === bundle.id;
                    return (
                      <Pressable
                        key={bundle.id}
                        onPress={() => setSelectedBundle(bundle)}
                        style={[
                          styles.bundleCard,
                          {
                            backgroundColor: active
                              ? palette.accentSoft
                              : palette.inputBg,
                            borderColor: active
                              ? palette.accent
                              : palette.border,
                          },
                        ]}>
                        <Text
                          style={[
                            styles.bundleSize,
                            { color: palette.textPrimary },
                          ]}>
                          {bundle.size}
                        </Text>
                        <Text
                          style={[
                            styles.bundleValidity,
                            { color: palette.textMuted },
                          ]}>
                          {bundle.validity}
                        </Text>
                        <Text
                          style={[
                            styles.bundlePrice,
                            { color: palette.accent },
                          ]}>
                          ₦{bundle.priceNaira.toLocaleString('en-NG')}
                        </Text>
                      </Pressable>
                    );
                  })}
                </View>

                <Pressable
                  onPress={handlePay}
                  disabled={!canPay}
                  style={[
                    styles.fullPayBtn,
                    { backgroundColor: palette.accent },
                  ]}>
                  <Text style={styles.fullPayBtnText}>
                    Pay ₦{finalPayAmount.toLocaleString('en-NG')}
                  </Text>
                </Pressable>
              </>
            )}
          </View>

          {simulatedReceipt ? (
            <View
              style={[
                styles.receiptCard,
                {
                  backgroundColor: palette.accentSoft,
                  borderColor: palette.accent,
                },
              ]}>
              <Text style={[styles.receiptText, { color: palette.textPrimary }]}>
                {simulatedReceipt}
              </Text>
              <Pressable
                onPress={() => {
                  onInsertToChat(simulatedReceipt);
                  onBackToKeyboard();
                }}
                style={[styles.receiptBtn, { backgroundColor: palette.accent }]}>
                <Text style={styles.receiptBtnText}>Send Receipt to Chat</Text>
              </Pressable>
            </View>
          ) : null}

          <Pressable
            onPress={handleInsertQuote}
            style={[
              styles.quoteLinkBtn,
              { borderColor: palette.border, backgroundColor: palette.cardBg },
            ]}>
            <MaterialCommunityIcons
              name="message-text-outline"
              size={16}
              color={palette.accent}
            />
            <Text style={[styles.quoteLinkText, { color: palette.accent }]}>
              Insert Top-Up Quote into Chat
            </Text>
          </Pressable>
        </ScrollView>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    width: '100%',
  },
  topHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 12,
    paddingVertical: 10,
  },
  headerLeft: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
  },
  backIconBtn: {
    padding: 4,
  },
  headerTitle: {
    fontSize: 17,
    fontWeight: '700',
  },
  historyLink: {
    fontSize: 14,
    fontWeight: '600',
  },
  scroll: {
    padding: 12,
    gap: 10,
    paddingBottom: 28,
  },
  flowScroll: {
    flex: 1,
    padding: 16,
    gap: 14,
    justifyContent: 'center',
  },
  flowCard: {
    borderRadius: 14,
    borderWidth: 1,
    padding: 16,
    gap: 4,
  },
  flowTitle: {
    fontSize: 18,
    fontWeight: '800',
    textAlign: 'center',
  },
  flowSubtitle: {
    fontSize: 13,
    textAlign: 'center',
    marginBottom: 12,
    lineHeight: 18,
  },
  flowRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    paddingVertical: 10,
    borderBottomWidth: StyleSheet.hairlineWidth,
  },
  flowLabel: {
    fontSize: 13,
    fontWeight: '600',
  },
  flowValue: {
    fontSize: 14,
    fontWeight: '700',
    textAlign: 'right',
    flexShrink: 1,
    marginLeft: 12,
  },
  flowTotal: {
    fontSize: 20,
    fontWeight: '900',
  },
  flowPrimaryBtn: {
    paddingVertical: 14,
    borderRadius: 12,
    alignItems: 'center',
  },
  flowPrimaryBtnText: {
    color: '#FFFFFF',
    fontSize: 15,
    fontWeight: '800',
  },
  flowSecondaryBtn: {
    paddingVertical: 10,
    alignItems: 'center',
  },
  flowSecondaryBtnText: {
    fontSize: 14,
    fontWeight: '600',
  },
  pinIcon: {
    alignSelf: 'center',
    marginBottom: 8,
  },
  pinDotsRow: {
    flexDirection: 'row',
    justifyContent: 'center',
    gap: 14,
    marginTop: 16,
    marginBottom: 8,
  },
  pinDot: {
    width: 16,
    height: 16,
    borderRadius: 8,
    borderWidth: 2,
  },
  pinPad: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    justifyContent: 'center',
    gap: 10,
  },
  pinKey: {
    width: '30%',
    maxWidth: 100,
    aspectRatio: 1.6,
    borderRadius: 12,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  pinKeySpacer: {
    width: '30%',
    maxWidth: 100,
    aspectRatio: 1.6,
  },
  pinKeyText: {
    fontSize: 22,
    fontWeight: '700',
  },
  promoCard: {
    borderRadius: 12,
    paddingHorizontal: 16,
    paddingVertical: 14,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  promoContent: {
    gap: 2,
  },
  promoSmall: {
    fontSize: 12,
    fontWeight: '700',
  },
  promoTitle: {
    fontSize: 14.5,
    fontWeight: '700',
    color: '#FFFFFF',
  },
  promoDot: {
    width: 8,
    height: 8,
    borderRadius: 4,
  },
  phoneBar: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 10,
    paddingVertical: 8,
    borderRadius: 12,
    borderBottomWidth: StyleSheet.hairlineWidth,
    gap: 8,
  },
  networkBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 2,
  },
  networkCircle: {
    width: 30,
    height: 30,
    borderRadius: 15,
    alignItems: 'center',
    justifyContent: 'center',
  },
  networkCircleText: {
    fontSize: 9,
    fontWeight: '900',
    color: '#111827',
  },
  phoneTextInput: {
    flex: 1,
    fontSize: 18,
    fontWeight: '600',
    letterSpacing: 0.4,
    paddingVertical: 2,
  },
  caretBtn: {
    padding: 4,
  },
  contactCircle: {
    width: 30,
    height: 30,
    borderRadius: 15,
    alignItems: 'center',
    justifyContent: 'center',
  },
  dropdownRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 7,
    padding: 10,
    borderRadius: 10,
    borderWidth: 1,
  },
  dropdownPill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 14,
    borderWidth: 1,
  },
  miniDot: {
    width: 8,
    height: 8,
    borderRadius: 4,
  },
  dropdownPillText: {
    fontSize: 12,
    fontWeight: '700',
  },
  ussdBanner: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 14,
    paddingVertical: 9,
    borderRadius: 10,
    borderWidth: 1,
  },
  ussdSub: {
    fontSize: 11,
    fontWeight: '600',
  },
  ussdBold: {
    fontSize: 15,
    fontWeight: '800',
  },
  ussdCodePill: {
    backgroundColor: '#1E1B4B',
    paddingHorizontal: 12,
    paddingVertical: 6,
    borderRadius: 14,
  },
  ussdCodeText: {
    color: '#FFFFFF',
    fontSize: 13,
    fontWeight: '800',
  },
  topUpCard: {
    borderRadius: 14,
    borderWidth: 1,
    padding: 12,
    gap: 12,
  },
  topUpHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  topUpTitle: {
    fontSize: 15.5,
    fontWeight: '800',
  },
  modeSwitch: {
    flexDirection: 'row',
    padding: 3,
    borderRadius: 10,
    borderWidth: 1,
    gap: 3,
  },
  modeBtn: {
    paddingHorizontal: 12,
    paddingVertical: 5,
    borderRadius: 7,
  },
  modeBtnText: {
    fontSize: 12,
    fontWeight: '700',
  },
  valuePackWrap: {
    borderRadius: 12,
    borderWidth: 1,
    padding: 10,
    gap: 8,
  },
  valuePackHeading: {
    fontSize: 13.5,
    fontWeight: '800',
  },
  voucherCard: {
    borderRadius: 10,
    borderWidth: 1,
    overflow: 'hidden',
  },
  discountBadge: {
    alignSelf: 'flex-start',
    paddingHorizontal: 8,
    paddingVertical: 2.5,
    borderBottomRightRadius: 8,
  },
  discountBadgeText: {
    color: '#FFFFFF',
    fontSize: 10,
    fontWeight: '700',
  },
  voucherBody: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 10,
    paddingVertical: 9,
    gap: 8,
  },
  voucherTextCol: {
    flex: 1,
    gap: 2,
  },
  voucherTitle: {
    fontSize: 12.5,
    fontWeight: '700',
  },
  voucherSub: {
    fontSize: 10.5,
  },
  voucherRight: {
    alignItems: 'flex-end',
    gap: 1,
  },
  useNowText: {
    fontSize: 11,
    fontWeight: '700',
  },
  offAmountText: {
    fontSize: 13,
    fontWeight: '800',
  },
  tierGrid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 10,
  },
  tierCard: {
    width: '31.5%',
    borderRadius: 12,
    borderWidth: 1,
    paddingVertical: 18,
    paddingHorizontal: 6,
    alignItems: 'center',
    justifyContent: 'center',
    gap: 6,
    minHeight: 78,
  },
  tierAmount: {
    fontSize: 17,
    fontWeight: '800',
  },
  tierCashback: {
    fontSize: 10.5,
    fontWeight: '700',
  },
  payRow: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingTop: 10,
    borderTopWidth: StyleSheet.hairlineWidth,
    gap: 10,
  },
  customInputWrap: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
  },
  customNaira: {
    fontSize: 17,
    fontWeight: '700',
  },
  customInput: {
    flex: 1,
    fontSize: 17,
    fontWeight: '600',
    paddingVertical: 4,
  },
  payPillBtn: {
    paddingHorizontal: 28,
    paddingVertical: 10,
    borderRadius: 20,
    alignItems: 'center',
    justifyContent: 'center',
  },
  payPillText: {
    fontSize: 14,
    fontWeight: '800',
  },
  bundleGrid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 8,
  },
  bundleCard: {
    width: '48.6%',
    padding: 12,
    borderRadius: 10,
    borderWidth: 1,
    gap: 3,
  },
  bundleSize: {
    fontSize: 15,
    fontWeight: '800',
  },
  bundleValidity: {
    fontSize: 11.5,
  },
  bundlePrice: {
    fontSize: 14,
    fontWeight: '800',
    marginTop: 2,
  },
  fullPayBtn: {
    paddingVertical: 12,
    borderRadius: 10,
    alignItems: 'center',
  },
  fullPayBtnText: {
    color: '#FFFFFF',
    fontSize: 14,
    fontWeight: '800',
  },
  receiptCard: {
    borderRadius: 12,
    borderWidth: 1,
    padding: 12,
    gap: 10,
  },
  receiptText: {
    fontSize: 13,
    lineHeight: 19,
    fontWeight: '500',
  },
  receiptBtn: {
    paddingVertical: 10,
    borderRadius: 9,
    alignItems: 'center',
  },
  receiptBtnText: {
    color: '#FFFFFF',
    fontSize: 13,
    fontWeight: '700',
  },
  quoteLinkBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 7,
    paddingVertical: 11,
    borderRadius: 10,
    borderWidth: 1,
  },
  quoteLinkText: {
    fontSize: 13,
    fontWeight: '700',
  },
  historyScroll: {
    padding: 14,
    gap: 10,
  },
  sectionTitle: {
    fontSize: 15,
    fontWeight: '800',
  },
  historyCard: {
    flexDirection: 'row',
    alignItems: 'center',
    padding: 12,
    borderRadius: 10,
    borderWidth: 1,
    gap: 10,
  },
  historyIcon: {
    width: 36,
    height: 36,
    borderRadius: 18,
    alignItems: 'center',
    justifyContent: 'center',
  },
  historyInfo: {
    flex: 1,
    gap: 2,
  },
  historySummary: {
    fontSize: 13,
    fontWeight: '700',
  },
  historyTime: {
    fontSize: 11.5,
  },
});
