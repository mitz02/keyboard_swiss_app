import { MaterialCommunityIcons } from '@expo/vector-icons';
import * as Clipboard from 'expo-clipboard';
import React, { useCallback, useEffect, useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';

import { PanelHeader } from '@/components/common/PanelHeader';
import { KeyboardPalette } from '@/constants/keyboardTheme';
import {
  ApiError,
  createVirtualAccount,
  getBalance,
  listTransactions,
  listVirtualAccounts,
  type PaymentTransaction,
  type VirtualAccount,
  type WalletBalance,
} from '@/services/paymentsApi';
import { supabase } from '@/services/supabase';

const GREEN = '#00B875';
const GREEN_SOFT = 'rgba(0, 184, 117, 0.12)';

interface WalletPanelProps {
  palette: KeyboardPalette;
  onInsertToChat: (text: string) => void;
  onBackToKeyboard: () => void;
}

interface CreateForm {
  firstName: string;
  lastName: string;
  mobileNum: string;
  dob: string;
  email: string;
  bvn: string;
  gender: '1' | '2';
  address: string;
}

const EMPTY_FORM: CreateForm = {
  firstName: '',
  lastName: '',
  mobileNum: '',
  dob: '',
  email: '',
  bvn: '',
  gender: '1',
  address: '',
};

function formatDate(iso: string): string {
  try {
    return new Date(iso).toLocaleString('en-NG', {
      day: 'numeric',
      month: 'short',
      hour: '2-digit',
      minute: '2-digit',
    });
  } catch {
    return iso;
  }
}

function validateForm(form: CreateForm): string | null {
  if (!form.firstName.trim() || !form.lastName.trim()) return 'First and last name are required';
  if (!/^0\d{10}$/.test(form.mobileNum)) return 'Phone must be 11 digits starting with 0';
  if (!/^\d{2}\/\d{2}\/\d{4}$/.test(form.dob)) return 'Date of birth must be mm/dd/yyyy';
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email)) return 'Enter a valid email';
  if (!/^\d{11}$/.test(form.bvn)) return 'BVN must be 11 digits';
  if (form.address.trim().length < 3) return 'Address is required';
  return null;
}

