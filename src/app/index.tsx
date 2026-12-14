import AsyncStorage from '@react-native-async-storage/async-storage';
import { MaterialCommunityIcons } from '@expo/vector-icons';
import React, {
  ComponentRef,
  useCallback,
  useDeferredValue,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import {
  DeviceEventEmitter,
  Image,
  ImageSourcePropType,
  Modal,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { KeyboardView } from '@/components/keyboard/KeyboardView';
import { PaymentToast } from '@/components/PaymentToast';
import { StarterOnboardingModal } from '@/components/onboarding/StarterOnboardingModal';
import { SignInScreen } from '@/components/auth/SignInScreen';
import { useIncomingPayments, type IncomingPayment } from '@/hooks/useIncomingPayments';
import {
  registerForPushNotifications,
  subscribeToPushTokenRefresh,
} from '@/services/pushNotifications';
import { subscribeToPaymentNotifications } from '@/services/paymentNotifications';
import { startPaymentSessionSync } from '@/services/paymentSessionSync';
import { KEYBOARD_THEMES } from '@/constants/keyboardTheme';
import {
  computeAvailability,
  loadProducts,
  MOCK_PRODUCTS,
  saveCustomProducts,
} from '@/services/catalogueService';
import { INITIAL_CLIPBOARD_ENTRIES } from '@/services/clipboardService';
import {
  INITIAL_DEBTS,
  loadCustomerDebts,
  saveCustomerDebts,
} from '@/services/debtService';
import {
  syncProductsToNative,
  syncQuickRepliesToNative,
  syncSettingsToNative,
} from '@/services/nativeKeyboardBridge';
import {
  clearLearningSnapshot,
  loadLearningSnapshot,
  saveLearningSnapshot,
} from '@/services/prediction/learningStorage';
import {
  AUTOCORRECT_CONFIDENCE_THRESHOLD,
  PredictionEngine,
} from '@/services/prediction/predictionEngine';
import type {
  PredictionCandidate,
  UndoAutocorrectState,
} from '@/services/prediction/types';
import { INITIAL_QUICK_REPLIES } from '@/services/quickRepliesService';
import {
  DEFAULT_KEYBOARD_SETTINGS,
  loadKeyboardSettings,
  saveKeyboardSettings,
} from '@/services/settingsService';
import { supabase } from '@/services/supabase';
import { ensureVendorProfile } from '@/services/vendorProfile';
import {
  ChatMessage,
  ClipboardEntry,
  CustomerDebt,
  KeyboardLayoutMode,
  KeyboardSettings,
  QuickReply,
  ShiftState,
  ToolbarPanelId,
} from '@/types/keyboard';
import { Product } from '@/types/product';

// Master switch for the starter message popup shown on open.
// Flip to true to bring it back — the popup itself (incl. its close X) is kept intact.
const SHOW_STARTER_ONBOARDING = false;

interface ContactThread {
  id: string;
  name: string;
  avatar: ImageSourcePropType;
  subtitle: string;
  time: string;
  unread?: number;
}

const CONTACTS: ContactThread[] = [
  {
    id: 'c-1',
    name: 'Maggies',
    avatar: require('@/assets/images/mock/avatar-maggies.jpg'),
    subtitle: 'Read',
    time: '20:06',
  },
  {
    id: 'c-2',
    name: 'Flowers',
    avatar: require('@/assets/images/mock/avatar-flowers.jpg'),
    subtitle: 'New message',
    time: '20:06',
    unread: 9,
  },
  {
    id: 'c-3',
    name: 'Amina Bello',
    avatar: require('@/assets/images/mock/avatar-amina.jpg'),
    subtitle: 'Amina : Is the handbag available?',
    time: '20:06',
  },
];

const INITIAL_MESSAGES: ChatMessage[] = [
  {
    id: 'msg-1',
    sender: 'customer',
    text: 'Good afternoon! Is the Premium Leather Handbag still available, and how much is delivery to Lekki?',
    timestamp: '20:04',
  },
  {
    id: 'msg-2',
    sender: 'vendor',
    text: 'Yes, it is available in stock for ₦35,000!',
    timestamp: '20:05',
  },
  {
    id: 'msg-3',
    sender: 'customer',
    text: 'Awesome, can I also buy ₦1,000 MTN airtime with my order?',
    timestamp: '20:06',
  },
];

export default function KeyboardPrototypeScreen() {
  const [text, setText] = useState('');
  const [contactSearch, setContactSearch] = useState('');
  const [activeContactId, setActiveContactId] = useState<string | null>(null);
  const [messagesByContact, setMessagesByContact] = useState<
    Record<string, ChatMessage[]>
  >({
    'c-1': [
      {
        id: 'm1-1',
        sender: 'customer',
        text: 'Hi! Do you have the Ankara Fabric in Emerald Gold?',
        timestamp: '19:45',
      },
    ],
    'c-2': [
      {
        id: 'm2-1',
        sender: 'customer',
        text: 'Hello, I would like to order 2 bouquets for tomorrow morning.',
        timestamp: '20:02',
      },
    ],
    'c-3': INITIAL_MESSAGES,
  });
  const [layoutMode, setLayoutMode] = useState<KeyboardLayoutMode>('letters');
  const [shiftState, setShiftState] = useState<ShiftState>('on');
  const [activePanel, setActivePanel] = useState<ToolbarPanelId>('none');
  const [settings, setSettings] = useState<KeyboardSettings>(
    DEFAULT_KEYBOARD_SETTINGS,
  );
  const [products, setProducts] = useState<Product[]>(MOCK_PRODUCTS);
  const [debts, setDebts] = useState<CustomerDebt[]>(INITIAL_DEBTS);
  const [selectedProduct, setSelectedProduct] = useState<Product | null>(null);
  const [recentProductIds, setRecentProductIds] = useState<string[]>([
    'prod-1',
    'prod-4',
    'prod-5',
  ]);
  const [clipboardEntries, setClipboardEntries] = useState<ClipboardEntry[]>(
    INITIAL_CLIPBOARD_ENTRIES,
  );
  const [quickReplies, setQuickReplies] = useState<QuickReply[]>(
    INITIAL_QUICK_REPLIES,
  );
  const [toastMessage, setToastMessage] = useState<string | null>(null);
  const [selectedMessage, setSelectedMessage] = useState<ChatMessage | null>(
    null,
  );
  const [isEditingMessage, setIsEditingMessage] = useState(false);
  const [editDraft, setEditDraft] = useState('');

  const lastShiftTapRef = useRef<number>(0);
  const chatScrollRef = useRef<ComponentRef<typeof ScrollView>>(null);
  const [predictionEngine] = useState(() => new PredictionEngine());
  const [learningRevision, setLearningRevision] = useState(0);
  const [undoAutocorrect, setUndoAutocorrect] =
    useState<UndoAutocorrectState | null>(null);
  const [showOnboarding, setShowOnboarding] = useState(false);
  const [authReady, setAuthReady] = useState(false);
  const [signedIn, setSignedIn] = useState(false);
  const [userId, setUserId] = useState<string | null>(null);
  const [incomingPayment, setIncomingPayment] = useState<IncomingPayment | null>(
    null,
  );
  const lastSuggestionsRef = useRef<PredictionCandidate[]>([]);

  useEffect(() => {
    let mounted = true;
    void supabase.auth.getSession().then(({ data }) => {
      if (!mounted) return;
      setSignedIn(Boolean(data.session));
      setUserId(data.session?.user.id ?? null);
      setAuthReady(true);
      if (data.session) {
        void ensureVendorProfile();
        void registerForPushNotifications();
      }
    });
    const { data: sub } = supabase.auth.onAuthStateChange((_event, session) => {
      if (mounted) {
        setSignedIn(Boolean(session));
        setUserId(session?.user.id ?? null);
        if (session) {
          void ensureVendorProfile();
          void registerForPushNotifications();
        }
      }
    });
    return () => {
      mounted = false;
      sub.subscription.unsubscribe();
    };
  }, []);

  const announceIncomingPayment = useCallback((payment: IncomingPayment) => {
    setIncomingPayment(payment);
  }, []);
  useIncomingPayments(signedIn ? userId : null, announceIncomingPayment);

  // Pushes arriving while the app is open (or tapped from the shade) drive the
  // same toast + voice as realtime/poll — otherwise they'd only show a banner.
  useEffect(
    () => subscribeToPaymentNotifications(announceIncomingPayment),
    [announceIncomingPayment],
  );

  // Re-register the push token if FCM rotates it mid-session.
  useEffect(() => subscribeToPushTokenRefresh(), []);

  // Feed the keyboard's native poller the Supabase session it needs.
  useEffect(() => startPaymentSessionSync(), []);

  useEffect(() => {
    if (SHOW_STARTER_ONBOARDING) {
      void AsyncStorage.getItem('korakey_onboarding_done_v1')
        .then((val) => {
          if (val !== 'true') {
            setShowOnboarding(true);
          }
        })
        .catch(() => {});
    }
    void loadKeyboardSettings().then((loaded) => {
      setSettings(loaded);
      void syncSettingsToNative(loaded);
    });
    void loadProducts().then((loadedProds) => {
      setProducts(loadedProds);
      void syncProductsToNative(loadedProds);
    });
    void loadCustomerDebts().then(setDebts);
    void loadLearningSnapshot().then((snapshot) => {
      if (snapshot) {
        predictionEngine.loadSnapshot(snapshot);
        setLearningRevision((r) => r + 1);
      }
    });
  }, [predictionEngine]);

  useEffect(() => {
    predictionEngine.setLearningEnabled(settings.learningEnabled);
    predictionEngine.syncPersonalDictionary(settings.personalDictionary);
    predictionEngine.setProducts(products);
  }, [
    predictionEngine,
    settings.learningEnabled,
    settings.personalDictionary,
    products,
  ]);

  useEffect(() => {
    void syncQuickRepliesToNative(quickReplies);
  }, [quickReplies]);

  const showToast = useCallback((msg: string) => {
    setToastMessage(msg);
    setTimeout(() => {
      setToastMessage((prev) => (prev === msg ? null : prev));
    }, 2000);
  }, []);

  const palette = KEYBOARD_THEMES[settings.theme];
  const deferredText = useDeferredValue(text);
  const textRef = useRef(text);
  const persistTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  useEffect(() => {
    textRef.current = text;
  }, [text]);

  const persistLearning = useCallback(() => {
    setLearningRevision((r) => r + 1);
    if (persistTimerRef.current) {
      clearTimeout(persistTimerRef.current);
    }
    persistTimerRef.current = setTimeout(() => {
      void saveLearningSnapshot(predictionEngine.exportSnapshot());
    }, 450);
  }, [predictionEngine]);

  const predictionResult = useMemo(() => {
    void learningRevision;
    void settings.learningEnabled;
    void settings.personalDictionary;
    void products;
    return predictionEngine.predict(deferredText, {
      autocorrectEnabled: settings.autocorrectEnabled,
      sentenceCompletionEnabled: settings.sentenceCompletionEnabled,
      locales: settings.preferredLocales,
    });
  }, [
    predictionEngine,
    deferredText,
    settings.autocorrectEnabled,
    settings.sentenceCompletionEnabled,
    settings.preferredLocales,
    settings.learningEnabled,
    settings.personalDictionary,
    products,
    learningRevision,
  ]);

  useEffect(() => {
    lastSuggestionsRef.current = predictionResult.suggestions;
  }, [predictionResult]);

  const handleUpdateSettings = useCallback(
    (patch: Partial<KeyboardSettings>) => {
      setSettings((prev) => {
        const next = { ...prev, ...patch };
        void saveKeyboardSettings(next);
        void syncSettingsToNative(next);
        return next;
      });
    },
    [],
  );

  const handleKeyPress = useCallback(
    (char: string) => {
      const isWordBoundary = char === ' ' || /[.,!?;:]/.test(char);

      if (isWordBoundary) {
        const currentText = textRef.current;
        const trailingMatch = currentText.match(/([a-zA-Z0-9''-]+)$/);
        const rawWord = trailingMatch?.[1] ?? '';
        const prevTokens = currentText
          .slice(0, currentText.length - rawWord.length)
          .trim()
          .split(/\s+/)
          .filter(Boolean);
        const prev1 =
          prevTokens.length > 0
            ? prevTokens[prevTokens.length - 1].toLowerCase()
            : '';

        const canAutocorrect =
          char === ' ' &&
          settings.autocorrectEnabled &&
          rawWord.length >= 3;

        const quickCheck = canAutocorrect
          ? predictionEngine.predict(currentText, {
              autocorrectEnabled: true,
              sentenceCompletionEnabled: false,
              locales: settings.preferredLocales,
            }).autocorrectCandidate
          : null;

        const confidentCorrection =
          quickCheck &&
          (quickCheck.confidence ?? 1) >= AUTOCORRECT_CONFIDENCE_THRESHOLD
            ? quickCheck
            : null;

        if (confidentCorrection && rawWord) {
          const corrected = confidentCorrection.text;
          setText((prev) => prev.replace(/[a-zA-Z0-9''-]+$/, corrected) + ' ');
          setUndoAutocorrect({
            originalWord: rawWord,
            correctedWord: corrected,
          });
          predictionEngine.recordCorrection(rawWord, corrected);
          predictionEngine.learnConfirmedWord(corrected, prevTokens, currentText);
          persistLearning();
        } else {
          setText((prev) => prev + char);
          setUndoAutocorrect(null);
          if (rawWord && /^[a-zA-Z]/.test(rawWord)) {
            predictionEngine.learnConfirmedWord(rawWord, prevTokens, currentText);

            // Negative learning: the user's word appeared as a non-top
            // suggestion, so they deliberately preferred it over #1 — soft-demote
            // the top pick in this context. Never fires on typos/unknown words.
            const shown = lastSuggestionsRef.current;
            const top = shown[0];
            const rawNorm = rawWord.toLowerCase();
            const userChoseLowerRank = shown
              .slice(1)
              .some((s) => s.text.toLowerCase() === rawNorm);
            if (
              top &&
              settings.learningEnabled &&
              !top.isAutocorrect &&
              userChoseLowerRank &&
              top.text.toLowerCase() !== rawNorm
            ) {
              predictionEngine.recordRejectedSuggestion(top.text, prev1);
            }
            persistLearning();
          }
        }
      } else {
        setText((prev) => prev + char);
        setUndoAutocorrect((prev) =>
          prev && /[a-zA-Z0-9]/.test(char) ? null : prev,
        );
      }

      if (shiftState === 'on' && /[a-zA-Z]/.test(char)) {
        setShiftState('off');
      }
    },
    [
      predictionEngine,
      shiftState,
      settings.autocorrectEnabled,
      settings.learningEnabled,
      settings.preferredLocales,
      persistLearning,
    ],
  );

  const handleBackspace = useCallback(() => {
    setText((prev) => {
      if (!prev) return prev;
      const chars = Array.from(prev);
      chars.pop();
      return chars.join('');
    });
  }, []);

  const handleBackspaceWord = useCallback(() => {
    setText((prev) => prev.replace(/\s*\S+\s*$/, ''));
  }, []);

  const handleShiftPress = useCallback(() => {
    const now = Date.now();
    if (now - lastShiftTapRef.current < 300) {
      setShiftState((prev) => (prev === 'caps' ? 'off' : 'caps'));
    } else {
      setShiftState((prev) => (prev === 'off' ? 'on' : 'off'));
    }
    lastShiftTapRef.current = now;
  }, []);

  const handleEnter = useCallback(() => {
    setText((prev) => `${prev}\n`);
  }, []);

  const handleInsertText = useCallback((inserted: string, replaceAll = false) => {
    setText((prev) => {
      if (replaceAll || !prev.trim()) return inserted;
      const needsSpace = !prev.endsWith(' ') && !prev.endsWith('\n');
      return `${prev}${needsSpace ? ' ' : ''}${inserted}`;
    });
  }, []);

  // Voice dictation streams into the message box against a captured baseline
  const voiceBaseTextRef = useRef('');

  const handleVoiceSessionStart = useCallback(() => {
    // Capture from ref so identity stays stable while text updates live
    voiceBaseTextRef.current = textRef.current;
  }, []);

  const handleVoiceLiveTranscription = useCallback((voiceText: string) => {
    const base = voiceBaseTextRef.current;
    if (!base) {
      setText(voiceText);
      return;
    }
    if (!voiceText) {
      setText(base);
      return;
    }
    const sep = base.endsWith(' ') || base.endsWith('\n') ? '' : ' ';
    setText(`${base}${sep}${voiceText}`);
  }, []);

  const handleVoiceSessionEnd = useCallback(
    (voiceText: string, cancelled: boolean) => {
      if (cancelled) {
        setText(voiceBaseTextRef.current);
        return;
      }
      handleVoiceLiveTranscription(voiceText);
    },
    [handleVoiceLiveTranscription],
  );

  // Native IME voice → live message box updates (message box is RN state, not an EditText)
  useEffect(() => {
    if (Platform.OS !== 'android') return;
    const sub = DeviceEventEmitter.addListener(
      'KoraKeyVoice',
      (event: {
        type: 'start' | 'live' | 'end';
        voiceText?: string;
        baseline?: string;
        cancelled?: boolean;
      }) => {
        if (event.type === 'start') {
          voiceBaseTextRef.current = textRef.current;
        } else if (event.type === 'live') {
          handleVoiceLiveTranscription(event.voiceText ?? '');
        } else if (event.type === 'end') {
          handleVoiceSessionEnd(event.voiceText ?? '', Boolean(event.cancelled));
        }
      },
    );
    return () => sub.remove();
  }, [handleVoiceLiveTranscription, handleVoiceSessionEnd]);

  const handleSelectSuggestion = useCallback(
    (candidate: PredictionCandidate) => {
      const suggestion = candidate.text;
      const endsWithSpace = !text || text.endsWith(' ') || text.endsWith('\n');
      const beforeWord = endsWithSpace
        ? text
        : text.replace(/[a-zA-Z0-9''-]+$/, '');
      const prevTokens = beforeWord.trim().split(/\s+/).filter(Boolean);
      const contextKey =
        prevTokens.length > 0
          ? prevTokens[prevTokens.length - 1].toLowerCase()
          : '';

      setText((prev) => {
        if (!prev.trim()) return `${suggestion} `;
        if (prev.endsWith(' ') || prev.endsWith('\n')) {
          return `${prev}${suggestion} `;
        }
        const replaced = prev.replace(/[a-zA-Z0-9''-]+$/, suggestion);
        return replaced === prev ? `${prev} ${suggestion} ` : `${replaced} `;
      });

      predictionEngine.recordAcceptedSuggestion(suggestion, contextKey);
      predictionEngine.learnConfirmedWord(suggestion, prevTokens, beforeWord);
      persistLearning();
      setUndoAutocorrect(null);
    },
    [predictionEngine, text, persistLearning],
  );

  const handleUndoAutocorrect = useCallback(() => {
    if (!undoAutocorrect) return;
    const { originalWord, correctedWord } = undoAutocorrect;
    setText((prev) => {
      const idx = prev.lastIndexOf(correctedWord);
      if (idx === -1) return prev;
      return (
        prev.slice(0, idx) +
        originalWord +
        prev.slice(idx + correctedWord.length)
      );
    });
    predictionEngine.recordCorrectionUndo(originalWord, correctedWord);
    persistLearning();
    setUndoAutocorrect(null);
    showToast(`Reverted to "${originalWord}"`);
  }, [predictionEngine, undoAutocorrect, persistLearning, showToast]);

  const handleAddUnknownWord = useCallback(
    (word: string) => {
      const clean = word.trim();
      if (!clean) return;
      predictionEngine.addUserDictionaryWord(clean);
      if (!settings.personalDictionary.includes(clean)) {
        handleUpdateSettings({
          personalDictionary: [clean, ...settings.personalDictionary],
        });
      }
      persistLearning();
      showToast(`Added "${clean}" to dictionary`);
    },
    [
      predictionEngine,
      settings.personalDictionary,
      handleUpdateSettings,
      persistLearning,
      showToast,
    ],
  );

  const handleAcceptSentenceCompletion = useCallback(
    (sentence: string) => {
      setText((prev) => {
        const needsSpace =
          prev.length > 0 && !prev.endsWith(' ') && !prev.endsWith('\n');
        return `${prev}${needsSpace ? ' ' : ''}${sentence} `;
      });
    },
    [],
  );

  const handleClearLearningData = useCallback(() => {
    predictionEngine.clearLearnedData();
    void clearLearningSnapshot();
    setUndoAutocorrect(null);
    setLearningRevision((r) => r + 1);
    showToast('Cleared learned vocabulary & history');
  }, [predictionEngine, showToast]);

  const handleInsertProductText = useCallback(
    (productId: string, productText: string) => {
      handleInsertText(productText, false);
      setRecentProductIds((prev) => [
        productId,
        ...prev.filter((id) => id !== productId),
      ]);
      setSelectedProduct(null);
      setActivePanel('none');
      showToast('Inserted into message');
    },
    [handleInsertText, showToast],
  );

  const handleAddProduct = useCallback(
    (product: Product) => {
      setProducts((prev) => {
        const next = [product, ...prev];
        void saveCustomProducts(next);
        void syncProductsToNative(next);
        return next;
      });
      showToast(`${product.name} added!`);
    },
    [showToast],
  );

  const handleAdjustStock = useCallback(
    (productId: string, delta: number) => {
      setProducts((prev) => {
        const next = prev.map((p) => {
          if (p.id !== productId) return p;
          const nextCount = Math.max(0, p.stockCount + delta);
          return {
            ...p,
            stockCount: nextCount,
            availability: computeAvailability(nextCount),
          };
        });
        void saveCustomProducts(next);
        void syncProductsToNative(next);
        return next;
      });
    },
    [],
  );

  const handleAddDebt = useCallback(
    (debt: Omit<CustomerDebt, 'id' | 'updatedAt'>) => {
      setDebts((prev) => {
        const next: CustomerDebt[] = [
          { ...debt, id: `debt-${Date.now()}`, updatedAt: 'Just now' },
          ...prev,
        ];
        void saveCustomerDebts(next);
        return next;
      });
      showToast('Credit record saved');
    },
    [showToast],
  );

  const handleRecordDebtPayment = useCallback(
    (id: string, amountNaira: number) => {
      setDebts((prev) => {
        const next = prev.map((d) => {
          if (d.id !== id) return d;
          const newPaid = Math.min(d.totalNaira, d.paidNaira + amountNaira);
          return {
            ...d,
            paidNaira: newPaid,
            dueDate: newPaid >= d.totalNaira ? 'Settled' : d.dueDate,
            updatedAt: 'Just now',
          };
        });
        void saveCustomerDebts(next);
        return next;
      });
      showToast('Payment recorded');
    },
    [showToast],
  );

  const handleDeleteDebt = useCallback((id: string) => {
    setDebts((prev) => {
      const next = prev.filter((d) => d.id !== id);
      void saveCustomerDebts(next);
      return next;
    });
  }, []);

  const handleCopyText = useCallback(
    (copied: string) => {
      const entry: ClipboardEntry = {
        id: `clip-${Date.now()}`,
        content: copied,
        type: /^https?:\/\//i.test(copied.trim()) ? 'link' : 'text',
        createdAt: 'Just now',
      };
      setClipboardEntries((prev) => [entry, ...prev]);
      showToast('Saved to clipboard');
    },
    [showToast],
  );

  const activeContact = activeContactId
    ? CONTACTS.find((c) => c.id === activeContactId) ?? null
    : null;

  const messages = useMemo(
    () => (activeContactId ? messagesByContact[activeContactId] ?? [] : []),
    [activeContactId, messagesByContact],
  );

  const handleSendSimulatedMessage = useCallback(() => {
    const trimmed = text.trim();
    if (!trimmed || !activeContactId) return;
    const now = new Date();
    const timestamp = `${String(now.getHours()).padStart(2, '0')}:${String(
      now.getMinutes(),
    ).padStart(2, '0')}`;

    setMessagesByContact((prev) => ({
      ...prev,
      [activeContactId]: [
        ...(prev[activeContactId] ?? []),
        {
          id: `msg-${Date.now()}`,
          sender: 'vendor',
          text: trimmed,
          timestamp,
        },
      ],
    }));
    setText('');
    setShiftState('on');
    setTimeout(() => {
      chatScrollRef.current?.scrollToEnd({ animated: true });
    }, 60);
  }, [text, activeContactId]);

  const handleSaveEditedMessage = useCallback(() => {
    if (!selectedMessage || !activeContactId) return;
    const trimmed = editDraft.trim();
    if (!trimmed) return;
    setMessagesByContact((prev) => ({
      ...prev,
      [activeContactId]: (prev[activeContactId] ?? []).map((m) =>
        m.id === selectedMessage.id ? { ...m, text: trimmed } : m,
      ),
    }));
    setSelectedMessage(null);
    setIsEditingMessage(false);
    showToast('Message updated');
  }, [selectedMessage, activeContactId, editDraft, showToast]);

  const handleDeleteMessage = useCallback(() => {
    if (!selectedMessage || !activeContactId) return;
    setMessagesByContact((prev) => ({
      ...prev,
      [activeContactId]: (prev[activeContactId] ?? []).filter(
        (m) => m.id !== selectedMessage.id,
      ),
    }));
    setSelectedMessage(null);
    setIsEditingMessage(false);
    showToast('Message deleted');
  }, [selectedMessage, activeContactId, showToast]);

  const lastCustomerMessage = [...messages]
    .reverse()
    .find((m) => m.sender === 'customer')?.text;

  const visibleContacts = contactSearch.trim()
    ? CONTACTS.filter((c) =>
        c.name.toLowerCase().includes(contactSearch.trim().toLowerCase()),
      )
    : CONTACTS;

  const handleSelectToolbarPanel = useCallback(
    (panel: ToolbarPanelId) => {
      if (panel === 'chat') {
        setActivePanel('none');
        setActiveContactId((prev) => prev ?? 'c-3');
        return;
      }
      setActivePanel(panel);
    },
    [],
  );

  if (!authReady) {
    return <View style={{ flex: 1, backgroundColor: '#0F172A' }} />;
  }

  if (!signedIn) {
    return <SignInScreen />;
  }

  return (
    <SafeAreaView
      edges={['top', 'bottom', 'left', 'right']}
      style={[styles.safeArea, { backgroundColor: palette.screenBg }]}>
      <View style={styles.page}>
        {/* Top Search & Actions Bar (Image 1 inspired) */}
        <View
          style={[
            styles.topSearchBar,
            {
              backgroundColor: palette.headerBg,
              borderBottomColor: palette.border,
            },
          ]}>
          {activeContact ? (
            <Pressable
              onPress={() => {
                setActiveContactId(null);
                setSelectedMessage(null);
              }}
              hitSlop={8}
              accessibilityLabel="Back to contacts"
              style={styles.topIconBtn}>
              <MaterialCommunityIcons
                name="chevron-left"
                size={24}
                color={palette.textPrimary}
              />
            </Pressable>
          ) : null}

          <View
            style={[
              styles.searchPill,
              { backgroundColor: palette.inputBg, borderColor: palette.border },
            ]}>
            <MaterialCommunityIcons
              name="magnify"
              size={17}
              color={palette.accent}
            />
            <TextInput
              value={contactSearch}
              onChangeText={setContactSearch}
              placeholder="Search contacts..."
              placeholderTextColor={palette.textMuted}
              style={[styles.searchInput, { color: palette.textPrimary }]}
            />
          </View>

          <Pressable
            onPress={() => setActivePanel('catalogue')}
            accessibilityLabel="Open Marketplace"
            style={styles.topIconBtn}>
            <MaterialCommunityIcons
              name="account-plus-outline"
              size={20}
              color={palette.accent}
            />
          </Pressable>

          <Pressable
            onPress={() => {
              const nextTheme =
                settings.theme === 'dark'
                  ? 'light'
                  : settings.theme === 'light'
                    ? 'emerald_fx'
                    : 'dark';
              handleUpdateSettings({ theme: nextTheme });
              showToast(
                nextTheme === 'emerald_fx'
                  ? 'Emerald FX ✨ Activated'
                  : nextTheme === 'light'
                    ? 'Light Theme'
                    : 'Dark Theme',
              );
            }}
            accessibilityLabel="Cycle keyboard theme"
            style={styles.topIconBtn}>
            <MaterialCommunityIcons
              name={
                settings.theme === 'emerald_fx'
                  ? 'creation'
                  : settings.theme === 'dark'
                    ? 'white-balance-sunny'
                    : 'moon-waning-crescent'
              }
              size={18}
              color={
                settings.theme === 'emerald_fx'
                  ? palette.accent
                  : palette.textSecondary
              }
            />
          </Pressable>
        </View>

        {/* By default show Contacts List; open Chat only when user clicks a contact */}
        {!activeContact ? (
          <ScrollView
            style={styles.contactsFullList}
            contentContainerStyle={styles.contactStrip}
            showsVerticalScrollIndicator={false}>
            {visibleContacts.map((contact) => (
              <Pressable
                key={contact.id}
                onPress={() => setActiveContactId(contact.id)}
                style={({ pressed }) => [
                  styles.contactRow,
                  {
                    backgroundColor: pressed
                      ? palette.accentSoft
                      : palette.cardBg,
                    borderColor: palette.border,
                  },
                ]}>
                <View style={styles.avatarWrap}>
                  <Image
                    source={contact.avatar}
                    style={styles.squareAvatar}
                    resizeMode="cover"
                  />
                  {contact.unread ? (
                    <View style={styles.unreadBadge}>
                      <Text style={styles.unreadText}>{contact.unread}</Text>
                    </View>
                  ) : null}
                </View>

                <View style={styles.contactMeta}>
                  <View style={styles.contactTopLine}>
                    <Text
                      numberOfLines={1}
                      style={[
                        styles.contactName,
                        { color: palette.textPrimary },
                      ]}>
                      {contact.name}
                    </Text>
                    <Text
                      style={[styles.contactTime, { color: palette.textMuted }]}>
                      {contact.time}
                    </Text>
                  </View>
                  <Text
                    numberOfLines={1}
                    style={[styles.contactSub, { color: palette.textMuted }]}>
                    {contact.subtitle}
                  </Text>
                </View>
              </Pressable>
            ))}

            <Text style={[styles.tapChatHint, { color: palette.textMuted }]}>
              Tap any contact above to open their chat
            </Text>
          </ScrollView>
        ) : (
          <>
            {/* Active Emerald Contact Banner */}
            <View
              style={[
                styles.activeChatBanner,
                { backgroundColor: palette.accent },
              ]}>
              <Image
                source={activeContact.avatar}
                style={styles.squareAvatar}
                resizeMode="cover"
              />
              <View style={styles.contactMeta}>
                <View style={styles.contactTopLine}>
                  <Text numberOfLines={1} style={styles.activeBannerName}>
                    {activeContact.name}
                  </Text>
                  <Text style={styles.activeBannerTime}>
                    {activeContact.time}
                  </Text>
                </View>
                <Text numberOfLines={1} style={styles.activeBannerSub}>
                  {activeContact.subtitle}
                </Text>
              </View>
            </View>

            {/* Simulated Chat Thread (Image 1 inspired) */}
            <ScrollView
              ref={chatScrollRef}
              style={styles.chatArea}
              contentContainerStyle={styles.chatContent}
              showsVerticalScrollIndicator={false}>
              {messages.map((msg) => {
                const isVendor = msg.sender === 'vendor';
                const bubbleBg = isVendor
                  ? palette.outgoingBubbleBg
                  : palette.incomingBubbleBg;
                return (
                  <View
                    key={msg.id}
                    style={[
                      styles.messageRow,
                      isVendor ? styles.messageRowRight : styles.messageRowLeft,
                    ]}>
                    {!isVendor ? (
                      <Image
                        source={activeContact.avatar}
                        style={styles.msgAvatar}
                        resizeMode="cover"
                      />
                    ) : null}

                    {!isVendor ? (
                      <View
                        style={[
                          styles.tailLeft,
                          { borderTopColor: bubbleBg },
                        ]}
                      />
                    ) : null}

                    <Pressable
                      disabled={!isVendor}
                      onPress={() => {
                        if (!isVendor) return;
                        setSelectedMessage(msg);
                        setEditDraft(msg.text);
                        setIsEditingMessage(false);
                      }}
                      style={[
                        styles.bubble,
                        isVendor ? styles.outgoingBubble : styles.incomingBubble,
                        {
                          backgroundColor: bubbleBg,
                        },
                      ]}>
                      <Text
                        style={[
                          styles.bubbleText,
                          {
                            color: isVendor
                              ? palette.outgoingBubbleText
                              : palette.incomingBubbleText,
                          },
                        ]}>
                        {msg.text}
                      </Text>
                    </Pressable>

                    {isVendor ? (
                      <View
                        style={[
                          styles.tailRight,
                          { borderTopColor: bubbleBg },
                        ]}
                      />
                    ) : null}
                  </View>
                );
              })}
            </ScrollView>
          </>
        )}

        {toastMessage ? (
          <View
            style={[
              styles.toast,
              { backgroundColor: palette.cardBg, borderColor: palette.accent },
            ]}>
            <MaterialCommunityIcons
              name="check-circle"
              size={14}
              color={palette.accent}
            />
            <Text style={[styles.toastText, { color: palette.textPrimary }]}>
              {toastMessage}
            </Text>
          </View>
        ) : null}

        {/* Simulated Message Input Bar */}
        <View
          style={[
            styles.inputBarWrapper,
            {
              backgroundColor: palette.headerBg,
              borderTopColor: palette.border,
            },
          ]}>
          <View
            style={[
              styles.inputBox,
              {
                backgroundColor: palette.inputBg,
                borderColor: palette.border,
              },
            ]}>
            <ScrollView
              style={styles.inputScroll}
              showsVerticalScrollIndicator={false}>
              <Text
                style={[
                  styles.inputText,
                  { color: text ? palette.textPrimary : palette.textMuted },
                ]}>
                {text || 'Type a message using KoraKey below...'}
                {text ? (
                  <Text style={{ color: palette.accent, fontWeight: '700' }}>|</Text>
                ) : null}
              </Text>
            </ScrollView>

            {text.length > 0 ? (
              <Pressable
                onPress={() => {
                  setText('');
                  setShiftState('on');
                }}
                hitSlop={8}
                accessibilityLabel="Clear text">
                <MaterialCommunityIcons
                  name="close-circle"
                  size={18}
                  color={palette.textMuted}
                />
              </Pressable>
            ) : null}
          </View>

          <Pressable
            onPress={handleSendSimulatedMessage}
            disabled={!text.trim()}
            accessibilityLabel="Send simulated message"
            style={({ pressed }) => [
              styles.sendBtn,
              {
                backgroundColor: !text.trim()
                  ? palette.keyModifierBg
                  : pressed
                    ? palette.accentPressed
                    : palette.accent,
              },
            ]}>
            <MaterialCommunityIcons
              name="send"
              size={18}
              color={text.trim() ? palette.accentText : palette.textMuted}
            />
          </Pressable>
        </View>

        {/* Interactive Keyboard */}
        <KeyboardView
          palette={palette}
          currentText={text}
          lastCustomerMessage={lastCustomerMessage}
          layoutMode={layoutMode}
          shiftState={shiftState}
          activePanel={activePanel}
          settings={settings}
          products={products}
          recentProductIds={recentProductIds}
          selectedProduct={selectedProduct}
          clipboardEntries={clipboardEntries}
          quickReplies={quickReplies}
          onKeyPress={handleKeyPress}
          onBackspace={handleBackspace}
          onBackspaceWord={handleBackspaceWord}
          onShiftPress={handleShiftPress}
          onEnter={handleEnter}
          onChangeLayout={setLayoutMode}
          onSelectPanel={handleSelectToolbarPanel}
          predictionResult={predictionResult}
          undoAutocorrect={undoAutocorrect}
          onSelectSuggestion={handleSelectSuggestion}
          onUndoAutocorrect={handleUndoAutocorrect}
          onAddUnknownWord={handleAddUnknownWord}
          onAcceptSentenceCompletion={handleAcceptSentenceCompletion}
          onInsertText={handleInsertText}
          onVoiceSessionStart={handleVoiceSessionStart}
          onVoiceLiveTranscription={handleVoiceLiveTranscription}
          onVoiceSessionEnd={handleVoiceSessionEnd}
          onCopyText={handleCopyText}
          onSelectProduct={setSelectedProduct}
          onInsertProductText={handleInsertProductText}
          onAddProduct={handleAddProduct}
          onAdjustStock={handleAdjustStock}
          debts={debts}
          onAddDebt={handleAddDebt}
          onRecordDebtPayment={handleRecordDebtPayment}
          onDeleteDebt={handleDeleteDebt}
          onDeleteClipboardEntry={(id) =>
            setClipboardEntries((prev) => prev.filter((item) => item.id !== id))
          }
          onSaveCurrentToClipboard={() => {
            if (text.trim()) handleCopyText(text.trim());
          }}
          onAddQuickReply={(reply) =>
            setQuickReplies((prev) => [
              { ...reply, id: `qr-${Date.now()}` },
              ...prev,
            ])
          }
          onUpdateQuickReply={(updated) =>
            setQuickReplies((prev) =>
              prev.map((item) => (item.id === updated.id ? updated : item)),
            )
          }
          onDeleteQuickReply={(id) =>
            setQuickReplies((prev) => prev.filter((item) => item.id !== id))
          }
          onUpdateSettings={handleUpdateSettings}
          onClearLearningData={handleClearLearningData}
        />

        <StarterOnboardingModal
          visible={showOnboarding}
          palette={palette}
          onComplete={() => {
            setShowOnboarding(false);
            void AsyncStorage.setItem('korakey_onboarding_done_v1', 'true');
          }}
        />

        {/* Money-received popup — own Modal so it floats above every panel */}
        <PaymentToast
          payment={incomingPayment}
          palette={palette}
          onDismiss={() => setIncomingPayment(null)}
          onOpenWallet={() => {
            setIncomingPayment(null);
            setActivePanel('wallet');
          }}
        />

        {/* Sent Message Action Modal (Edit / Delete) */}
        <Modal
          visible={Boolean(selectedMessage)}
          transparent
          animationType="fade"
          onRequestClose={() => {
            setSelectedMessage(null);
            setIsEditingMessage(false);
          }}>
          <Pressable
            onPress={() => {
              setSelectedMessage(null);
              setIsEditingMessage(false);
            }}
            style={styles.modalBackdrop}>
            <Pressable
              onPress={() => {}}
              style={[
                styles.msgModalCard,
                {
                  backgroundColor: palette.cardBg,
                  borderColor: palette.border,
                },
              ]}>
              <Text style={[styles.msgModalTitle, { color: palette.textPrimary }]}>
                {isEditingMessage ? 'Edit Message' : 'Message Options'}
              </Text>

              {isEditingMessage ? (
                <>
                  <TextInput
                    value={editDraft}
                    onChangeText={setEditDraft}
                    multiline
                    autoFocus
                    style={[
                      styles.msgEditInput,
                      {
                        backgroundColor: palette.inputBg,
                        borderColor: palette.accent,
                        color: palette.textPrimary,
                      },
                    ]}
                  />
                  <View style={styles.msgModalRow}>
                    <Pressable
                      onPress={() => setIsEditingMessage(false)}
                      style={[
                        styles.msgModalBtn,
                        {
                          backgroundColor: palette.keyModifierBg,
                          borderColor: palette.border,
                          borderWidth: 1,
                        },
                      ]}>
                      <Text
                        style={[
                          styles.msgModalBtnText,
                          { color: palette.textPrimary },
                        ]}>
                        Cancel
                      </Text>
                    </Pressable>
                    <Pressable
                      onPress={handleSaveEditedMessage}
                      style={[
                        styles.msgModalBtn,
                        { backgroundColor: palette.accent },
                      ]}>
                      <Text
                        style={[
                          styles.msgModalBtnText,
                          { color: palette.accentText },
                        ]}>
                        Save Changes
                      </Text>
                    </Pressable>
                  </View>
                </>
              ) : (
                <>
                  <Text
                    numberOfLines={3}
                    style={[
                      styles.msgModalPreview,
                      {
                        color: palette.textSecondary,
                        backgroundColor: palette.inputBg,
                        borderColor: palette.border,
                      },
                    ]}>
                    {selectedMessage?.text}
                  </Text>

                  <Pressable
                    onPress={() => setIsEditingMessage(true)}
                    style={({ pressed }) => [
                      styles.msgActionItem,
                      {
                        backgroundColor: pressed
                          ? palette.keyPressedBg
                          : palette.inputBg,
                        borderColor: palette.border,
                      },
                    ]}>
                    <MaterialCommunityIcons
                      name="pencil-outline"
                      size={18}
                      color={palette.accent}
                    />
                    <Text
                      style={[
                        styles.msgActionText,
                        { color: palette.textPrimary },
                      ]}>
                      Edit Message
                    </Text>
                  </Pressable>

                  <Pressable
                    onPress={handleDeleteMessage}
                    style={({ pressed }) => [
                      styles.msgActionItem,
                      {
                        backgroundColor: pressed
                          ? palette.keyPressedBg
                          : palette.inputBg,
                        borderColor: palette.border,
                      },
                    ]}>
                    <MaterialCommunityIcons
                      name="trash-can-outline"
                      size={18}
                      color={palette.danger}
                    />
                    <Text
                      style={[styles.msgActionText, { color: palette.danger }]}>
                      Delete Message
                    </Text>
                  </Pressable>

                  <Pressable
                    onPress={() => setSelectedMessage(null)}
                    style={styles.msgCancelLink}>
                    <Text
                      style={[
                        styles.msgCancelText,
                        { color: palette.textMuted },
                      ]}>
                      Cancel
                    </Text>
                  </Pressable>
                </>
              )}
            </Pressable>
          </Pressable>
        </Modal>
      </View>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: {
    flex: 1,
  },
  page: {
    flex: 1,
  },
  topSearchBar: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 10,
    paddingVertical: 8,
    borderBottomWidth: StyleSheet.hairlineWidth,
    gap: 8,
  },
  searchPill: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
    height: 34,
    borderRadius: 8,
    borderWidth: 1,
    paddingHorizontal: 9,
    gap: 6,
  },
  searchInput: {
    flex: 1,
    fontSize: 12.5,
    paddingVertical: 0,
  },
  topIconBtn: {
    width: 32,
    height: 32,
    borderRadius: 8,
    alignItems: 'center',
    justifyContent: 'center',
  },
  contactStrip: {
    paddingHorizontal: 10,
    paddingVertical: 8,
    gap: 6,
  },
  contactsFullList: {
    flex: 1,
  },
  tapChatHint: {
    textAlign: 'center',
    fontSize: 12,
    marginTop: 12,
  },
  activeChatBanner: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 12,
    paddingVertical: 9,
    gap: 10,
  },
  activeBannerName: {
    color: '#FFFFFF',
    fontSize: 14,
    fontWeight: '700',
  },
  activeBannerTime: {
    color: 'rgba(255,255,255,0.85)',
    fontSize: 11,
  },
  activeBannerSub: {
    color: 'rgba(255,255,255,0.9)',
    fontSize: 11.5,
  },
  contactRow: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 8,
    paddingVertical: 6,
    borderRadius: 8,
    borderWidth: 1,
    gap: 9,
  },
  avatarWrap: {
    position: 'relative',
  },
  squareAvatar: {
    width: 32,
    height: 32,
    borderRadius: 6,
    alignItems: 'center',
    justifyContent: 'center',
  },
  squareAvatarText: {
    fontSize: 11.5,
    fontWeight: '800',
  },
  unreadBadge: {
    position: 'absolute',
    top: -4,
    right: -4,
    minWidth: 15,
    height: 15,
    borderRadius: 8,
    backgroundColor: '#EF4444',
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 3,
  },
  unreadText: {
    color: '#FFFFFF',
    fontSize: 9,
    fontWeight: '800',
  },
  contactMeta: {
    flex: 1,
    gap: 1,
  },
  contactTopLine: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  contactName: {
    fontSize: 13,
    fontWeight: '700',
  },
  contactTime: {
    fontSize: 10.5,
    fontWeight: '500',
  },
  contactSub: {
    fontSize: 11,
  },
  chatArea: {
    flex: 1,
  },
  chatContent: {
    padding: 10,
    gap: 8,
  },
  messageRow: {
    flexDirection: 'row',
    alignItems: 'flex-start',
  },
  messageRowLeft: {
    justifyContent: 'flex-start',
    paddingRight: 36,
  },
  messageRowRight: {
    justifyContent: 'flex-end',
    paddingLeft: 36,
  },
  msgAvatar: {
    width: 34,
    height: 34,
    borderRadius: 4,
    marginRight: 4,
  },
  tailLeft: {
    width: 0,
    height: 0,
    borderTopWidth: 8,
    borderLeftWidth: 8,
    borderLeftColor: 'transparent',
  },
  tailRight: {
    width: 0,
    height: 0,
    borderTopWidth: 8,
    borderRightWidth: 8,
    borderRightColor: 'transparent',
  },
  bubble: {
    flexShrink: 1,
    paddingHorizontal: 14,
    paddingVertical: 10,
    borderRadius: 5,
    shadowColor: '#000',
    shadowOffset: { width: 0, height: 1 },
    shadowOpacity: 0.05,
    shadowRadius: 2,
    elevation: 1,
  },
  incomingBubble: {
    borderTopLeftRadius: 0,
  },
  outgoingBubble: {
    borderTopRightRadius: 0,
  },
  bubbleText: {
    fontSize: 13,
    lineHeight: 18,
  },
  toast: {
    position: 'absolute',
    top: 56,
    alignSelf: 'center',
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    paddingHorizontal: 12,
    paddingVertical: 6,
    borderRadius: 16,
    borderWidth: 1,
    zIndex: 20,
  },
  toastText: {
    fontSize: 12,
    fontWeight: '600',
  },
  inputBarWrapper: {
    flexDirection: 'row',
    alignItems: 'flex-end',
    paddingHorizontal: 10,
    paddingVertical: 7,
    borderTopWidth: StyleSheet.hairlineWidth,
    gap: 8,
  },
  inputBox: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
    borderRadius: 18,
    borderWidth: 1,
    paddingHorizontal: 12,
    paddingVertical: 6,
    minHeight: 38,
    maxHeight: 84,
    gap: 8,
  },
  inputScroll: {
    flex: 1,
  },
  inputText: {
    fontSize: 13.5,
    lineHeight: 18,
  },
  sendBtn: {
    width: 38,
    height: 38,
    borderRadius: 19,
    alignItems: 'center',
    justifyContent: 'center',
  },
  modalBackdrop: {
    flex: 1,
    backgroundColor: 'rgba(0,0,0,0.48)',
    alignItems: 'center',
    justifyContent: 'center',
    padding: 24,
  },
  msgModalCard: {
    width: '100%',
    maxWidth: 360,
    borderRadius: 14,
    borderWidth: 1,
    padding: 16,
    gap: 10,
  },
  msgModalTitle: {
    fontSize: 16,
    fontWeight: '800',
  },
  msgModalPreview: {
    fontSize: 13,
    lineHeight: 18,
    padding: 10,
    borderRadius: 9,
    borderWidth: 1,
  },
  msgActionItem: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    paddingHorizontal: 12,
    paddingVertical: 11,
    borderRadius: 10,
    borderWidth: 1,
  },
  msgActionText: {
    fontSize: 14,
    fontWeight: '600',
  },
  msgCancelLink: {
    alignItems: 'center',
    paddingVertical: 6,
  },
  msgCancelText: {
    fontSize: 13,
    fontWeight: '600',
  },
  msgEditInput: {
    minHeight: 80,
    borderRadius: 10,
    borderWidth: 1.5,
    padding: 10,
    fontSize: 14,
    textAlignVertical: 'top',
  },
  msgModalRow: {
    flexDirection: 'row',
    gap: 10,
  },
  msgModalBtn: {
    flex: 1,
    paddingVertical: 11,
    borderRadius: 9,
    alignItems: 'center',
  },
  msgModalBtnText: {
    fontSize: 13.5,
    fontWeight: '700',
  },
});
