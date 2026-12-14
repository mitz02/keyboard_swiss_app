import * as Notifications from 'expo-notifications';
import { Platform } from 'react-native';

import type { IncomingPayment } from '@/hooks/useIncomingPayments';
import { hasAnnounced, markAnnounced } from './paymentAnnouncer';

function toPayment(
  notification: Notifications.Notification,
): IncomingPayment | null {
  const content = notification.request.content;
  const data = (content.data ?? {}) as Record<string, unknown>;

  if (data.type !== 'payment') return null;

  const amount = Number(data.amountNaira);
  if (!Number.isFinite(amount) || amount <= 0) return null;

  const id =
    typeof data.id === 'string' && data.id
      ? data.id
      : notification.request.identifier;
  if (!id) return null;

  const sender =
    typeof data.sender === 'string' && data.sender ? data.sender : null;

  return {
    id,
    amountNaira: Math.round(amount),
    sender,
    createdAt: new Date().toISOString(),
  };
}

function announce(
  notification: Notifications.Notification,
  onPayment: (payment: IncomingPayment) => void,
): void {
  const payment = toPayment(notification);
  if (!payment || hasAnnounced(payment.id)) return;
  markAnnounced(payment.id);
  onPayment(payment);
}

/**
 * Bridges incoming payment pushes to the app's toast + voice announcement.
 *
 * Without these listeners a push only renders a system banner: the custom
 * "money received" popup and TTS voice live in the React tree and were never
 * triggered by a push. Handles the template:
 *  - received while the app is foregrounded,
 *  - tapped while the app is backgrounded,
 *  - tap that cold-launched the app.
 */
export function subscribeToPaymentNotifications(
  onPayment: (payment: IncomingPayment) => void,
): () => void {
  if (Platform.OS === 'web') return () => {};

  const received = Notifications.addNotificationReceivedListener(
    (notification) => announce(notification, onPayment),
  );
  const responded = Notifications.addNotificationResponseReceivedListener(
    (response) => announce(response.notification, onPayment),
  );

  const last = Notifications.getLastNotificationResponse();
  if (last?.notification) {
    announce(last.notification, onPayment);
    Notifications.clearLastNotificationResponse();
  }

  return () => {
    received.remove();
    responded.remove();
  };
}
