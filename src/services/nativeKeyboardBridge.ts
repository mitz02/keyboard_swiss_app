import { NativeModules, Platform } from 'react-native';

import { KeyboardSettings, QuickReply } from '@/types/keyboard';
import { Product } from '@/types/product';

export interface NativeKeyboardStatus {
  isAvailable: boolean;
  isEnabled: boolean;
  isDefault: boolean;
  imeId: string;
}

interface KoraKeyBridgeInterface {
  getKeyboardStatus(): Promise<{
    isEnabled: boolean;
    isDefault: boolean;
    imeId: string;
  }>;
  openInputMethodSettings(): Promise<boolean>;
  showInputMethodPicker(): Promise<boolean>;
  syncSettings(settingsJson: string): Promise<boolean>;
  syncProducts(productsJson: string): Promise<boolean>;
  syncQuickReplies(quickRepliesJson: string): Promise<boolean>;
}

const nativeBridge: KoraKeyBridgeInterface | undefined =
  Platform.OS === 'android'
    ? (NativeModules.KoraKeyBridge as KoraKeyBridgeInterface | undefined)
    : undefined;

export async function getNativeKeyboardStatus(): Promise<NativeKeyboardStatus> {
  if (!nativeBridge) {
    return {
      isAvailable: false,
      isEnabled: false,
      isDefault: false,
      imeId: 'com.korakey.vendorassistant/.ime.KoraKeyInputMethodService',
    };
  }
  try {
    const res = await nativeBridge.getKeyboardStatus();
    return {
      isAvailable: true,
      isEnabled: Boolean(res.isEnabled),
      isDefault: Boolean(res.isDefault),
      imeId: res.imeId,
    };
  } catch {
    return {
      isAvailable: false,
      isEnabled: false,
      isDefault: false,
      imeId: 'com.korakey.vendorassistant/.ime.KoraKeyInputMethodService',
    };
  }
}

export async function openAndroidKeyboardSettings(): Promise<boolean> {
  if (!nativeBridge) return false;
  try {
    return await nativeBridge.openInputMethodSettings();
  } catch {
    return false;
  }
}

export async function openAndroidKeyboardPicker(): Promise<boolean> {
  if (!nativeBridge) return false;
  try {
    return await nativeBridge.showInputMethodPicker();
  } catch {
    return false;
  }
}

export async function syncSettingsToNative(
  settings: KeyboardSettings,
): Promise<void> {
  if (!nativeBridge) return;
  try {
    await nativeBridge.syncSettings(JSON.stringify(settings));
  } catch {
    // Non-fatal
  }
}

export async function syncProductsToNative(products: Product[]): Promise<void> {
  if (!nativeBridge) return;
  try {
    const lightweight = products.map((p) => ({
      id: p.id,
      name: p.name,
      priceNaira: p.priceNaira,
      category: p.category,
      availability: p.availability,
      description: p.description,
      imageUri: p.imageUri ?? '',
    }));
    await nativeBridge.syncProducts(JSON.stringify(lightweight));
  } catch {
    // Non-fatal
  }
}

export async function syncQuickRepliesToNative(
  replies: QuickReply[],
): Promise<void> {
  if (!nativeBridge) return;
  try {
    await nativeBridge.syncQuickReplies(JSON.stringify(replies));
  } catch {
    // Non-fatal
  }
}
