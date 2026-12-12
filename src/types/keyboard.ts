import { LanguageLocale } from '@/services/prediction/types';

export type KeyboardLayoutMode = 'letters' | 'symbols' | 'symbols_more';

export type ShiftState = 'off' | 'on' | 'caps';

export type ToolbarPanelId =
  | 'none'
  | 'menu'
  | 'chat'
  | 'ai'
  | 'voice'
  | 'clipboard'
  | 'emoji'
  | 'catalogue'
  | 'airtime'
  | 'send_money'
  | 'wallet'
  | 'receipt'
  | 'stock'
  | 'debt'
  | 'quick_replies'
  | 'settings';

export interface CustomerDebt {
  id: string;
  customerName: string;
  phone: string;
  itemNote: string;
  totalNaira: number;
  paidNaira: number;
  dueDate: string;
  updatedAt: string;
}

export interface ReceiptLineItem {
  id: string;
  name: string;
  qty: number;
  unitPriceNaira: number;
}

export interface ReceiptBrandProfile {
  businessName: string;
  tagline: string;
  phone: string;
  logoUri: string | null;
  accentColor: string;
}

export type SendMoneyMethod = 'kora_id' | 'bank' | 'voice' | 'scan_qr' | 'create_qr';

export interface BankOption {
  id: string;
  name: string;
  shortCode: string;
  /** NIBSS/NIP bank code used by Squad for lookup & transfers. */
  code: string;
  color: string;
}

export interface PlatformAccount {
  koraId: string;
  fullName: string;
  businessName: string;
  verified: boolean;
}

export type NetworkProviderId = 'mtn' | 'airtel' | 'glo' | '9mobile';

export interface DataBundle {
  id: string;
  network: NetworkProviderId;
  size: string;
  validity: string;
  priceNaira: number;
}

export type KeyboardHeightPreset = 'compact' | 'standard' | 'tall';

export type ThemeMode =
  | 'dark'
  | 'light'
  | 'emerald_fx'
  | 'cyber_rgb'
  | 'neon_love'
  | 'pink_glass'
  | 'bible_lightning';

export type KeyEffectStyle = 'all' | 'fire' | 'emoji' | 'smash';

export type RgbColorPreset = 'spectrum' | 'neon_cyber' | 'fire_pulse' | 'ice_aurora';
export type RgbSpeed = 'slow' | 'medium';
export type RgbGlowIntensity = 'subtle' | 'vivid';
export type KeyboardFontId =
  | 'default'
  | 'rounded'
  | 'serif'
  | 'mono'
  | 'condensed'
  | 'italic';

export interface KeyboardSettings {
  theme: ThemeMode;
  keyboardFont: KeyboardFontId;
  keySound: boolean;
  vibration: boolean;
  showNumberRow: boolean;
  keyboardHeight: KeyboardHeightPreset;
  showKeyBorders: boolean;
  showSuggestions: boolean;
  keyEffectStyle: KeyEffectStyle;
  rgbAnimationEnabled: boolean;
  rgbColorPreset: RgbColorPreset;
  rgbSpeed: RgbSpeed;
  rgbGlowIntensity: RgbGlowIntensity;
  learningEnabled: boolean;
  autocorrectEnabled: boolean;
  sentenceCompletionEnabled: boolean;
  preferredLocales: LanguageLocale[];
  personalDictionary: string[];
}

export interface ClipboardEntry {
  id: string;
  content: string;
  type: 'text' | 'link';
  createdAt: string;
  pinned?: boolean;
}

export type QuickReplyCategory =
  | 'All'
  | 'Sales'
  | 'Payments'
  | 'Delivery'
  | 'Customer Support';

export interface QuickReply {
  id: string;
  title: string;
  message: string;
  category: Exclude<QuickReplyCategory, 'All'>;
}

export type AIActionType =
  | 'improve'
  | 'grammar'
  | 'professional'
  | 'shorter'
  | 'friendlier'
  | 'persuasive'
  | 'translate'
  | 'reply';

export interface AIActionOption {
  id: AIActionType;
  label: string;
  description: string;
  icon: string;
}

export interface AIResult {
  action: AIActionType;
  originalText: string;
  generatedText: string;
  note?: string;
}

export interface ChatMessage {
  id: string;
  sender: 'customer' | 'vendor';
  text: string;
  timestamp: string;
}