export function WalletPanel({
  palette,
  onInsertToChat,
  onBackToKeyboard,
}: WalletPanelProps) {
  const [balance, setBalance] = useState<WalletBalance | null>(null);
  const [account, setAccount] = useState<VirtualAccount | null>(null);
  const [transactions, setTransactions] = useState<PaymentTransaction[]>([]);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [showCreateForm, setShowCreateForm] = useState(false);
  const [form, setForm] = useState<CreateForm>(EMPTY_FORM);
  const [creating, setCreating] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);

  const load = useCallback(async (silent = false) => {
    if (!silent) {
      setLoading(true);
      setError(null);
    } else {
      setRefreshing(true);
    }
    try {
      const [bal, accts, txns] = await Promise.all([
        getBalance(),
        listVirtualAccounts(),
        listTransactions(),
      ]);
      setBalance(bal);
      setAccount(accts.virtualAccounts[0] ?? null);
      setTransactions(txns.transactions);
      setError(null);
    } catch (e) {
      if (!silent) {
        setError(e instanceof ApiError ? e.message : 'Failed to load wallet');
      }
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, []);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const [bal, accts, txns] = await Promise.all([
          getBalance(),
          listVirtualAccounts(),
          listTransactions(),
        ]);
        if (cancelled) return;
        setBalance(bal);
        setAccount(accts.virtualAccounts[0] ?? null);
        setTransactions(txns.transactions);
        setError(null);
      } catch (e) {
        if (!cancelled) {
          setError(e instanceof ApiError ? e.message : 'Failed to load wallet');
        }
      } finally {
        if (!cancelled) setLoading(false);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, []);

  useEffect(() => {
    if (!showCreateForm || form.email) return;
    void supabase.auth.getUser().then(({ data }) => {
      if (data.user?.email) {
        setForm((f) => ({ ...f, email: data.user.email ?? '' }));
      }
    });
  }, [showCreateForm, form.email]);

  const setField = <K extends keyof CreateForm>(key: K, value: CreateForm[K]) => {
    setForm((f) => ({ ...f, [key]: value }));
  };

  const handleCreate = async () => {
    const validationError = validateForm(form);
    if (validationError) {
      setFormError(validationError);
      return;
    }
    setCreating(true);
    setFormError(null);
    try {
      const result = await createVirtualAccount({
        firstName: form.firstName.trim(),
        lastName: form.lastName.trim(),
        mobileNum: form.mobileNum,
        dob: form.dob,
        email: form.email.trim().toLowerCase(),
        bvn: form.bvn,
        gender: form.gender,
        address: form.address.trim(),
      });
      setAccount(result.virtualAccount);
      setShowCreateForm(false);
      setForm(EMPTY_FORM);
      await load(true);
    } catch (e) {
      if (e instanceof ApiError && e.status === 409) {
        setFormError('You already have a virtual account — refreshing…');
        await load(true);
      } else {
        setFormError(e instanceof Error ? e.message : 'Failed to create account');
      }
    } finally {
      setCreating(false);
    }
  };

  const handleCopyAccount = async () => {
    if (!account) return;
    await Clipboard.setStringAsync(account.virtualAccountNumber);
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  };

  const handleShareAccount = () => {
    if (!account) return;
    const msg = `🏦 *KoraKey Payment Account*\nAccount: ${account.virtualAccountNumber}\nBank: ${account.bankCode === '058' ? 'GTBank' : 'Squad'} (via KoraKey)\nName: ${account.firstName} ${account.lastName}\n\nTransfer to this account to receive payment.`;
    onInsertToChat(msg);
    onBackToKeyboard();
  };

  const renderBalanceCard = () => (
    <View style={[styles.balanceCard, { borderColor: GREEN }]}>
      <View style={styles.balanceTopRow}>
        <Text style={styles.balanceLabel}>WALLET BALANCE</Text>
        <Pressable
          onPress={() => void load(true)}
          disabled={refreshing}
          hitSlop={8}
          style={({ pressed }) => [styles.refreshBtn, { opacity: pressed ? 0.6 : 1 }]}>
          <MaterialCommunityIcons
            name="refresh"
            size={15}
            color={refreshing ? '#94A3B8' : GREEN}
          />
        </Pressable>
      </View>
      <Text style={styles.balanceAmount}>
        ₦{(balance?.balanceNaira ?? 0).toLocaleString('en-NG')}
      </Text>
      <View style={styles.balanceMetaRow}>
        <View style={styles.liveDot} />
        <Text style={styles.balanceMeta}>
          {balance ? `Updated ${formatDate(balance.updatedAt)}` : 'Loading…'}
        </Text>
      </View>
    </View>
  );

  const renderAccountSection = () => {
    if (account) {
      return (
        <View style={[styles.card, { backgroundColor: palette.cardBg, borderColor: palette.border }]}>
          <View style={styles.cardHeaderRow}>
            <View style={[styles.sectionIcon, { backgroundColor: GREEN_SOFT }]}>
              <MaterialCommunityIcons name="bank" size={16} color={GREEN} />
            </View>
            <Text style={[styles.cardTitle, { color: palette.textPrimary }]}>
              Receive Money
            </Text>
            <View style={[styles.statusBadge, { backgroundColor: GREEN_SOFT }]}>
              <Text style={[styles.statusBadgeText, { color: GREEN }]}>ACTIVE</Text>
            </View>
          </View>

          <View style={[styles.accountBox, { backgroundColor: palette.inputBg, borderColor: palette.border }]}>
            <Text style={[styles.accountNumber, { color: palette.textPrimary }]}>
              {account.virtualAccountNumber}
            </Text>
            <Text style={[styles.accountBank, { color: palette.textMuted }]}>
              Bank code {account.bankCode} · Account name {account.firstName} {account.lastName}
            </Text>
          </View>

          <View style={styles.accountActionsRow}>
            <Pressable
              onPress={handleCopyAccount}
              style={({ pressed }) => [
                styles.smallActionBtn,
                {
                  backgroundColor: copied ? GREEN_SOFT : palette.keyModifierBg,
                  borderColor: copied ? GREEN : palette.border,
                  opacity: pressed ? 0.8 : 1,
                },
              ]}>
              <MaterialCommunityIcons
                name={copied ? 'check' : 'content-copy'}
                size={14}
                color={copied ? GREEN : palette.textPrimary}
              />
              <Text
                style={[
                  styles.smallActionText,
                  { color: copied ? GREEN : palette.textPrimary },
                ]}>
                {copied ? 'Copied' : 'Copy'}
              </Text>
            </Pressable>

            <Pressable
              onPress={handleShareAccount}
              style={({ pressed }) => [
                styles.smallActionBtn,
                {
                  backgroundColor: GREEN,
                  borderColor: GREEN,
                  opacity: pressed ? 0.85 : 1,
                },
              ]}>
              <MaterialCommunityIcons name="share-variant" size={14} color="#FFFFFF" />
              <Text style={[styles.smallActionText, { color: '#FFFFFF' }]}>
                Share to Chat
              </Text>
            </Pressable>
          </View>

          <Text style={[styles.helperText, { color: palette.textMuted }]}>
            Customers transfer to this account — money lands in your wallet automatically.
          </Text>
        </View>
      );
    }

    if (!showCreateForm) {
      return (
        <View style={[styles.card, { backgroundColor: palette.cardBg, borderColor: palette.border }]}>
          <View style={styles.cardHeaderRow}>
            <View style={[styles.sectionIcon, { backgroundColor: GREEN_SOFT }]}>
              <MaterialCommunityIcons name="bank-plus" size={16} color={GREEN} />
            </View>
            <Text style={[styles.cardTitle, { color: palette.textPrimary }]}>
              Receive Money
            </Text>
          </View>
          <Text style={[styles.helperText, { color: palette.textMuted }]}>
            Create your dedicated account number so customers can pay you directly.
          </Text>
          <Pressable
            onPress={() => setShowCreateForm(true)}
            style={({ pressed }) => [
              styles.primaryBtn,
              { backgroundColor: pressed ? '#009E63' : GREEN },
            ]}>
            <MaterialCommunityIcons name="plus-circle-outline" size={17} color="#FFFFFF" />
            <Text style={styles.primaryBtnText}>Create Account Number</Text>
          </Pressable>
        </View>
      );
    }

    return (
      <View style={[styles.card, { backgroundColor: palette.cardBg, borderColor: palette.border }]}>
        <View style={styles.cardHeaderRow}>
          <View style={[styles.sectionIcon, { backgroundColor: GREEN_SOFT }]}>
            <MaterialCommunityIcons name="bank-plus" size={16} color={GREEN} />
          </View>
          <Text style={[styles.cardTitle, { color: palette.textPrimary }]}>
            Account Details
          </Text>
          <Pressable onPress={() => setShowCreateForm(false)} hitSlop={8}>
            <MaterialCommunityIcons name="close" size={18} color={palette.textMuted} />
          </Pressable>
        </View>

        <Text style={[styles.formHint, { color: palette.textMuted }]}>
          Required by your bank to issue your account number.
        </Text>

        <View style={styles.formGrid}>
          <View style={styles.formHalf}>
            <Text style={[styles.fieldLabel, { color: palette.textMuted }]}>FIRST NAME</Text>
            <TextInput
              value={form.firstName}
              onChangeText={(t) => setField('firstName', t)}
              placeholder="Amina"
              placeholderTextColor={palette.textMuted}
              style={[styles.input, { backgroundColor: palette.inputBg, borderColor: palette.border, color: palette.textPrimary }]}
            />
          </View>
          <View style={styles.formHalf}>
            <Text style={[styles.fieldLabel, { color: palette.textMuted }]}>LAST NAME</Text>
            <TextInput
              value={form.lastName}
              onChangeText={(t) => setField('lastName', t)}
              placeholder="Bello"
              placeholderTextColor={palette.textMuted}
              style={[styles.input, { backgroundColor: palette.inputBg, borderColor: palette.border, color: palette.textPrimary }]}
            />
          </View>
        </View>

        <Text style={[styles.fieldLabel, { color: palette.textMuted }]}>PHONE (11 DIGITS)</Text>
        <TextInput
          value={form.mobileNum}
          onChangeText={(t) => setField('mobileNum', t.replace(/\D/g, '').slice(0, 11))}
          keyboardType="numeric"
          placeholder="08012345678"
          placeholderTextColor={palette.textMuted}
          style={[styles.input, { backgroundColor: palette.inputBg, borderColor: palette.border, color: palette.textPrimary }]}
        />

        <View style={styles.formGrid}>
          <View style={styles.formHalf}>
            <Text style={[styles.fieldLabel, { color: palette.textMuted }]}>DATE OF BIRTH</Text>
            <TextInput
              value={form.dob}
              onChangeText={(t) => setField('dob', t)}
              placeholder="mm/dd/yyyy"
              placeholderTextColor={palette.textMuted}
              style={[styles.input, { backgroundColor: palette.inputBg, borderColor: palette.border, color: palette.textPrimary }]}
            />
          </View>
          <View style={styles.formHalf}>
            <Text style={[styles.fieldLabel, { color: palette.textMuted }]}>BVN (11 DIGITS)</Text>
            <TextInput
              value={form.bvn}
              onChangeText={(t) => setField('bvn', t.replace(/\D/g, '').slice(0, 11))}
              keyboardType="numeric"
              placeholder="12345678901"
              placeholderTextColor={palette.textMuted}
              style={[styles.input, { backgroundColor: palette.inputBg, borderColor: palette.border, color: palette.textPrimary }]}
            />
          </View>
        </View>

        <Text style={[styles.fieldLabel, { color: palette.textMuted }]}>EMAIL</Text>
        <TextInput
          value={form.email}
          onChangeText={(t) => setField('email', t)}
          autoCapitalize="none"
          keyboardType="email-address"
          placeholder="vendor@example.com"
          placeholderTextColor={palette.textMuted}
          style={[styles.input, { backgroundColor: palette.inputBg, borderColor: palette.border, color: palette.textPrimary }]}
        />

        <Text style={[styles.fieldLabel, { color: palette.textMuted }]}>GENDER</Text>
        <View style={styles.genderRow}>
          {([
            { value: '1' as const, label: 'Male' },
            { value: '2' as const, label: 'Female' },
          ]).map((g) => {
            const active = form.gender === g.value;
            return (
              <Pressable
                key={g.value}
                onPress={() => setField('gender', g.value)}
                style={[
                  styles.genderChip,
                  {
                    backgroundColor: active ? GREEN_SOFT : palette.inputBg,
                    borderColor: active ? GREEN : palette.border,
                  },
                ]}>
                <Text
                  style={{
                    color: active ? GREEN : palette.textPrimary,
                    fontWeight: '600',
                    fontSize: 13,
                  }}>
                  {g.label}
                </Text>
              </Pressable>
            );
          })}
        </View>

        <Text style={[styles.fieldLabel, { color: palette.textMuted }]}>RESIDENTIAL ADDRESS</Text>
        <TextInput
          value={form.address}
          onChangeText={(t) => setField('address', t)}
          placeholder="12 Allen Avenue, Ikeja, Lagos"
          placeholderTextColor={palette.textMuted}
          multiline
          style={[
            styles.input,
            styles.textarea,
            { backgroundColor: palette.inputBg, borderColor: palette.border, color: palette.textPrimary },
          ]}
        />

        {formError ? (
          <View style={styles.formErrorBox}>
            <MaterialCommunityIcons name="alert-circle-outline" size={14} color="#DC2626" />
            <Text style={styles.formErrorText}>{formError}</Text>
          </View>
        ) : null}

        <Pressable
          disabled={creating}
          onPress={() => void handleCreate()}
          style={({ pressed }) => [
            styles.primaryBtn,
            { backgroundColor: creating ? '#94A3B8' : pressed ? '#009E63' : GREEN },
          ]}>
          {creating ? (
            <ActivityIndicator color="#FFFFFF" size="small" />
          ) : (
            <>
              <MaterialCommunityIcons name="check-circle-outline" size={17} color="#FFFFFF" />
              <Text style={styles.primaryBtnText}>Create Account Number</Text>
            </>
          )}
        </Pressable>
      </View>
    );
  };

  const renderTransactions = () => {
    if (transactions.length === 0) {
      return (
        <View style={[styles.card, { backgroundColor: palette.cardBg, borderColor: palette.border }]}>
          <View style={styles.cardHeaderRow}>
            <View style={[styles.sectionIcon, { backgroundColor: 'rgba(148, 163, 184, 0.16)' }]}>
              <MaterialCommunityIcons name="history" size={16} color="#64748B" />
            </View>
            <Text style={[styles.cardTitle, { color: palette.textPrimary }]}>
              Transaction History
            </Text>
          </View>
          <Text style={[styles.helperText, { color: palette.textMuted }]}>
            No transactions yet. Money you receive or send will appear here.
          </Text>
        </View>
      );
    }

    return (
      <View style={[styles.card, { backgroundColor: palette.cardBg, borderColor: palette.border }]}>
        <View style={styles.cardHeaderRow}>
          <View style={[styles.sectionIcon, { backgroundColor: 'rgba(148, 163, 184, 0.16)' }]}>
            <MaterialCommunityIcons name="history" size={16} color="#64748B" />
          </View>
          <Text style={[styles.cardTitle, { color: palette.textPrimary }]}>
            Transaction History
          </Text>
        </View>

        {transactions.slice(0, 30).map((txn) => {
          const isCredit = txn.type === 'credit';
          const success = txn.status === 'success';
          const pending = txn.status === 'pending';
          const statusColor = success ? GREEN : pending ? '#F59E0B' : '#DC2626';
          const who =
            txn.counterpartyName ||
            txn.remark ||
            (isCredit ? 'Incoming transfer' : 'Outgoing transfer');
          return (
            <View
              key={txn.id}
              style={[styles.txnRow, { borderBottomColor: palette.border }]}>
              <View
                style={[
                  styles.txnIcon,
                  { backgroundColor: isCredit ? GREEN_SOFT : 'rgba(148, 163, 184, 0.16)' },
                ]}>
                <MaterialCommunityIcons
                  name={isCredit ? 'arrow-down-bold' : 'arrow-up-bold'}
                  size={15}
                  color={isCredit ? GREEN : '#64748B'}
                />
              </View>
              <View style={styles.txnInfo}>
                <Text
                  numberOfLines={1}
                  style={[styles.txnWho, { color: palette.textPrimary }]}>
                  {who}
                </Text>
                <Text style={[styles.txnMeta, { color: palette.textMuted }]}>
                  {formatDate(txn.createdAt)} · {txn.status}
                </Text>
              </View>
              <View style={styles.txnRight}>
                <Text
                  style={[
                    styles.txnAmount,
                    { color: isCredit ? GREEN : palette.textPrimary },
                  ]}>
                  {isCredit ? '+' : '−'}₦{txn.amountNaira.toLocaleString('en-NG')}
                </Text>
                <View style={[styles.txnStatusDot, { backgroundColor: statusColor }]} />
              </View>
            </View>
          );
        })}
      </View>
    );
  };

  return (
    <View style={[styles.container, { backgroundColor: palette.screenBg }]}>
      <PanelHeader
        title="Wallet"
        subtitle="Balance · Account · History"
        palette={palette}
        onBack={onBackToKeyboard}
        rightAction={
          <Pressable onPress={() => void load(true)} hitSlop={8}>
            <MaterialCommunityIcons
              name="refresh"
              size={17}
              color={refreshing ? '#94A3B8' : palette.accent}
            />
          </Pressable>
        }
      />

      {loading ? (
        <View style={styles.loadingWrap}>
          <ActivityIndicator size="large" color={GREEN} />
          <Text style={[styles.loadingText, { color: palette.textMuted }]}>
            Loading wallet…
          </Text>
        </View>
      ) : error ? (
        <View style={styles.loadingWrap}>
          <MaterialCommunityIcons name="wifi-off" size={40} color="#94A3B8" />
          <Text style={[styles.loadingText, { color: palette.textMuted }]}>{error}</Text>
          <Pressable
            onPress={() => void load()}
            style={[styles.primaryBtn, { backgroundColor: palette.accent, marginTop: 12 }]}>
            <MaterialCommunityIcons name="refresh" size={16} color={palette.accentText} />
            <Text style={[styles.primaryBtnText, { color: palette.accentText }]}>
              Try Again
            </Text>
          </Pressable>
        </View>
      ) : (
        <ScrollView
          contentContainerStyle={styles.scrollContent}
          showsVerticalScrollIndicator={false}>
          {renderBalanceCard()}
          {renderAccountSection()}
          {renderTransactions()}
          <View style={{ height: 24 }} />
        </ScrollView>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1 },
  scrollContent: { padding: 14, gap: 12 },
  loadingWrap: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    gap: 10,
    padding: 24,
  },
  loadingText: { fontSize: 14, textAlign: 'center' },

  balanceCard: {
    borderRadius: 16,
    borderWidth: 1.5,
    backgroundColor: '#0B1220',
    padding: 18,
  },
  balanceTopRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  balanceLabel: {
    color: '#94A3B8',
    fontSize: 11,
    fontWeight: '700',
    letterSpacing: 1,
  },
  refreshBtn: { padding: 4 },
  balanceAmount: {
    color: '#FFFFFF',
    fontSize: 34,
    fontWeight: '800',
    marginTop: 8,
    letterSpacing: -0.5,
  },
  balanceMetaRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    marginTop: 8,
  },
  liveDot: {
    width: 7,
    height: 7,
    borderRadius: 4,
    backgroundColor: GREEN,
  },
  balanceMeta: { color: '#64748B', fontSize: 11 },

  card: {
    borderRadius: 14,
    borderWidth: 1,
    padding: 14,
    gap: 10,
  },
  cardHeaderRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  cardTitle: { fontSize: 14, fontWeight: '700', flex: 1 },
  sectionIcon: {
    width: 28,
    height: 28,
    borderRadius: 8,
    alignItems: 'center',
    justifyContent: 'center',
  },
  statusBadge: {
    paddingHorizontal: 8,
    paddingVertical: 3,
    borderRadius: 6,
  },
  statusBadgeText: { fontSize: 9, fontWeight: '800', letterSpacing: 0.6 },

  accountBox: {
    borderRadius: 12,
    borderWidth: 1,
    padding: 14,
    alignItems: 'center',
    gap: 4,
  },
  accountNumber: {
    fontSize: 26,
    fontWeight: '800',
    letterSpacing: 2,
    fontVariant: ['tabular-nums'],
  },
  accountBank: { fontSize: 11 },
  accountActionsRow: { flexDirection: 'row', gap: 8 },
  smallActionBtn: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 6,
    paddingVertical: 10,
    borderRadius: 10,
    borderWidth: 1,
  },
  smallActionText: { fontSize: 13, fontWeight: '600' },

  helperText: { fontSize: 12, lineHeight: 17 },
  formHint: { fontSize: 12, lineHeight: 17 },

  primaryBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
    paddingVertical: 13,
    borderRadius: 11,
  },
  primaryBtnText: { color: '#FFFFFF', fontSize: 14, fontWeight: '700' },

  formGrid: { flexDirection: 'row', gap: 10 },
  formHalf: { flex: 1 },
  fieldLabel: {
    fontSize: 10,
    fontWeight: '700',
    letterSpacing: 0.7,
    marginTop: 6,
    marginBottom: 5,
  },
  input: {
    borderWidth: 1,
    borderRadius: 10,
    paddingHorizontal: 12,
    paddingVertical: 11,
    fontSize: 14,
  },
  textarea: { minHeight: 64, textAlignVertical: 'top' },
  genderRow: { flexDirection: 'row', gap: 8 },
  genderChip: {
    flex: 1,
    alignItems: 'center',
    paddingVertical: 10,
    borderRadius: 10,
    borderWidth: 1,
  },
  formErrorBox: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    backgroundColor: '#FEF2F2',
    borderWidth: 1,
    borderColor: '#FECACA',
    borderRadius: 8,
    padding: 9,
  },
  formErrorText: { flex: 1, color: '#DC2626', fontSize: 12 },

  txnRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    paddingVertical: 10,
    borderBottomWidth: StyleSheet.hairlineWidth,
  },
  txnIcon: {
    width: 32,
    height: 32,
    borderRadius: 10,
    alignItems: 'center',
    justifyContent: 'center',
  },
  txnInfo: { flex: 1 },
  txnWho: { fontSize: 13, fontWeight: '600' },
  txnMeta: { fontSize: 11, marginTop: 2 },
  txnRight: { alignItems: 'flex-end', gap: 4 },
  txnAmount: { fontSize: 14, fontWeight: '700', fontVariant: ['tabular-nums'] },
  txnStatusDot: { width: 6, height: 6, borderRadius: 3 },
});
