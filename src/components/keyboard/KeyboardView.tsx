import React, {
  ComponentRef,
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import {
  Animated,
  ImageBackground,
  Modal,
  PanResponder,
  Pressable,
  StyleSheet,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import {
  BibleLightningBurst,
  BibleLightningOverlay,
} from '@/components/keyboard/BibleLightningOverlay';
import { EmojiPicker } from '@/components/keyboard/EmojiPicker';
import { KeyboardToolbar } from '@/components/keyboard/KeyboardToolbar';
import {
  KeyBurst,
  KeyEffectsOverlay,
} from '@/components/keyboard/KeyEffectsOverlay';
import { LetterLayout } from '@/components/keyboard/LetterLayout';
import { KeyPreview, KeyPreviewRect } from '@/components/keyboard/KeyPreview';
import { KeyPreviewContext } from '@/components/keyboard/KeyPreviewContext';
import {
  NeonLoveBurst,
  NeonLoveOverlay,
} from '@/components/keyboard/NeonLoveOverlay';
import {
  PinkGlassBurst,
  PinkGlassOverlay,
} from '@/components/keyboard/PinkGlassOverlay';
import { SuggestionRow } from '@/components/keyboard/SuggestionRow';
import { SymbolLayout } from '@/components/keyboard/SymbolLayout';
import { AIAssistantPanel } from '@/components/panels/AIAssistantPanel';
import { AirtimeDataPanel } from '@/components/panels/AirtimeDataPanel';
import { CataloguePanel } from '@/components/panels/CataloguePanel';
import { ClipboardPanel } from '@/components/panels/ClipboardPanel';
import { DebtTrackerPanel } from '@/components/panels/DebtTrackerPanel';
import { MenuToolsPanel } from '@/components/panels/MenuToolsPanel';
import { QuickRepliesPanel } from '@/components/panels/QuickRepliesPanel';
import { ReceiptGeneratorPanel } from '@/components/panels/ReceiptGeneratorPanel';
import { SendMoneyPanel, type PayMode } from '@/components/panels/SendMoneyPanel';
import { WalletPanel } from '@/components/panels/WalletPanel';
import { SettingsPanel } from '@/components/panels/SettingsPanel';
import { StockManagerPanel } from '@/components/panels/StockManagerPanel';
import { VoicePanel } from '@/components/panels/VoicePanel';
import {
  KEY_HEIGHT_BY_PRESET,
  KeyboardPalette,
  PANEL_HEIGHT_BY_PRESET,
} from '@/constants/keyboardTheme';
import {
  PredictionCandidate,
  PredictionResult,
  UndoAutocorrectState,
} from '@/services/prediction/types';
import {
  ClipboardEntry,
  CustomerDebt,
  KeyboardLayoutMode,
  KeyboardSettings,
  QuickReply,
  ShiftState,
  ToolbarPanelId,
} from '@/types/keyboard';
import { Product } from '@/types/product';

const NEON_LOVE_BG = require('../../../assets/images/neon_love_bg.jpg');
const PINK_GLASS_BG = require('../../../assets/images/pink_glass_bg.jpg');
const BIBLE_LIGHTNING_BG = require('../../../assets/images/bible_lightning_bg.jpg');

interface KeyboardViewProps {
  palette: KeyboardPalette;
  currentText: string;
  lastCustomerMessage?: string;
  layoutMode: KeyboardLayoutMode;
  shiftState: ShiftState;
  activePanel: ToolbarPanelId;
  settings: KeyboardSettings;
  products: Product[];
  recentProductIds: string[];
  selectedProduct: Product | null;
  clipboardEntries: ClipboardEntry[];
  quickReplies: QuickReply[];
  onKeyPress: (char: string) => void;
  onBackspace: () => void;
  onBackspaceWord: () => void;
  onShiftPress: () => void;
  onEnter: () => void;
  onChangeLayout: (mode: KeyboardLayoutMode) => void;
  onSelectPanel: (panel: ToolbarPanelId) => void;
  predictionResult: PredictionResult;
  undoAutocorrect?: UndoAutocorrectState | null;
  onSelectSuggestion: (candidate: PredictionCandidate) => void;
  onUndoAutocorrect?: () => void;
  onAddUnknownWord?: (word: string) => void;
  onAcceptSentenceCompletion?: (sentence: string) => void;
  onInsertText: (text: string, replaceAll?: boolean) => void;
  /** Capture message-box text before a voice session starts. */
  onVoiceSessionStart?: () => void;
  /** Replace the voice portion of the message box with live transcript. */
  onVoiceLiveTranscription?: (voiceText: string) => void;
  /** Voice session ended; cancelled=true restores the baseline. */
  onVoiceSessionEnd?: (voiceText: string, cancelled: boolean) => void;
  onCopyText: (text: string) => void;
  onSelectProduct: (product: Product | null) => void;
  onInsertProductText: (productId: string, text: string) => void;
  onAddProduct: (product: Product) => void;
  onAdjustStock: (productId: string, delta: number) => void;
  debts: CustomerDebt[];
  onAddDebt: (debt: Omit<CustomerDebt, 'id' | 'updatedAt'>) => void;
  onRecordDebtPayment: (id: string, amountNaira: number) => void;
  onDeleteDebt: (id: string) => void;
  onDeleteClipboardEntry: (id: string) => void;
  onSaveCurrentToClipboard: () => void;
  onAddQuickReply: (reply: Omit<QuickReply, 'id'>) => void;
  onUpdateQuickReply: (reply: QuickReply) => void;
  onDeleteQuickReply: (id: string) => void;
  onUpdateSettings: (patch: Partial<KeyboardSettings>) => void;
  onClearLearningData?: () => void;
}

export function KeyboardView({
  palette,
  currentText,
  lastCustomerMessage,
  layoutMode,
  shiftState,
  activePanel,
  settings,
  products,
  recentProductIds,
  selectedProduct,
  clipboardEntries,
  quickReplies,
  onKeyPress,
  onBackspace,
  onBackspaceWord,
  onShiftPress,
  onEnter,
  onChangeLayout,
  onSelectPanel,
  predictionResult,
  undoAutocorrect,
  onSelectSuggestion,
  onUndoAutocorrect,
  onAddUnknownWord,
  onAcceptSentenceCompletion,
  onInsertText,
  onVoiceSessionStart,
  onVoiceLiveTranscription,
  onVoiceSessionEnd,
  onCopyText,
  onSelectProduct,
  onInsertProductText,
  onAddProduct,
  onAdjustStock,
  debts,
  onAddDebt,
  onRecordDebtPayment,
  onDeleteDebt,
  onDeleteClipboardEntry,
  onSaveCurrentToClipboard,
  onAddQuickReply,
  onUpdateQuickReply,
  onDeleteQuickReply,
  onUpdateSettings,
  onClearLearningData,
}: KeyboardViewProps) {
  const keyHeight = KEY_HEIGHT_BY_PRESET[settings.keyboardHeight];
  const panelHeight = PANEL_HEIGHT_BY_PRESET[settings.keyboardHeight];
  const isAnimatedTheme = settings.theme === 'emerald_fx';
  const isCyberRgb = settings.theme === 'cyber_rgb';
  const isNeonLove = settings.theme === 'neon_love';
  const isPinkGlass = settings.theme === 'pink_glass';
  const isBibleLightning = settings.theme === 'bible_lightning';
  const isRgbAnimActive = isCyberRgb && settings.rgbAnimationEnabled;

  const [rgbColorStep, setRgbColorStep] = useState(0);
  const [rgbPulseAnim] = useState(() => new Animated.Value(1));

  useEffect(() => {
    if (!isRgbAnimActive) {
      rgbPulseAnim.setValue(1);
      return;
    }

    const pulseDuration = settings.rgbSpeed === 'medium' ? 1400 : 2400;
    const pulseLoop = Animated.loop(
      Animated.sequence([
        Animated.timing(rgbPulseAnim, {
          toValue: 0.86,
          duration: pulseDuration,
          useNativeDriver: true,
        }),
        Animated.timing(rgbPulseAnim, {
          toValue: 1,
          duration: pulseDuration,
          useNativeDriver: true,
        }),
      ]),
    );
    pulseLoop.start();

    const cycleMs = settings.rgbSpeed === 'medium' ? 1100 : 2200;
    const timer = setInterval(() => {
      setRgbColorStep((prev) => (prev + 1) % 10);
    }, cycleMs);

    return () => {
      pulseLoop.stop();
      clearInterval(timer);
    };
  }, [isRgbAnimActive, settings.rgbSpeed, rgbPulseAnim]);

  const [bursts, setBursts] = useState<KeyBurst[]>([]);
  const [loveBursts, setLoveBursts] = useState<NeonLoveBurst[]>([]);
  const [pinkBursts, setPinkBursts] = useState<PinkGlassBurst[]>([]);
  const [bibleBursts, setBibleBursts] = useState<BibleLightningBurst[]>([]);
  const burstIdRef = useRef(0);

  const rootContainerRef = useRef<ComponentRef<typeof View>>(null);
  const [keyboardFrameHeight, setKeyboardFrameHeight] = useState(0);
  const [payMode, setPayMode] = useState<PayMode>('choose');
  const effectivePayMode = activePanel === 'send_money' ? payMode : 'voice';

  const handleSelectPanel = useCallback(
    (panel: ToolbarPanelId) => {
      // Every panel switch resets Pay to its method chooser sub-panel.
      setPayMode('choose');
      onSelectPanel(panel);
    },
    [onSelectPanel],
  );
  const [keyPreview, setKeyPreview] = useState<
    (KeyPreviewRect & { id: number; label: string }) | null
  >(null);
  const previewTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const previewIdRef = useRef(0);

  const showKeyPreview = useCallback((label: string, rect: KeyPreviewRect) => {
    const id = ++previewIdRef.current;
    setKeyPreview({ id, label, ...rect });
    if (previewTimerRef.current) {
      clearTimeout(previewTimerRef.current);
    }
    previewTimerRef.current = setTimeout(() => {
      setKeyPreview((prev) => (prev && prev.id === id ? null : prev));
    }, 420);
  }, []);

  useEffect(() => {
    return () => {
      if (previewTimerRef.current) {
        clearTimeout(previewTimerRef.current);
      }
    };
  }, []);

  const previewApi = useMemo(
    () => ({ containerRef: rootContainerRef, show: showKeyPreview }),
    [showKeyPreview],
  );

  const spawnBurst = useCallback(
    (label: string) => {
      if (isBibleLightning) {
        const id = ++burstIdRef.current;
        const xPercent = 8 + ((id * 23 + (label.charCodeAt(0) || 0) * 11) % 82);
        const colors = ['#38BDF8', '#7DD3FC', '#FBBF24', '#60A5FA', '#FDE68A'];
        const symbols = ['⚡', '✦', '✧', '⚡', '✦'];
        setBibleBursts((prev) => [
          ...prev.slice(-7),
          {
            id,
            xPercent,
            color: colors[id % colors.length],
            symbol: symbols[id % symbols.length],
          },
        ]);
        setTimeout(() => {
          setBibleBursts((prev) => prev.filter((b) => b.id !== id));
        }, 700);
        return;
      }
      if (isPinkGlass) {
        const id = ++burstIdRef.current;
        const xPercent = 8 + ((id * 23 + (label.charCodeAt(0) || 0) * 11) % 82);
        const colors = ['#EC4899', '#F472B6', '#FB7185', '#DB2777', '#F9A8D4'];
        const symbols = ['🌸', '✨', '♡', '🌸', '✦'];
        setPinkBursts((prev) => [
          ...prev.slice(-7),
          {
            id,
            xPercent,
            color: colors[id % colors.length],
            symbol: symbols[id % symbols.length],
          },
        ]);
        setTimeout(() => {
          setPinkBursts((prev) => prev.filter((b) => b.id !== id));
        }, 780);
        return;
      }
      if (isNeonLove) {
        const id = ++burstIdRef.current;
        const xPercent = 8 + ((id * 23 + (label.charCodeAt(0) || 0) * 11) % 82);
        const colors = ['#38BDF8', '#C084FC', '#EC4899', '#E879F9', '#60A5FA'];
        const symbols = ['♡', '🦋', '✦', '♡', '💜'];
        setLoveBursts((prev) => [
          ...prev.slice(-7),
          {
            id,
            xPercent,
            color: colors[id % colors.length],
            symbol: symbols[id % symbols.length],
          },
        ]);
        setTimeout(() => {
          setLoveBursts((prev) => prev.filter((b) => b.id !== id));
        }, 800);
        return;
      }
      if (!isAnimatedTheme) return;
      const id = ++burstIdRef.current;
      const xPercent = 10 + ((id * 29 + (label.charCodeAt(0) || 0) * 13) % 78);
      setBursts((prev) => [
        ...prev.slice(-7),
        {
          id,
          label,
          xPercent,
          effectStyle: settings.keyEffectStyle ?? 'all',
        },
      ]);
      setTimeout(() => {
        setBursts((prev) => prev.filter((b) => b.id !== id));
      }, 650);
    },
    [
      isAnimatedTheme,
      isNeonLove,
      isPinkGlass,
      isBibleLightning,
      settings.keyEffectStyle,
    ],
  );

  const handleAnimatedKeyPress = useCallback(
    (char: string) => {
      spawnBurst(char);
      onKeyPress(char);
    },
    [spawnBurst, onKeyPress],
  );

  // Stable identities — without these the memoized layouts re-render on every
  // keystroke because a fresh function identity is passed down each time.
  const handleBackspaceWithBurst = useCallback(() => {
    spawnBurst('⌫');
    onBackspace();
  }, [spawnBurst, onBackspace]);

  const handleSwitchSymbols = useCallback(
    () => onChangeLayout('symbols'),
    [onChangeLayout],
  );

  const handleSwitchLetters = useCallback(
    () => onChangeLayout('letters'),
    [onChangeLayout],
  );

  const handleToggleSecondary = useCallback(
    () =>
      onChangeLayout(layoutMode === 'symbols' ? 'symbols_more' : 'symbols'),
    [onChangeLayout, layoutMode],
  );

  const handleOpenEmoji = useCallback(
    () => onSelectPanel('emoji'),
    [onSelectPanel],
  );

  const handleMoreOptions = useCallback(
    () => onSelectPanel('quick_replies'),
    [onSelectPanel],
  );

  // Stable identities so VoicePanel effects don't restart on every parent render
  const handleVoiceLiveTranscription = useCallback(
    (voiceText: string) => {
      onVoiceLiveTranscription?.(voiceText);
    },
    [onVoiceLiveTranscription],
  );

  const handleVoiceSessionEnd = useCallback(
    (voiceText: string, cancelled: boolean) => {
      onVoiceSessionEnd?.(voiceText, cancelled);
      onSelectPanel('none');
    },
    [onVoiceSessionEnd, onSelectPanel],
  );

  const handleVoiceBackToKeyboard = useCallback(() => {
    onSelectPanel('none');
  }, [onSelectPanel]);

  const isFullModalOpen =
    activePanel !== 'none' &&
    activePanel !== 'emoji' &&
    activePanel !== 'voice' &&
    !(
      activePanel === 'send_money' &&
      (effectivePayMode === 'voice' || effectivePayMode === 'choose')
    );

  const panResponder = useMemo(
    () =>
      PanResponder.create({
        onMoveShouldSetPanResponder: (_, gesture) => gesture.dy > 14,
        onPanResponderRelease: (_, gesture) => {
          if (gesture.dy > 60) {
            onSelectPanel('none');
          }
        },
      }),
    [onSelectPanel],
  );

  const renderFullModalPanel = () => {
    switch (activePanel) {
      case 'menu':
        return (
          <MenuToolsPanel
            palette={palette}
            onSelectPanel={handleSelectPanel}
            onBackToKeyboard={() => onSelectPanel('none')}
          />
        );
      case 'ai':
        return (
          <AIAssistantPanel
            palette={palette}
            currentText={currentText}
            lastCustomerMessage={lastCustomerMessage}
            onInsertText={onInsertText}
            onCopyText={onCopyText}
            onBackToKeyboard={() => onSelectPanel('none')}
          />
        );
      case 'catalogue':
        return (
          <CataloguePanel
            palette={palette}
            products={products}
            recentProductIds={recentProductIds}
            selectedProduct={selectedProduct}
            onSelectProduct={onSelectProduct}
            onInsertProductText={onInsertProductText}
            onAddProduct={onAddProduct}
            onBackToKeyboard={() => onSelectPanel('none')}
          />
        );
      case 'airtime':
        return (
          <AirtimeDataPanel
            palette={palette}
            onInsertToChat={(text) => onInsertText(text, false)}
            onBackToKeyboard={() => onSelectPanel('none')}
          />
        );
      case 'send_money':
        return (
          <SendMoneyPanel
            palette={palette}
            mode={effectivePayMode}
            onModeChange={setPayMode}
            onInsertToChat={(text) => onInsertText(text, false)}
            onBackToKeyboard={() => handleSelectPanel('none')}
          />
        );
      case 'wallet':
        return (
          <WalletPanel
            palette={palette}
            onInsertToChat={(text) => onInsertText(text, false)}
            onBackToKeyboard={() => onSelectPanel('none')}
          />
        );
      case 'receipt':
        return (
          <ReceiptGeneratorPanel
            palette={palette}
            products={products}
            onInsertToChat={(text) => onInsertText(text, false)}
            onBackToKeyboard={() => onSelectPanel('none')}
          />
        );
      case 'stock':
        return (
          <StockManagerPanel
            palette={palette}
            products={products}
            onAdjustStock={onAdjustStock}
            onInsertAvailability={(text) => onInsertText(text, false)}
            onOpenAddProduct={() => onSelectPanel('catalogue')}
            onBackToKeyboard={() => onSelectPanel('none')}
          />
        );
      case 'debt':
        return (
          <DebtTrackerPanel
            palette={palette}
            debts={debts}
            onAddDebt={onAddDebt}
            onRecordPayment={onRecordDebtPayment}
            onDeleteDebt={onDeleteDebt}
            onInsertReminder={(text) => onInsertText(text, false)}
            onBackToKeyboard={() => onSelectPanel('none')}
          />
        );
      case 'clipboard':
        return (
          <ClipboardPanel
            palette={palette}
            entries={clipboardEntries}
            currentText={currentText}
            onInsertEntry={(text) => {
              onInsertText(text, false);
              onSelectPanel('none');
            }}
            onDeleteEntry={onDeleteClipboardEntry}
            onSaveCurrentInput={onSaveCurrentToClipboard}
            onBackToKeyboard={() => onSelectPanel('none')}
          />
        );
      case 'quick_replies':
        return (
          <QuickRepliesPanel
            palette={palette}
            replies={quickReplies}
            onInsertReply={(msg) => {
              onInsertText(msg, false);
              onSelectPanel('none');
            }}
            onAddReply={onAddQuickReply}
            onUpdateReply={onUpdateQuickReply}
            onDeleteReply={onDeleteQuickReply}
            onBackToKeyboard={() => onSelectPanel('none')}
          />
        );
      case 'settings':
        return (
          <SettingsPanel
            palette={palette}
            settings={settings}
            onUpdateSettings={onUpdateSettings}
            onClearLearningData={onClearLearningData}
            onBackToKeyboard={() => onSelectPanel('none')}
          />
        );
      default:
        return null;
    }
  };

  return (
    <KeyPreviewContext.Provider value={previewApi}>
      <View
        ref={rootContainerRef}
        collapsable={false}
        onLayout={(e) => {
          if (activePanel === 'none') {
            setKeyboardFrameHeight(e.nativeEvent.layout.height);
          }
        }}
        style={[styles.container, { backgroundColor: palette.keyboardBg }]}>
        {isAnimatedTheme ? (
          <KeyEffectsOverlay bursts={bursts} accentColor={palette.accent} />
        ) : null}

      {activePanel !== 'voice' &&
      !(
        activePanel === 'send_money' &&
        (effectivePayMode === 'voice' || effectivePayMode === 'choose')
      ) ? (
        <KeyboardToolbar
          activePanel={activePanel}
          onSelectPanel={handleSelectPanel}
          palette={palette}
        />
      ) : null}

      {activePanel === 'emoji' ? (
        <EmojiPicker
          palette={palette}
          panelHeight={panelHeight}
          onSelectEmoji={onKeyPress}
          onBackspace={onBackspace}
          onBackToKeyboard={() => handleSelectPanel('none')}
        />
      ) : activePanel === 'voice' ? (
        <VoicePanel
          palette={palette}
          panelHeight={
            keyboardFrameHeight > 0 ? keyboardFrameHeight : panelHeight + 40
          }
          onSessionStart={onVoiceSessionStart}
          onLiveTranscription={handleVoiceLiveTranscription}
          onSessionEnd={handleVoiceSessionEnd}
          onBackToKeyboard={handleVoiceBackToKeyboard}
        />
      ) : activePanel === 'send_money' &&
        (effectivePayMode === 'voice' || effectivePayMode === 'choose') ? (
        <SendMoneyPanel
          palette={palette}
          mode={effectivePayMode}
          onModeChange={setPayMode}
          panelHeight={
            keyboardFrameHeight > 0 ? keyboardFrameHeight : panelHeight + 40
          }
          onInsertToChat={(text) => onInsertText(text, false)}
          onBackToKeyboard={() => handleSelectPanel('none')}
        />
      ) : isNeonLove || isPinkGlass || isBibleLightning ? (
        <ImageBackground
          source={
            isPinkGlass
              ? PINK_GLASS_BG
              : isBibleLightning
                ? BIBLE_LIGHTNING_BG
                : NEON_LOVE_BG
          }
          resizeMode="cover"
          style={styles.neonLoveBg}>
          {isPinkGlass ? (
            <PinkGlassOverlay bursts={pinkBursts} />
          ) : isBibleLightning ? (
            <BibleLightningOverlay bursts={bibleBursts} />
          ) : (
            <NeonLoveOverlay bursts={loveBursts} />
          )}
          <View
            style={
              isPinkGlass
                ? styles.pinkGlassScrim
                : isBibleLightning
                  ? styles.bibleLightningScrim
                  : styles.neonLoveScrim
            }>
            {settings.showSuggestions ? (
              <SuggestionRow
                suggestions={predictionResult.suggestions}
                undoAutocorrect={undoAutocorrect}
                unknownWordToAdd={predictionResult.unknownWordToAdd}
                sentenceCompletion={predictionResult.sentenceCompletion}
                onSelectSuggestion={onSelectSuggestion}
                onUndoAutocorrect={onUndoAutocorrect}
                onAddUnknownWord={onAddUnknownWord}
                onAcceptSentenceCompletion={onAcceptSentenceCompletion}
                onMoreOptions={handleMoreOptions}
                palette={palette}
              />
            ) : null}

            {layoutMode === 'letters' ? (
              <LetterLayout
                palette={palette}
                keyHeight={keyHeight}
                shiftState={shiftState}
                showNumberRow={settings.showNumberRow}
                showKeyBorders={settings.showKeyBorders}
                vibration={settings.vibration}
                animatedSmash={isAnimatedTheme}
                keyboardFont={settings.keyboardFont}
                onKeyPress={handleAnimatedKeyPress}
                onBackspace={handleBackspaceWithBurst}
                onBackspaceWord={onBackspaceWord}
                onShiftPress={onShiftPress}
                onEnter={onEnter}
                onSwitchSymbols={handleSwitchSymbols}
                onOpenEmoji={handleOpenEmoji}
              />
            ) : (
              <SymbolLayout
                palette={palette}
                keyHeight={keyHeight}
                isSecondary={layoutMode === 'symbols_more'}
                showKeyBorders={settings.showKeyBorders}
                vibration={settings.vibration}
                animatedSmash={isAnimatedTheme}
                keyboardFont={settings.keyboardFont}
                onKeyPress={handleAnimatedKeyPress}
                onBackspace={handleBackspaceWithBurst}
                onBackspaceWord={onBackspaceWord}
                onEnter={onEnter}
                onToggleSecondary={handleToggleSecondary}
                onSwitchLetters={handleSwitchLetters}
              />
            )}
          </View>
        </ImageBackground>
      ) : (
        <View>
          {settings.showSuggestions ? (
            <SuggestionRow
              suggestions={predictionResult.suggestions}
              undoAutocorrect={undoAutocorrect}
              unknownWordToAdd={predictionResult.unknownWordToAdd}
              sentenceCompletion={predictionResult.sentenceCompletion}
              onSelectSuggestion={onSelectSuggestion}
              onUndoAutocorrect={onUndoAutocorrect}
              onAddUnknownWord={onAddUnknownWord}
              onAcceptSentenceCompletion={onAcceptSentenceCompletion}
              onMoreOptions={handleMoreOptions}
              palette={palette}
            />
          ) : null}

          {layoutMode === 'letters' ? (
            <LetterLayout
              palette={palette}
              keyHeight={keyHeight}
              shiftState={shiftState}
              showNumberRow={settings.showNumberRow}
              showKeyBorders={settings.showKeyBorders}
              vibration={settings.vibration}
              animatedSmash={isAnimatedTheme}
              rgbColorPreset={settings.rgbColorPreset}
              rgbColorStep={isRgbAnimActive ? rgbColorStep : 0}
              rgbPulseAnim={isRgbAnimActive ? rgbPulseAnim : undefined}
              rgbGlowIntensity={settings.rgbGlowIntensity}
              keyboardFont={settings.keyboardFont}
              onKeyPress={handleAnimatedKeyPress}
              onBackspace={handleBackspaceWithBurst}
              onBackspaceWord={onBackspaceWord}
              onShiftPress={onShiftPress}
              onEnter={onEnter}
              onSwitchSymbols={handleSwitchSymbols}
              onOpenEmoji={handleOpenEmoji}
            />
          ) : (
            <SymbolLayout
              palette={palette}
              keyHeight={keyHeight}
              isSecondary={layoutMode === 'symbols_more'}
              showKeyBorders={settings.showKeyBorders}
              vibration={settings.vibration}
              animatedSmash={isAnimatedTheme}
              rgbColorPreset={settings.rgbColorPreset}
              rgbColorStep={isRgbAnimActive ? rgbColorStep : 0}
              rgbPulseAnim={isRgbAnimActive ? rgbPulseAnim : undefined}
              rgbGlowIntensity={settings.rgbGlowIntensity}
              keyboardFont={settings.keyboardFont}
              onKeyPress={handleAnimatedKeyPress}
              onBackspace={handleBackspaceWithBurst}
              onBackspaceWord={onBackspaceWord}
              onEnter={onEnter}
              onToggleSecondary={handleToggleSecondary}
              onSwitchLetters={handleSwitchLetters}
            />
          )}
        </View>
      )}

      {/* Full-page Swipe-Up Modal for Services */}
      <Modal
        visible={isFullModalOpen}
        animationType="slide"
        presentationStyle="fullScreen"
        onRequestClose={() => onSelectPanel('none')}>
        <SafeAreaView
          edges={['top', 'bottom', 'left', 'right']}
          style={[styles.modalSafe, { backgroundColor: palette.screenBg }]}>
          <Pressable
            {...panResponder.panHandlers}
            onPress={() => onSelectPanel('none')}
            style={[
              styles.dragHandleBar,
              { backgroundColor: palette.headerBg },
            ]}>
            <View
              style={[styles.dragHandle, { backgroundColor: palette.textMuted }]}
            />
          </Pressable>
          <View style={styles.modalBody}>{renderFullModalPanel()}</View>
        </SafeAreaView>
      </Modal>

        {keyPreview ? (
          <KeyPreview
            key={keyPreview.id}
            label={keyPreview.label}
            rect={{
              x: keyPreview.x,
              y: keyPreview.y,
              width: keyPreview.width,
              height: keyPreview.height,
            }}
            palette={palette}
            keyboardFont={settings.keyboardFont}
          />
        ) : null}
      </View>
    </KeyPreviewContext.Provider>
  );
}

const styles = StyleSheet.create({
  container: {
    width: '100%',
  },
  neonLoveBg: {
    width: '100%',
    overflow: 'hidden',
  },
  neonLoveScrim: {
    backgroundColor: 'rgba(5, 2, 12, 0.24)',
  },
  pinkGlassScrim: {
    backgroundColor: 'rgba(255, 240, 246, 0.14)',
  },
  bibleLightningScrim: {
    backgroundColor: 'rgba(3, 7, 18, 0.22)',
  },
  modalSafe: {
    flex: 1,
  },
  dragHandleBar: {
    alignItems: 'center',
    justifyContent: 'center',
    paddingTop: 8,
    paddingBottom: 6,
  },
  dragHandle: {
    width: 42,
    height: 4,
    borderRadius: 2,
    opacity: 0.45,
  },
  modalBody: {
    flex: 1,
  },
});
