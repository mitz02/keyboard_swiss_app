import { MaterialCommunityIcons } from '@expo/vector-icons';
import * as ImagePicker from 'expo-image-picker';
import React, { useCallback, useEffect, useState } from 'react';
import {
  AppState,
  Image,
  Modal,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { KeyboardPalette } from '@/constants/keyboardTheme';
import {
  getNativeKeyboardStatus,
  NativeKeyboardStatus,
  openAndroidKeyboardPicker,
  openAndroidKeyboardSettings,
} from '@/services/nativeKeyboardBridge';

const ILLUSTRATION_1 = require('../../../assets/images/onboarding_keyboard_1.jpg');
const ILLUSTRATION_2 = require('../../../assets/images/onboarding_keyboard_2.jpg');

interface StarterOnboardingModalProps {
  visible: boolean;
  palette: KeyboardPalette;
  onComplete: () => void;
}

export function StarterOnboardingModal({
  visible,
  palette,
  onComplete,
}: StarterOnboardingModalProps) {
  const [step, setStep] = useState<0 | 1 | 2>(0);
  const [imeStatus, setImeStatus] = useState<NativeKeyboardStatus>({
    isAvailable: false,
    isEnabled: false,
    isDefault: false,
    imeId: 'com.korakey.vendorassistant/.ime.KoraKeyInputMethodService',
  });
  const [mediaGranted, setMediaGranted] = useState(false);

  const refreshStatuses = useCallback(async () => {
    const status = await getNativeKeyboardStatus();
    setImeStatus(status);
    try {
      const perm = await ImagePicker.getMediaLibraryPermissionsAsync();
      setMediaGranted(perm.granted);
    } catch {
      // Non-fatal
    }
  }, []);

  useEffect(() => {
    if (!visible) return;
    let mounted = true;
    void getNativeKeyboardStatus().then((status) => {
      if (mounted) setImeStatus(status);
    });
    void ImagePicker.getMediaLibraryPermissionsAsync()
      .then((perm) => {
        if (mounted) setMediaGranted(perm.granted);
      })
      .catch(() => {});

    const sub = AppState.addEventListener('change', (state) => {
      if (state === 'active') {
        void refreshStatuses();
      }
    });
    return () => {
      mounted = false;
      sub.remove();
    };
  }, [visible, refreshStatuses]);

  const handleRequestMediaPermission = async () => {
    try {
      const res = await ImagePicker.requestMediaLibraryPermissionsAsync();
      setMediaGranted(res.granted);
    } catch {
      // Non-fatal
    }
  };

  // Match the keyboard color concept (deep obsidian-slate + emerald #25C16F)
  const bg = '#0E1114';
  const card = '#161B21';
  const border = 'rgba(37, 193, 111, 0.25)';
  const accent = palette.accent || '#25C16F';

  return (
    <Modal
      visible={visible}
      animationType="fade"
      presentationStyle="fullScreen"
      onRequestClose={onComplete}>
      <SafeAreaView
        edges={['top', 'bottom', 'left', 'right']}
        style={[styles.safe, { backgroundColor: bg }]}>
        {/* Top Skip + Close */}
        <View style={styles.topBar}>
          <Text style={[styles.brandTag, { color: accent }]}>KORAKEY</Text>
          <View style={styles.topBarRight}>
            {step < 2 ? (
              <Pressable onPress={() => setStep(2)} hitSlop={10}>
                <Text style={styles.skipText}>Skip to Setup</Text>
              </Pressable>
            ) : (
              <Pressable onPress={onComplete} hitSlop={10}>
                <Text style={styles.skipText}>Skip</Text>
              </Pressable>
            )}
            <Pressable
              onPress={onComplete}
              hitSlop={10}
              accessibilityLabel="Close"
              style={({ pressed }) => [
                styles.closeBtn,
                pressed && styles.closeBtnPressed,
              ]}>
              <MaterialCommunityIcons name="close" size={18} color="#94A3B8" />
            </Pressable>
          </View>
        </View>

        {step === 0 ? (
          <View style={styles.slideContainer}>
            <View style={styles.illustrationWrap}>
              <Image
                source={ILLUSTRATION_1}
                resizeMode="contain"
                style={styles.illustration}
              />
            </View>
            <View style={styles.copyWrap}>
              <Text style={styles.slideTitle}>
                Smart Typing,{'\n'}Made for Speed
              </Text>
              <Text style={styles.slideSubtitle}>
                We are happy to see you here! Enjoy intelligent next-word
                predictions, Nigerian English &amp; Pidgin support, and custom
                neon &amp; glass themes.
              </Text>
            </View>
          </View>
        ) : step === 1 ? (
          <View style={styles.slideContainer}>
            <View style={styles.illustrationWrap}>
              <Image
                source={ILLUSTRATION_2}
                resizeMode="contain"
                style={styles.illustration}
              />
            </View>
            <View style={styles.copyWrap}>
              <Text style={styles.slideTitle}>
                Your Entire Business{'\n'}Inside Your Keyboard
              </Text>
              <Text style={styles.slideSubtitle}>
                Share product photos to WhatsApp, generate branded receipts,
                track stock &amp; customer debts, and reply faster without
                leaving your chat.
              </Text>
            </View>
          </View>
        ) : (
          <ScrollView
            contentContainerStyle={styles.setupScroll}
            showsVerticalScrollIndicator={false}>
            <View style={styles.setupHeader}>
              <Text style={styles.setupTitle}>Enable &amp; Permissions</Text>
              <Text style={styles.setupSubtitle}>
                Complete these quick Android steps so KoraKey works across all
                your apps.
              </Text>
            </View>

            {/* Step 1: Enable System Keyboard */}
            <View
              style={[
                styles.stepCard,
                {
                  backgroundColor: card,
                  borderColor: imeStatus.isEnabled ? accent : border,
                },
              ]}>
              <View style={styles.stepHeader}>
                <View
                  style={[
                    styles.stepNum,
                    {
                      backgroundColor: imeStatus.isEnabled
                        ? accent
                        : 'rgba(37, 193, 111, 0.16)',
                    },
                  ]}>
                  <Text
                    style={[
                      styles.stepNumText,
                      { color: imeStatus.isEnabled ? '#FFFFFF' : accent },
                    ]}>
                    {imeStatus.isEnabled ? '✓' : '1'}
                  </Text>
                </View>
                <View style={styles.stepInfo}>
                  <Text style={styles.stepTitle}>
                    Enable KoraKey on Android
                  </Text>
                  <Text style={styles.stepDesc}>
                    Allow KoraKey in your device keyboard settings so it can run
                    in WhatsApp, Instagram &amp; Messages.
                  </Text>
                </View>
              </View>
              <Pressable
                onPress={() => void openAndroidKeyboardSettings()}
                style={[
                  styles.stepBtn,
                  {
                    backgroundColor: imeStatus.isEnabled
                      ? 'rgba(37, 193, 111, 0.16)'
                      : accent,
                  },
                ]}>
                <Text
                  style={[
                    styles.stepBtnText,
                    { color: imeStatus.isEnabled ? accent : '#FFFFFF' },
                  ]}>
                  {imeStatus.isEnabled
                    ? 'Enabled in Settings ✓'
                    : Platform.OS === 'android'
                      ? 'Open Keyboard Settings'
                      : 'Android Device Only'}
                </Text>
              </Pressable>
            </View>

            {/* Step 2: Set as Default */}
            <View
              style={[
                styles.stepCard,
                {
                  backgroundColor: card,
                  borderColor: imeStatus.isDefault ? accent : border,
                },
              ]}>
              <View style={styles.stepHeader}>
                <View
                  style={[
                    styles.stepNum,
                    {
                      backgroundColor: imeStatus.isDefault
                        ? accent
                        : 'rgba(37, 193, 111, 0.16)',
                    },
                  ]}>
                  <Text
                    style={[
                      styles.stepNumText,
                      { color: imeStatus.isDefault ? '#FFFFFF' : accent },
                    ]}>
                    {imeStatus.isDefault ? '✓' : '2'}
                  </Text>
                </View>
                <View style={styles.stepInfo}>
                  <Text style={styles.stepTitle}>Switch to KoraKey</Text>
                  <Text style={styles.stepDesc}>
                    Select KoraKey as your active default keyboard.
                  </Text>
                </View>
              </View>
              <Pressable
                onPress={() => void openAndroidKeyboardPicker()}
                style={[
                  styles.stepBtn,
                  {
                    backgroundColor: imeStatus.isDefault
                      ? 'rgba(37, 193, 111, 0.16)'
                      : '#1C222A',
                    borderColor: accent,
                    borderWidth: 1,
                  },
                ]}>
                <Text style={[styles.stepBtnText, { color: accent }]}>
                  {imeStatus.isDefault
                    ? 'Active Default Keyboard ✓'
                    : 'Choose Default Keyboard'}
                </Text>
              </Pressable>
            </View>

            {/* Step 3: Media & Photos Permission */}
            <View
              style={[
                styles.stepCard,
                {
                  backgroundColor: card,
                  borderColor: mediaGranted ? accent : border,
                },
              ]}>
              <View style={styles.stepHeader}>
                <View
                  style={[
                    styles.stepNum,
                    {
                      backgroundColor: mediaGranted
                        ? accent
                        : 'rgba(37, 193, 111, 0.16)',
                    },
                  ]}>
                  <Text
                    style={[
                      styles.stepNumText,
                      { color: mediaGranted ? '#FFFFFF' : accent },
                    ]}>
                    {mediaGranted ? '✓' : '3'}
                  </Text>
                </View>
                <View style={styles.stepInfo}>
                  <Text style={styles.stepTitle}>
                    Photos &amp; Media Access
                  </Text>
                  <Text style={styles.stepDesc}>
                    Pick product images for your catalogue, upload business
                    logos, and share receipts.
                  </Text>
                </View>
              </View>
              <Pressable
                onPress={() => void handleRequestMediaPermission()}
                style={[
                  styles.stepBtn,
                  {
                    backgroundColor: mediaGranted
                      ? 'rgba(37, 193, 111, 0.16)'
                      : '#1C222A',
                    borderColor: accent,
                    borderWidth: 1,
                  },
                ]}>
                <Text style={[styles.stepBtnText, { color: accent }]}>
                  {mediaGranted
                    ? 'Media Permission Granted ✓'
                    : 'Allow Photo & Media Access'}
                </Text>
              </Pressable>
            </View>

            <View
              style={[
                styles.privacyBox,
                { backgroundColor: card, borderColor: border },
              ]}>
              <MaterialCommunityIcons
                name="shield-lock-outline"
                size={18}
                color={accent}
              />
              <Text style={styles.privacyText}>
                100% on-device learning. Password fields are never recorded.
              </Text>
            </View>
          </ScrollView>
        )}

        {/* Pagination Dots + Navigation Footer */}
        <View style={styles.footer}>
          <View style={styles.dotsRow}>
            {[0, 1, 2].map((idx) => (
              <View
                key={idx}
                style={[
                  styles.dot,
                  {
                    width: step === idx ? 22 : 7,
                    backgroundColor:
                      step === idx ? accent : 'rgba(255, 255, 255, 0.24)',
                  },
                ]}
              />
            ))}
          </View>

          <View style={styles.navRow}>
            {step > 0 ? (
              <Pressable
                onPress={() => setStep((s) => (s === 2 ? 1 : 0))}
                style={styles.backBtn}>
                <Text style={styles.backBtnText}>Back</Text>
              </Pressable>
            ) : null}

            <Pressable
              onPress={() => {
                if (step < 2) {
                  setStep((s) => (s === 0 ? 1 : 2));
                } else {
                  onComplete();
                }
              }}
              style={[styles.primaryCta, { backgroundColor: accent }]}>
              <Text style={styles.primaryCtaText}>
                {step < 2 ? 'Next' : 'Start Using KoraKey'}
              </Text>
              <MaterialCommunityIcons
                name="arrow-right"
                size={18}
                color="#FFFFFF"
              />
            </Pressable>
          </View>
        </View>
      </SafeAreaView>
    </Modal>
  );
}

const styles = StyleSheet.create({
  safe: {
    flex: 1,
  },
  topBar: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 22,
    paddingTop: 10,
    paddingBottom: 4,
  },
  brandTag: {
    fontSize: 13,
    fontWeight: '800',
    letterSpacing: 1.8,
  },
  topBarRight: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 14,
  },
  closeBtn: {
    width: 28,
    height: 28,
    borderRadius: 14,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: 'rgba(148, 163, 184, 0.12)',
  },
  closeBtnPressed: {
    backgroundColor: 'rgba(148, 163, 184, 0.28)',
  },
  skipText: {
    color: '#94A3B8',
    fontSize: 13.5,
    fontWeight: '600',
  },
  slideContainer: {
    flex: 1,
    justifyContent: 'space-between',
    paddingHorizontal: 22,
    paddingBottom: 12,
  },
  illustrationWrap: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    paddingVertical: 10,
  },
  illustration: {
    width: '100%',
    height: '100%',
    maxHeight: 340,
    borderRadius: 20,
  },
  copyWrap: {
    gap: 10,
    paddingBottom: 12,
  },
  slideTitle: {
    color: '#F8FAFC',
    fontSize: 28,
    lineHeight: 34,
    fontWeight: '800',
  },
  slideSubtitle: {
    color: '#B4BCC6',
    fontSize: 14,
    lineHeight: 20.5,
  },
  setupScroll: {
    paddingHorizontal: 20,
    paddingTop: 10,
    paddingBottom: 16,
    gap: 12,
  },
  setupHeader: {
    gap: 4,
    marginBottom: 4,
  },
  setupTitle: {
    color: '#F8FAFC',
    fontSize: 24,
    fontWeight: '800',
  },
  setupSubtitle: {
    color: '#B4BCC6',
    fontSize: 13.5,
    lineHeight: 19,
  },
  stepCard: {
    borderRadius: 14,
    borderWidth: 1,
    padding: 13,
    gap: 10,
  },
  stepHeader: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: 12,
  },
  stepNum: {
    width: 28,
    height: 28,
    borderRadius: 14,
    alignItems: 'center',
    justifyContent: 'center',
  },
  stepNumText: {
    fontSize: 13,
    fontWeight: '800',
  },
  stepInfo: {
    flex: 1,
    gap: 2,
  },
  stepTitle: {
    color: '#F8FAFC',
    fontSize: 15,
    fontWeight: '700',
  },
  stepDesc: {
    color: '#B4BCC6',
    fontSize: 12.5,
    lineHeight: 17,
  },
  stepBtn: {
    height: 38,
    borderRadius: 10,
    alignItems: 'center',
    justifyContent: 'center',
  },
  stepBtnText: {
    fontSize: 13,
    fontWeight: '700',
  },
  privacyBox: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    borderRadius: 12,
    borderWidth: 1,
    padding: 11,
  },
  privacyText: {
    flex: 1,
    color: '#B4BCC6',
    fontSize: 12,
  },
  footer: {
    paddingHorizontal: 22,
    paddingTop: 8,
    paddingBottom: 16,
    gap: 14,
  },
  dotsRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 6,
  },
  dot: {
    height: 7,
    borderRadius: 4,
  },
  navRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
  },
  backBtn: {
    height: 48,
    paddingHorizontal: 18,
    borderRadius: 12,
    backgroundColor: '#1C222A',
    alignItems: 'center',
    justifyContent: 'center',
  },
  backBtnText: {
    color: '#F8FAFC',
    fontSize: 14,
    fontWeight: '700',
  },
  primaryCta: {
    flex: 1,
    height: 48,
    borderRadius: 12,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
  },
  primaryCtaText: {
    color: '#FFFFFF',
    fontSize: 15,
    fontWeight: '700',
  },
});
