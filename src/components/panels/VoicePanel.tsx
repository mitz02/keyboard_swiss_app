import { MaterialCommunityIcons } from '@expo/vector-icons';
import React, { useEffect, useRef, useState } from 'react';
import { Animated, Pressable, StyleSheet, Text, View } from 'react-native';

import { KeyboardPalette } from '@/constants/keyboardTheme';

interface VoicePanelProps {
  palette: KeyboardPalette;
  panelHeight?: number;
  /** Capture message-box baseline when a voice session starts. */
  onSessionStart?: () => void;
  /** Called on every transcript change with the current full voice text. */
  onLiveTranscription: (voiceText: string) => void;
  /** Session ended. cancelled=true reverts the message box to baseline. */
  onSessionEnd: (voiceText: string, cancelled: boolean) => void;
  onBackToKeyboard: () => void;
}

const SIMULATED_PHRASES = [
  'Hello! The Premium Leather Handbag is in stock for ₦35,000. Would you like delivery today?',
  'Your payment has been confirmed. Our dispatch rider will reach you in 2 to 3 business days.',
  'Yes, we have the Ankara fabric in emerald gold and royal indigo. How many yards do you need?',
];

const SILENCE_LIMIT_SECONDS = 8;

export function VoicePanel({
  palette,
  panelHeight,
  onSessionStart,
  onLiveTranscription,
  onSessionEnd,
  onBackToKeyboard,
}: VoicePanelProps) {
  // Idle on open — user taps mic to start (matches native IME UX)
  const [isListening, setIsListening] = useState(false);
  const [seconds, setSeconds] = useState(0);
  const [silenceSeconds, setSilenceSeconds] = useState(0);
  const [transcript, setTranscript] = useState('');
  const [phraseIndex, setPhraseIndex] = useState(0);
  const [stoppedReason, setStoppedReason] = useState<'manual' | 'silence' | null>(
    null,
  );
  const [pulseAnim] = useState(() => new Animated.Value(1));
  const cancelledRef = useRef(false);
  const endedRef = useRef(false);
  const sessionStartRef = useRef(onSessionStart);

  useEffect(() => {
    sessionStartRef.current = onSessionStart;
  }, [onSessionStart]);

  // Capture baseline only once on mount — not on every parent re-render
  useEffect(() => {
    sessionStartRef.current?.();
  }, []);

  useEffect(() => {
    if (!isListening) {
      pulseAnim.setValue(1);
      return;
    }

    const loop = Animated.loop(
      Animated.sequence([
        Animated.timing(pulseAnim, {
          toValue: 1.24,
          duration: 650,
          useNativeDriver: true,
        }),
        Animated.timing(pulseAnim, {
          toValue: 1,
          duration: 650,
          useNativeDriver: true,
        }),
      ]),
    );
    loop.start();
    return () => loop.stop();
  }, [isListening, pulseAnim]);

  useEffect(() => {
    if (!isListening) return;

    const words = SIMULATED_PHRASES[phraseIndex].split(' ');
    let wordCount = 0;
    let silence = 0;

    const timer = setInterval(() => {
      setSeconds((prev) => prev + 1);

      if (wordCount < words.length) {
        wordCount = Math.min(words.length, wordCount + 3);
        silence = 0;
        setSilenceSeconds(0);
        const next = words.slice(0, wordCount).join(' ');
        setTranscript(next);
        // Stream straight into the message box as we "speak"
        onLiveTranscription(next);
        return;
      }

      silence += 1;
      setSilenceSeconds(silence);

      if (silence >= SILENCE_LIMIT_SECONDS) {
        clearInterval(timer);
        setStoppedReason('silence');
        setIsListening(false);
      }
    }, 1000);

    return () => clearInterval(timer);
  }, [isListening, phraseIndex, onLiveTranscription]);

  // Silence auto-finish only — manual stop must NOT close the panel
  useEffect(() => {
    if (isListening || stoppedReason !== 'silence' || cancelledRef.current) return;
    if (endedRef.current) return;
    endedRef.current = true;
    // Text is already in the message box — finalize and return to keyboard
    onSessionEnd(transcript, false);
  }, [isListening, stoppedReason, transcript, onSessionEnd]);

  const handleToggleListening = () => {
    if (isListening) {
      // Manual stop → stay on panel, text already streamed into the message box
      setStoppedReason('manual');
      setIsListening(false);
      return;
    }

    cancelledRef.current = false;
    endedRef.current = false;
    // Restart: re-capture baseline (keeps any text already dictated)
    onSessionStart?.();
    setPhraseIndex((prev) => (prev + 1) % SIMULATED_PHRASES.length);
    setTranscript('');
    onLiveTranscription('');
    setSeconds(0);
    setSilenceSeconds(0);
    setStoppedReason(null);
    setIsListening(true);
  };

  const handleClose = () => {
    const wasRecording = isListening;
    cancelledRef.current = true;
    if (!endedRef.current) {
      endedRef.current = true;
      // Close while recording → discard live dictation; after stop → keep text
      onSessionEnd(transcript, wasRecording);
    }
    setIsListening(false);
    setTranscript('');
    setStoppedReason(null);
    onBackToKeyboard();
  };

  const statusLabel = isListening
    ? silenceSeconds > 0
      ? `Listening… 0:${String(seconds).padStart(2, '0')} (quiet ${silenceSeconds}s / ${SILENCE_LIMIT_SECONDS}s)`
      : `Recording… 0:${String(seconds).padStart(2, '0')} — text is going into your message`
    : stoppedReason === 'silence'
      ? 'Silence detected — finishing…'
      : stoppedReason === 'manual'
        ? 'Paused — tap mic to continue'
        : 'Tap mic to start speaking';

  return (
    <View
      style={[
        styles.container,
        panelHeight ? { height: panelHeight } : { flex: 1 },
        { backgroundColor: palette.keyboardBg },
      ]}>
      <View
        style={[
          styles.header,
          {
            backgroundColor: palette.toolbarBg,
            borderBottomColor: palette.border,
          },
        ]}>
        <View style={styles.headerLeft}>
          <MaterialCommunityIcons
            name="microphone"
            size={18}
            color={isListening ? '#EF4444' : palette.accent}
          />
          <Text style={[styles.headerTitle, { color: palette.textPrimary }]}>
            Voice to Text
          </Text>
        </View>
        <Pressable
          onPress={handleClose}
          hitSlop={8}
          accessibilityLabel="Close voice input"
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

      <View style={styles.body}>
        <View style={styles.micSection}>
          <Animated.View
            style={[
              styles.pulseRing,
              {
                backgroundColor: isListening
                  ? 'rgba(239, 68, 68, 0.22)'
                  : palette.accentSoft,
                transform: [{ scale: pulseAnim }],
              },
            ]}
          />
          <Pressable
            onPress={handleToggleListening}
            accessibilityLabel={
              isListening ? 'Stop recording' : 'Start recording'
            }
            style={({ pressed }) => [
              styles.micButton,
              {
                backgroundColor: isListening ? '#EF4444' : palette.accent,
                opacity: pressed ? 0.88 : 1,
              },
            ]}>
            <MaterialCommunityIcons
              name={isListening ? 'stop' : 'microphone'}
              size={26}
              color="#FFFFFF"
            />
          </Pressable>
          <Text style={[styles.statusText, { color: palette.textSecondary }]}>
            {statusLabel}
          </Text>
          <Text style={[styles.hintText, { color: palette.textMuted }]}>
            Speech appears in the message box as you talk — edit it there.
          </Text>
        </View>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    width: '100%',
  },
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 12,
    paddingVertical: 8,
    borderBottomWidth: StyleSheet.hairlineWidth,
  },
  headerLeft: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  headerTitle: {
    fontSize: 13.5,
    fontWeight: '700',
  },
  closeBtn: {
    width: 30,
    height: 30,
    borderRadius: 15,
    alignItems: 'center',
    justifyContent: 'center',
  },
  body: {
    flex: 1,
    padding: 12,
    alignItems: 'center',
    justifyContent: 'center',
  },
  micSection: {
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
  },
  pulseRing: {
    position: 'absolute',
    top: 0,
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
  statusText: {
    fontSize: 11.5,
    fontWeight: '600',
    textAlign: 'center',
  },
  hintText: {
    fontSize: 11,
    textAlign: 'center',
    maxWidth: 260,
  },
});
