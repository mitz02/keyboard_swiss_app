import { useEffect, useRef } from 'react';

import { listTransactions } from '@/services/paymentsApi';
import { supabase } from '@/services/supabase';

export interface IncomingPayment {
  id: string;
  amountNaira: number;
  sender: string | null;
  createdAt: string;
}

const POLL_INTERVAL_MS = 10_000;

/**
 * Watches for newly credited inbound payments for the signed-in vendor.
 *
 * Primary path: Supabase realtime `INSERT` on `payment_transactions`
 * (RLS already scopes rows to the vendor). If the realtime channel fails
 * to connect, falls back to polling the transactions endpoint every 10s.
 * Existing history is seeded silently so only genuinely new credits fire.
 */
export function useIncomingPayments(
  userId: string | null,
  onPayment: (payment: IncomingPayment) => void,
) {
  const seenRef = useRef<Set<string>>(new Set());
  const onPaymentRef = useRef(onPayment);
  useEffect(() => {
    onPaymentRef.current = onPayment;
  }, [onPayment]);

  useEffect(() => {
    if (!userId) return;

    let cancelled = false;
    let pollTimer: ReturnType<typeof setInterval> | null = null;
    let channel: ReturnType<typeof supabase.channel> | null = null;

    const announce = (row: {
      id: string;
      type: string;
      amount_kobo: number;
      counterparty_name?: string | null;
      created_at?: string;
    }) => {
      if (cancelled || row.type !== 'credit') return;
      if (seenRef.current.has(row.id)) return;
      seenRef.current.add(row.id);
      onPaymentRef.current({
        id: row.id,
        amountNaira: Math.round((row.amount_kobo ?? 0) / 100),
        sender: row.counterparty_name ?? null,
        createdAt: row.created_at ?? new Date().toISOString(),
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
      pollTimer = setInterval(() => {
        void listTransactions('credit')
          .then(({ transactions }) => {
            // Newest first — walk in reverse so oldest new credit announces first.
            for (let i = transactions.length - 1; i >= 0; i--) {
              const t = transactions[i];
              if (!seenRef.current.has(t.id)) {
                announce({
                  id: t.id,
                  type: t.type,
                  amount_kobo: t.amountNaira * 100,
                  counterparty_name: t.counterpartyName,
                  created_at: t.createdAt,
                });
              }
            }
          })
          .catch(() => {
            // Transient network failure — retry on next tick.
          });
      }, POLL_INTERVAL_MS);
    };

    const seedAndWatch = async () => {
      // Seed seen ids from history so past credits never announce.
      try {
        const { transactions } = await listTransactions();
        if (cancelled) return;
        for (const t of transactions) seenRef.current.add(t.id);
      } catch {
        // Seeding is best-effort; realtime/poll still work below.
      }
      if (cancelled) return;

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
            announce(payload.new as Parameters<typeof announce>[0]);
          },
        )
        .subscribe((status) => {
          if (cancelled) return;
          if (status === 'SUBSCRIBED') {
            stopPolling();
          } else if (status === 'CHANNEL_ERROR' || status === 'TIMED_OUT') {
            startPolling();
          }
        });
    };

    void seedAndWatch();

    return () => {
      cancelled = true;
      stopPolling();
      if (channel) void supabase.removeChannel(channel);
    };
  }, [userId]);
}
