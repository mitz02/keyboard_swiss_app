import { MaterialCommunityIcons } from '@expo/vector-icons';
import React, { useMemo, useState } from 'react';
import {
  Alert,
  Linking,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';

import { PanelHeader } from '@/components/common/PanelHeader';
import { SearchInput } from '@/components/common/SearchInput';
import { KeyboardPalette } from '@/constants/keyboardTheme';
import { formatDebtReminder } from '@/services/debtService';
import { CustomerDebt } from '@/types/keyboard';

interface DebtTrackerPanelProps {
  palette: KeyboardPalette;
  debts: CustomerDebt[];
  onAddDebt: (debt: Omit<CustomerDebt, 'id' | 'updatedAt'>) => void;
  onRecordPayment: (id: string, amountNaira: number) => void;
  onDeleteDebt: (id: string) => void;
  onInsertReminder: (text: string) => void;
  onBackToKeyboard: () => void;
}

export function DebtTrackerPanel({
  palette,
  debts,
  onAddDebt,
  onRecordPayment,
  onDeleteDebt,
  onInsertReminder,
  onBackToKeyboard,
}: DebtTrackerPanelProps) {
  const [search, setSearch] = useState('');
  const [filter, setFilter] = useState<'owing' | 'settled' | 'all'>('owing');
  const [isAdding, setIsAdding] = useState(false);
  const [payingDebtId, setPayingDebtId] = useState<string | null>(null);
  const [paymentInput, setPaymentInput] = useState('');

  // New credit form
  const [custName, setCustName] = useState('');
  const [custPhone, setCustPhone] = useState('');
  const [itemNote, setItemNote] = useState('');
  const [totalText, setTotalText] = useState('');
  const [depositText, setDepositText] = useState('0');
  const [dueDate, setDueDate] = useState('In 7 days');

  const totalOwed = useMemo(
    () =>
      debts.reduce(
        (sum, d) => sum + Math.max(0, d.totalNaira - d.paidNaira),
        0,
      ),
    [debts],
  );

  const owingCount = useMemo(
    () => debts.filter((d) => d.totalNaira - d.paidNaira > 0).length,
    [debts],
  );

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase();
    return debts.filter((d) => {
      const bal = Math.max(0, d.totalNaira - d.paidNaira);
      const matchesFilter =
        filter === 'all'
          ? true
          : filter === 'owing'
            ? bal > 0
            : bal === 0;
      const matchesQuery =
        !q ||
        d.customerName.toLowerCase().includes(q) ||
        d.itemNote.toLowerCase().includes(q) ||
        d.phone.includes(q);
      return matchesFilter && matchesQuery;
    });
  }, [debts, filter, search]);

  const handleSaveCredit = () => {
    const name = custName.trim();
    const total = parseInt(totalText.replace(/\D/g, ''), 10);
    const paid = parseInt(depositText.replace(/\D/g, ''), 10) || 0;
    if (!name || Number.isNaN(total) || total <= 0) {
      Alert.alert('Missing Info', 'Enter customer name and total amount in ₦.');
      return;
    }
    onAddDebt({
      customerName: name,
      phone: custPhone.trim() || 'No phone',
      itemNote: itemNote.trim() || 'Credit Purchase',
      totalNaira: total,
      paidNaira: Math.min(total, paid),
      dueDate: dueDate.trim() || 'Pending',
    });
    setCustName('');
    setCustPhone('');
    setItemNote('');
    setTotalText('');
    setDepositText('0');
    setIsAdding(false);
  };

  const handleConfirmPayment = (id: string) => {
    const amt = parseInt(paymentInput.replace(/\D/g, ''), 10);
    if (Number.isNaN(amt) || amt <= 0) return;
    onRecordPayment(id, amt);
    setPayingDebtId(null);
    setPaymentInput('');
  };

  const handleWhatsAppReminder = async (debt: CustomerDebt) => {
    const msg = formatDebtReminder(debt);
    const encoded = encodeURIComponent(msg);
    const appUrl = `whatsapp://send?text=${encoded}`;
    const webUrl = `https://wa.me/?text=${encoded}`;
    try {
      const canOpen = await Linking.canOpenURL(appUrl);
      await Linking.openURL(canOpen ? appUrl : webUrl);
    } catch {
      onInsertReminder(msg);
      onBackToKeyboard();
    }
  };

  if (isAdding) {
    return (
      <View style={[styles.container, { backgroundColor: palette.screenBg }]}>
        <PanelHeader
          title="Record Credit Sale"
          subtitle="Customer Debt Tracker"
          palette={palette}
          onBack={() => setIsAdding(false)}
        />
        <ScrollView
          contentContainerStyle={styles.scroll}
          showsVerticalScrollIndicator={false}>
          <TextInput
            value={custName}
            onChangeText={setCustName}
            placeholder="Customer Name"
            placeholderTextColor={palette.textMuted}
            style={[
              styles.input,
              {
                backgroundColor: palette.cardBg,
                borderColor: palette.border,
                color: palette.textPrimary,
              },
            ]}
          />
          <TextInput
            value={custPhone}
            onChangeText={setCustPhone}
            keyboardType="phone-pad"
            placeholder="Phone Number (e.g. 0803...)"
            placeholderTextColor={palette.textMuted}
            style={[
              styles.input,
              {
                backgroundColor: palette.cardBg,
                borderColor: palette.border,
                color: palette.textPrimary,
              },
            ]}
          />
          <TextInput
            value={itemNote}
            onChangeText={setItemNote}
            placeholder="Item(s) bought on credit"
            placeholderTextColor={palette.textMuted}
            style={[
              styles.input,
              {
                backgroundColor: palette.cardBg,
                borderColor: palette.border,
                color: palette.textPrimary,
              },
            ]}
          />
          <View style={styles.twoCol}>
            <TextInput
              value={totalText}
              onChangeText={setTotalText}
              keyboardType="numeric"
              placeholder="Total (₦)"
              placeholderTextColor={palette.textMuted}
              style={[
                styles.input,
                styles.half,
                {
                  backgroundColor: palette.cardBg,
                  borderColor: palette.border,
                  color: palette.textPrimary,
                },
              ]}
            />
            <TextInput
              value={depositText}
              onChangeText={setDepositText}
              keyboardType="numeric"
              placeholder="Deposit Paid (₦)"
              placeholderTextColor={palette.textMuted}
              style={[
                styles.input,
                styles.half,
                {
                  backgroundColor: palette.cardBg,
                  borderColor: palette.border,
                  color: palette.textPrimary,
                },
              ]}
            />
          </View>
          <TextInput
            value={dueDate}
            onChangeText={setDueDate}
            placeholder="Due Date (e.g. Fri, Dec 12)"
            placeholderTextColor={palette.textMuted}
            style={[
              styles.input,
              {
                backgroundColor: palette.cardBg,
                borderColor: palette.border,
                color: palette.textPrimary,
              },
            ]}
          />

          <Pressable
            onPress={handleSaveCredit}
            style={[styles.saveBtn, { backgroundColor: palette.accent }]}>
            <Text style={styles.saveBtnText}>Save Credit Record</Text>
          </Pressable>
        </ScrollView>
      </View>
    );
  }

  return (
    <View style={[styles.container, { backgroundColor: palette.screenBg }]}>
      <PanelHeader
        title="Customer Debt Tracker"
        subtitle={`${owingCount} owing`}
        palette={palette}
        onBack={onBackToKeyboard}
        rightAction={
          <Pressable
            onPress={() => setIsAdding(true)}
            style={[styles.addBtn, { backgroundColor: palette.accentSoft }]}>
            <Text style={[styles.addBtnText, { color: palette.accent }]}>
              + Credit
            </Text>
          </Pressable>
        }
      />

      <ScrollView
        contentContainerStyle={styles.scroll}
        showsVerticalScrollIndicator={false}>
        {/* Total Owed Summary Card */}
        <View
          style={[
            styles.summaryCard,
            { backgroundColor: palette.accentSoft, borderColor: palette.accent },
          ]}>
          <View>
            <Text style={[styles.summaryLabel, { color: palette.textSecondary }]}>
              TOTAL OWED TO BUSINESS
            </Text>
            <Text style={[styles.summaryAmount, { color: palette.accent }]}>
              ₦{totalOwed.toLocaleString('en-NG')}
            </Text>
          </View>
          <View style={[styles.owingPill, { backgroundColor: palette.accent }]}>
            <Text style={styles.owingPillText}>{owingCount} Customers</Text>
          </View>
        </View>

        <SearchInput
          value={search}
          onChangeText={setSearch}
          placeholder="Search customer or item..."
          palette={palette}
        />

        <View style={styles.filterRow}>
          {(
            [
              ['owing', `Owing (${owingCount})`],
              ['settled', 'Settled'],
              ['all', `All (${debts.length})`],
            ] as const
          ).map(([id, label]) => {
            const active = filter === id;
            return (
              <Pressable
                key={id}
                onPress={() => setFilter(id)}
                style={[
                  styles.filterChip,
                  {
                    backgroundColor: active ? palette.accent : palette.cardBg,
                    borderColor: active ? palette.accent : palette.border,
                  },
                ]}>
                <Text
                  style={[
                    styles.filterText,
                    { color: active ? '#FFFFFF' : palette.textPrimary },
                  ]}>
                  {label}
                </Text>
              </Pressable>
            );
          })}
        </View>

        {filtered.map((debt) => {
          const balance = Math.max(0, debt.totalNaira - debt.paidNaira);
          const isSettled = balance === 0;
          const isPayingThis = payingDebtId === debt.id;

          return (
            <View
              key={debt.id}
              style={[
                styles.card,
                { backgroundColor: palette.cardBg, borderColor: palette.border },
              ]}>
              <View style={styles.cardTop}>
                <View style={styles.info}>
                  <Text style={[styles.name, { color: palette.textPrimary }]}>
                    {debt.customerName}
                  </Text>
                  <Text style={[styles.sub, { color: palette.textMuted }]}>
                    {debt.itemNote} • {debt.phone}
                  </Text>
                </View>

                <View style={styles.balCol}>
                  <Text
                    style={[
                      styles.balanceText,
                      {
                        color: isSettled ? palette.success : palette.danger,
                      },
                    ]}>
                    {isSettled
                      ? 'SETTLED'
                      : `₦${balance.toLocaleString('en-NG')}`}
                  </Text>
                  <Text style={[styles.dueText, { color: palette.textMuted }]}>
                    {isSettled ? 'Paid in full' : `Due: ${debt.dueDate}`}
                  </Text>
                </View>
              </View>

              <Text style={[styles.progressMeta, { color: palette.textSecondary }]}>
                Paid ₦{debt.paidNaira.toLocaleString('en-NG')} of ₦
                {debt.totalNaira.toLocaleString('en-NG')}
              </Text>

              {isPayingThis ? (
                <View style={styles.payInlineRow}>
                  <TextInput
                    value={paymentInput}
                    onChangeText={setPaymentInput}
                    keyboardType="numeric"
                    placeholder={`Amount (max ₦${balance.toLocaleString('en-NG')})`}
                    placeholderTextColor={palette.textMuted}
                    style={[
                      styles.payInlineInput,
                      {
                        backgroundColor: palette.inputBg,
                        borderColor: palette.accent,
                        color: palette.textPrimary,
                      },
                    ]}
                  />
                  <Pressable
                    onPress={() => handleConfirmPayment(debt.id)}
                    style={[
                      styles.payInlineBtn,
                      { backgroundColor: palette.accent },
                    ]}>
                    <Text style={styles.payInlineBtnText}>Save</Text>
                  </Pressable>
                </View>
              ) : null}

              <View style={styles.actionsRow}>
                {!isSettled ? (
                  <>
                    <Pressable
                      onPress={() => {
                        setPayingDebtId(isPayingThis ? null : debt.id);
                        setPaymentInput('');
                      }}
                      style={[
                        styles.actionBtn,
                        {
                          backgroundColor: palette.inputBg,
                          borderColor: palette.border,
                        },
                      ]}>
                      <Text
                        style={[
                          styles.actionBtnText,
                          { color: palette.accent },
                        ]}>
                        Record Payment
                      </Text>
                    </Pressable>

                    <Pressable
                      onPress={() => {
                        onInsertReminder(formatDebtReminder(debt));
                        onBackToKeyboard();
                      }}
                      style={[
                        styles.actionBtn,
                        { backgroundColor: palette.accent, borderColor: palette.accent },
                      ]}>
                      <Text style={styles.actionBtnPrimaryText}>
                        Send Reminder
                      </Text>
                    </Pressable>

                    <Pressable
                      onPress={() => void handleWhatsAppReminder(debt)}
                      style={[
                        styles.waBtn,
                        { backgroundColor: '#25D366' },
                      ]}>
                      <MaterialCommunityIcons
                        name="whatsapp"
                        size={16}
                        color="#FFFFFF"
                      />
                    </Pressable>
                  </>
                ) : (
                  <Pressable
                    onPress={() => onDeleteDebt(debt.id)}
                    style={[
                      styles.actionBtn,
                      {
                        backgroundColor: palette.inputBg,
                        borderColor: palette.border,
                      },
                    ]}>
                    <Text
                      style={[
                        styles.actionBtnText,
                        { color: palette.textMuted },
                      ]}>
                      Clear Settled Record
                    </Text>
                  </Pressable>
                )}
              </View>
            </View>
          );
        })}
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    width: '100%',
  },
  addBtn: {
    paddingHorizontal: 9,
    paddingVertical: 5,
    borderRadius: 8,
  },
  addBtnText: {
    fontSize: 11.5,
    fontWeight: '700',
  },
  scroll: {
    padding: 12,
    gap: 10,
    paddingBottom: 28,
  },
  summaryCard: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    padding: 12,
    borderRadius: 12,
    borderWidth: 1,
  },
  summaryLabel: {
    fontSize: 10.5,
    fontWeight: '700',
    letterSpacing: 0.5,
  },
  summaryAmount: {
    fontSize: 20,
    fontWeight: '900',
  },
  owingPill: {
    paddingHorizontal: 10,
    paddingVertical: 5,
    borderRadius: 12,
  },
  owingPillText: {
    color: '#FFFFFF',
    fontSize: 11.5,
    fontWeight: '700',
  },
  filterRow: {
    flexDirection: 'row',
    gap: 7,
  },
  filterChip: {
    paddingHorizontal: 11,
    paddingVertical: 6,
    borderRadius: 14,
    borderWidth: 1,
  },
  filterText: {
    fontSize: 11.5,
    fontWeight: '700',
  },
  card: {
    borderRadius: 12,
    borderWidth: 1,
    padding: 11,
    gap: 8,
  },
  cardTop: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    gap: 8,
  },
  info: {
    flex: 1,
    gap: 2,
  },
  name: {
    fontSize: 14,
    fontWeight: '700',
  },
  sub: {
    fontSize: 11.5,
  },
  balCol: {
    alignItems: 'flex-end',
  },
  balanceText: {
    fontSize: 14.5,
    fontWeight: '800',
  },
  dueText: {
    fontSize: 10.5,
  },
  progressMeta: {
    fontSize: 11.5,
  },
  payInlineRow: {
    flexDirection: 'row',
    gap: 8,
  },
  payInlineInput: {
    flex: 1,
    height: 36,
    borderRadius: 8,
    borderWidth: 1,
    paddingHorizontal: 10,
    fontSize: 13,
  },
  payInlineBtn: {
    paddingHorizontal: 14,
    borderRadius: 8,
    alignItems: 'center',
    justifyContent: 'center',
  },
  payInlineBtnText: {
    color: '#FFFFFF',
    fontSize: 12.5,
    fontWeight: '700',
  },
  actionsRow: {
    flexDirection: 'row',
    gap: 7,
  },
  actionBtn: {
    flex: 1,
    paddingVertical: 8,
    borderRadius: 8,
    borderWidth: 1,
    alignItems: 'center',
  },
  actionBtnText: {
    fontSize: 12,
    fontWeight: '700',
  },
  actionBtnPrimaryText: {
    color: '#FFFFFF',
    fontSize: 12,
    fontWeight: '700',
  },
  waBtn: {
    width: 36,
    borderRadius: 8,
    alignItems: 'center',
    justifyContent: 'center',
  },
  input: {
    height: 42,
    borderRadius: 10,
    borderWidth: 1,
    paddingHorizontal: 12,
    fontSize: 13.5,
  },
  twoCol: {
    flexDirection: 'row',
    gap: 8,
  },
  half: {
    flex: 1,
  },
  saveBtn: {
    paddingVertical: 12,
    borderRadius: 10,
    alignItems: 'center',
    marginTop: 4,
  },
  saveBtnText: {
    color: '#FFFFFF',
    fontSize: 13.5,
    fontWeight: '800',
  },
});
