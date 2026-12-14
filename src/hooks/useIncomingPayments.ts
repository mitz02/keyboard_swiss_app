import { useEffect, useRef } from 'react';

import { listTransactions } from '@/services/paymentsApi';
import { hasAnnounced, markAnnounced } from '@/services/paymentAnnouncer';
import { supabase } from '@/services/supabase';

export interface IncomingPayment {
  id: string;
  amountNaira: number;
  sender: string | null;
  createdAt: string;
}

const POLL_INTERVAL_MS = 10_000;

interface PaymentRow {
  id?: string;
  transaction_reference?: string | null;
  type: string;
  amount_kobo: number;
  counterparty_name?: string | null;
  created_at?: string;
}

/**
 * Watches for newly credited inbound payments for the signed-in vendor.
 *
 * Two independent paths, both active at once so a silent failure in one never
 * hides a payment:
 *  - Supabase realtime `INSERT` on `payment_transactions` (instant, requires
 *    the table to be in the `supabase_realtime` publication).
 *  - A 10s poll of the transactions endpoint (always on; works even when
 *    realtime emits nothing).
 *
 * Existing history is seeded silently so only genuinely new credits fire.
 * Duplicates across realtime/poll/push are collapsed by `paymentAnnouncer`.
 */
export function useIncomingPayments(
  userId: string | null,
  onPayment: (payment: IncomingPayment) => void,
) {
  const onPaymentRef = useRef(onPayment);
  useEffect(() => {
    onPaymentRef.current = onPayment;
  }, [onPayment]);

  useEffect(() => {
    if (!userId) return;

    let cancelled = false;
    let pollTimer: ReturnType<typeof setInterval> | null = null;
    let channel: ReturnType<typeof supabase.channel> | null = null;

    const keyOf = (row: { id?: string; transaction_reference?: string | null }) =>
      row.transaction_reference ?? row.id ?? '';

    const announce = (row: PaymentRow) => {
      if (cancelled || row.type !== 'credit') return;
      const key = keyOf(row);
      if (!key || hasAnnounced(key)) return;
      markAnnounced(key);
      onPaymentRef.current({
        id: key,
        amountNaira: Math.round((row.amount_kobo ?? 0) / 100),
        sender: row.counterparty_name ?? null,
        createdAt: row.created_at ?? new Date().toISOString(),
      });
    };

    const pollOnce = () => {
      void listTransactions('credit')
        .then(({ transactions }) => {
          // Newest first — walk in reverse so the oldest new credit announces first.
          for (let i = transactions.length - 1; i >= 0; i--) {
            const t = transactions[i];
            const key = t.transactionReference ?? t.id;
            if (hasAnnounced(key)) continue;
            announce({
              id: t.id,
              transaction_reference: t.transactionReference,
              type: t.type,
              amount_kobo: t.amountNaira * 100,
              counterparty_name: t.counterpartyName,
              created_at: t.createdAt,
            });
          }
        })
        .catch(() => {
          // Transient network failure — retry on next tick.
        });
    };

    const stopPolling = () => {
      if (pollTimer) {
        clearInterval(pollTimer);
        pollTimer = null;
      }
    };

    const startPolling = () => {
      if (pollTimer || cancelled) return;
      pollOnce();
      pollTimer = setInterval(pollOnce, POLL_INTERVAL_MS);
    };

    const seedAndWatch = async () => {
      // Seed seen ids from history so past credits never announce.
      try {
        const { transactions } = await listTransactions();
        if (cancelled) return;
        for (const t of transactions) markAnnounced(t.transactionReference ?? t.id);
      } catch {
        // Seeding is best-effort; realtime/poll still announce new credits.
      }
      if (cancelled) return;

      // Realtime is an accelerator only — polling runs regardless.
      startPolling();

      channel = supabase
        .channel(`payment-txns-${userId}`)
        .on(
          'postgres_changes',
          {
            event: 'INSERT',
            schema: 'public',
            table: 'payment_transactions',
            filter: `vendor_id=eq.${userId}`,
          },
          (payload) => {
            announce(payload.new as PaymentRow);
          },
        )
        .subscribe();
    };

    void seedAndWatch();

    return () => {
      cancelled = true;
      stopPolling();
      if (channel) void supabase.removeChannel(channel);
    };
  }, [userId]);
}
