import { MaterialCommunityIcons } from '@expo/vector-icons';
import React, { useState } from 'react';
import {
  ActivityIndicator,
  KeyboardAvoidingView,
  Platform,
  Pressable,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { supabase } from '@/services/supabase';

const ACCENT = '#00B875';
const ACCENT_SOFT = 'rgba(0, 184, 117, 0.12)';

export function SignInScreen() {
  const [mode, setMode] = useState<'signin' | 'signup'>('signin');
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const isSignUp = mode === 'signup';
  const canSubmit =
    email.trim().length > 3 &&
    password.length >= 6 &&
    (!isSignUp || fullName.trim().length >= 2) &&
    !loading;

  const handleSignIn = async () => {
    if (!canSubmit) return;
    setLoading(true);
    setError(null);
    setNotice(null);
    try {
      if (isSignUp) {
        const { data, error: signUpError } = await supabase.auth.signUp({
          email: email.trim().toLowerCase(),
          password,
          options: { data: { full_name: fullName.trim() } },
        });
        if (signUpError) {
          setError(signUpError.message);
        } else if (!data.session) {
          setNotice('Account created — check your email to confirm, then sign in.');
          setMode('signin');
        }
        // With a session, onAuthStateChange flips the app to the signed-in state.
      } else {
        const { error: signInError } = await supabase.auth.signInWithPassword({
          email: email.trim().toLowerCase(),
          password,
        });
        if (signInError) {
          setError(signInError.message);
        }
      }
    } catch {
      setError('Could not sign in — check your connection');
    } finally {
      setLoading(false);
    }
  };

  const switchMode = (next: 'signin' | 'signup') => {
    setMode(next);
    setError(null);
    setNotice(null);
  };

  return (
    <SafeAreaView style={styles.safe}>
      <KeyboardAvoidingView
        behavior={Platform.OS === 'ios' ? 'padding' : undefined}
        style={styles.flex}>
        <View style={styles.container}>
          <View style={styles.logoBadge}>
            <MaterialCommunityIcons name="keyboard" size={30} color={ACCENT} />
          </View>
          <Text style={styles.title}>
            {isSignUp ? 'Create your account' : 'KoraKey Vendor'}
          </Text>
          <Text style={styles.subtitle}>
            {isSignUp
              ? 'Sign up to accept payments, manage your wallet and business tools'
              : 'Sign in to use payments, wallet and your business tools'}
          </Text>

          <View style={styles.form}>
            {isSignUp && (
              <>
                <Text style={styles.label}>FULL NAME</Text>
                <View style={styles.inputWrap}>
                  <MaterialCommunityIcons
                    name="account-outline"
                    size={18}
                    color="#94A3B8"
                    style={styles.inputIcon}
                  />
                  <TextInput
                    value={fullName}
                    onChangeText={setFullName}
                    autoCapitalize="words"
                    autoComplete="name"
                    placeholder="Amina Bello"
                    placeholderTextColor="#94A3B8"
                    style={styles.input}
                  />
                </View>
              </>
            )}

            <Text style={styles.label}>EMAIL</Text>
            <View style={styles.inputWrap}>
              <MaterialCommunityIcons
                name="email-outline"
                size={18}
                color="#94A3B8"
                style={styles.inputIcon}
              />
              <TextInput
                value={email}
                onChangeText={setEmail}
                autoCapitalize="none"
                autoComplete="email"
                keyboardType="email-address"
                placeholder="vendor@example.com"
                placeholderTextColor="#94A3B8"
                style={styles.input}
              />
            </View>

            <Text style={styles.label}>PASSWORD</Text>
            <View style={styles.inputWrap}>
              <MaterialCommunityIcons
                name="lock-outline"
                size={18}
                color="#94A3B8"
                style={styles.inputIcon}
              />
              <TextInput
                value={password}
                onChangeText={setPassword}
                secureTextEntry={!showPassword}
                autoComplete="password"
                placeholder={isSignUp ? 'At least 6 characters' : 'Your password'}
                placeholderTextColor="#94A3B8"
                style={styles.input}
                onSubmitEditing={handleSignIn}
              />
              <Pressable
                onPress={() => setShowPassword((v) => !v)}
                hitSlop={8}
                accessibilityLabel={showPassword ? 'Hide password' : 'Show password'}>
                <MaterialCommunityIcons
                  name={showPassword ? 'eye-off-outline' : 'eye-outline'}
                  size={18}
                  color="#94A3B8"
                />
              </Pressable>
            </View>

            {error ? (
              <View style={styles.errorBox}>
                <MaterialCommunityIcons name="alert-circle-outline" size={15} color="#DC2626" />
                <Text style={styles.errorText}>{error}</Text>
              </View>
            ) : null}

            {notice ? (
              <View style={styles.noticeBox}>
                <MaterialCommunityIcons name="check-circle-outline" size={15} color="#00B875" />
                <Text style={styles.noticeText}>{notice}</Text>
              </View>
            ) : null}

            <Pressable
              disabled={!canSubmit}
              onPress={handleSignIn}
              style={({ pressed }) => [
                styles.signInBtn,
                {
                  backgroundColor: canSubmit
                    ? pressed
                      ? '#009E63'
                      : ACCENT
                    : '#E2E8F0',
                },
              ]}>
              {loading ? (
                <ActivityIndicator color={canSubmit ? '#FFFFFF' : '#94A3B8'} />
              ) : (
                <Text
                  style={[
                    styles.signInText,
                    { color: canSubmit ? '#FFFFFF' : '#94A3B8' },
                  ]}>
                  {isSignUp ? 'Create Account' : 'Sign In'}
                </Text>
              )}
            </Pressable>
          </View>

          <Pressable onPress={() => switchMode(isSignUp ? 'signin' : 'signup')} hitSlop={8}>
            <Text style={styles.footer}>
              {isSignUp
                ? 'Already have an account? Sign in'
                : 'New vendor? Create an account'}
            </Text>
          </Pressable>
        </View>
      </KeyboardAvoidingView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safe: { flex: 1, backgroundColor: '#F8FAFC' },
  flex: { flex: 1 },
  container: {
    flex: 1,
    paddingHorizontal: 28,
    justifyContent: 'center',
  },
  logoBadge: {
    alignSelf: 'center',
    width: 64,
    height: 64,
    borderRadius: 20,
    backgroundColor: ACCENT_SOFT,
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: 16,
  },
  title: {
    fontSize: 26,
    fontWeight: '800',
    color: '#0F172A',
    textAlign: 'center',
    letterSpacing: -0.5,
  },
  subtitle: {
    fontSize: 14,
    color: '#64748B',
    textAlign: 'center',
    marginTop: 8,
    lineHeight: 20,
    marginBottom: 28,
  },
  form: { gap: 4 },
  label: {
    fontSize: 11,
    fontWeight: '700',
    color: '#64748B',
    letterSpacing: 0.8,
    marginTop: 12,
    marginBottom: 6,
  },
  inputWrap: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: '#FFFFFF',
    borderWidth: 1,
    borderColor: '#E2E8F0',
    borderRadius: 12,
    paddingHorizontal: 14,
  },
  inputIcon: { marginRight: 10 },
  input: {
    flex: 1,
    paddingVertical: 13,
    fontSize: 15,
    color: '#0F172A',
  },
  errorBox: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    backgroundColor: '#FEF2F2',
    borderColor: '#FECACA',
    borderWidth: 1,
    borderRadius: 10,
    padding: 10,
    marginTop: 14,
  },
  errorText: { flex: 1, color: '#DC2626', fontSize: 13 },
  noticeBox: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    backgroundColor: 'rgba(0, 184, 117, 0.08)',
    borderColor: 'rgba(0, 184, 117, 0.35)',
    borderWidth: 1,
    borderRadius: 10,
    padding: 10,
    marginTop: 14,
  },
  noticeText: { flex: 1, color: '#00B875', fontSize: 13 },
  signInBtn: {
    marginTop: 22,
    borderRadius: 12,
    paddingVertical: 15,
    alignItems: 'center',
    justifyContent: 'center',
  },
  signInText: { fontSize: 16, fontWeight: '700' },
  footer: {
    textAlign: 'center',
    color: '#94A3B8',
    fontSize: 12,
    marginTop: 24,
  },
});
