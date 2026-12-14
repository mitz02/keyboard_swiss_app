import type { Session } from '@supabase/supabase-js';
import { Platform } from 'react-native';

import {
  clearPaymentSessionFromNative,
  syncPaymentSessionToNative,
} from './nativeKeyboardBridge';
import { supabase } from './supabase';

const SUPABASE_URL = process.env.EXPO_PUBLIC_SUPABASE_URL ?? '';
const SUPABASE_ANON_KEY = process.env.EXPO_PUBLIC_SUPABASE_ANON_KEY ?? '';

let subscribed = false;

function mirror(session: Session | null): void {
  if (!SUPABASE_URL || !SUPABASE_ANON_KEY) return;
  if (session?.access_token && session.refresh_token && session.user?.id) {
    void syncPaymentSessionToNative({
      vendorId: session.user.id,
      accessToken: session.access_token,
      refreshToken: session.refresh_token,
      supabaseUrl: SUPABASE_URL,
      anonKey: SUPABASE_ANON_KEY,
    });
  } else {
    void clearPaymentSessionFromNative();
  }
}

/**
 * Keeps the keyboard's native payment poller authenticated.
 *
 * The IME cannot use the RN JS Supabase client, so we copy the vendor id and
 * tokens into shared prefs whenever the session is created or refreshed. The
 * native poller then refreshes the token itself when it expires.
 */
export function startPaymentSessionSync(): () => void {
  if (Platform.OS !== 'android' || subscribed) return () => {};
  subscribed = true;

  void supabase.auth.getSession().then(({ data }) => mirror(data.session));

  const { data } = supabase.auth.onAuthStateChange((_event, session) => {
    mirror(session);
  });

  return () => {
    data.subscription.unsubscribe();
    subscribed = false;
  };
}
