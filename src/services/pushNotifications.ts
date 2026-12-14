import * as Notifications from 'expo-notifications';
import { AndroidImportance } from 'expo-notifications';
import Constants from 'expo-constants';
import { Platform } from 'react-native';
import { registerPushToken } from './paymentsApi';

Notifications.setNotificationHandler({
  handleNotification: async () => ({
    shouldPlaySound: true,
    shouldSetBadge: false,
    shouldShowBanner: true,
    shouldShowList: true,
  }),
});

let channelReady = false;
let inFlight: Promise<string | null> | null = null;
let tokenRefreshSub: { remove(): void } | null = null;

async function ensurePaymentChannel(): Promise<void> {
  if (Platform.OS !== 'android' || channelReady) return;
  // Must exist before requesting the token on Android 13+, or the OS
  // notification-permission prompt never appears.
  await Notifications.setNotificationChannelAsync('payments', {
    name: 'Payment alerts',
    importance: AndroidImportance.HIGH,
    vibrationPattern: [0, 250, 250, 250],
    lightColor: '#25C16F',
  });
  channelReady = true;
}

function resolveProjectId(): string | null {
  return (
    Constants.expoConfig?.extra?.eas?.projectId ??
    (Constants as { easConfig?: { projectId?: string } }).easConfig?.projectId ??
    null
  );
}

async function withRetry<T>(
  fn: () => Promise<T>,
  attempts: number,
): Promise<T | null> {
  for (let i = 0; i < attempts; i++) {
    try {
      return await fn();
    } catch (e) {
      if (i === attempts - 1) {
        console.warn(
          '[push] registration failed after',
          attempts,
          'attempts:',
          e instanceof Error ? e.message : e,
        );
        return null;
      }
      await new Promise((r) => setTimeout(r, 600 * (i + 1)));
    }
  }
  return null;
}

async function doRegister(): Promise<string | null> {
  try {
    await ensurePaymentChannel();
  } catch (e) {
    console.warn('[push] channel creation failed:', e instanceof Error ? e.message : e);
  }

  const { status: existing } = await Notifications.getPermissionsAsync();
  let status = existing;
  if (status !== 'granted') {
    status = (await Notifications.requestPermissionsAsync()).status;
  }
  if (status !== 'granted') {
    console.warn('[push] permission not granted:', status);
    return null;
  }

  const projectId = resolveProjectId();
  if (!projectId) {
    console.warn('[push] no projectId resolved from Constants');
    return null;
  }
  console.log('[push] projectId:', projectId);

  return withRetry(async () => {
    const { data: token } = await Notifications.getExpoPushTokenAsync({
      projectId,
    });
    console.log('[push] expo push token:', token);
    await registerPushToken(token);
    console.log('[push] token registered with backend OK');
    return token;
  }, 3);
}

/**
 * Ask for push permission, fetch the Expo push token, and register it with the
 * backend so payment webhooks can reach this device.
 *
 * Idempotent and retryable: concurrent calls share one attempt, and a failed
 * attempt does not block later calls (e.g. after the network returns).
 */
export async function registerForPushNotifications(): Promise<string | null> {
  if (Platform.OS === 'web') return null;
  if (inFlight) return inFlight;
  inFlight = doRegister().finally(() => {
    inFlight = null;
  });
  return inFlight;
}

/**
 * Re-register whenever FCM rotates the underlying push token. Browsers/devices
 * can roll tokens while the app is running; without this the backend keeps an
 * expired token and pushes silently fail until the next cold start.
 */
export function subscribeToPushTokenRefresh(): () => void {
  if (Platform.OS === 'web' || tokenRefreshSub) return () => {};
  tokenRefreshSub = Notifications.addPushTokenListener(() => {
    void registerForPushNotifications();
  });
  return () => {
    tokenRefreshSub?.remove();
    tokenRefreshSub = null;
  };
}
