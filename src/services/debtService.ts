import AsyncStorage from '@react-native-async-storage/async-storage';

import { CustomerDebt } from '@/types/keyboard';

const DEBTS_STORAGE_KEY = 'korakey_customer_debts_v1';

export const INITIAL_DEBTS: CustomerDebt[] = [
  {
    id: 'debt-1',
    customerName: 'Amina Bello',
    phone: '0816 6411 207',
    itemNote: 'Premium Leather Handbag (Balance)',
    totalNaira: 35000,
    paidNaira: 20000,
    dueDate: 'Fri, Dec 5',
    updatedAt: 'Today',
  },
  {
    id: 'debt-2',
    customerName: 'Chidi Okafor',
    phone: '0803 456 7890',
    itemNote: "Men's Wristwatch + Earbuds",
    totalNaira: 33500,
    paidNaira: 0,
    dueDate: 'Mon, Dec 8',
    updatedAt: 'Yesterday',
  },
  {
    id: 'debt-3',
    customerName: 'Zara Danjuma',
    phone: '0809 876 5432',
    itemNote: 'Ankara Fabric (6 yards)',
    totalNaira: 12000,
    paidNaira: 12000,
    dueDate: 'Settled',
    updatedAt: '2d ago',
  },
];

export async function loadCustomerDebts(): Promise<CustomerDebt[]> {
  try {
    const raw = await AsyncStorage.getItem(DEBTS_STORAGE_KEY);
    if (!raw) return INITIAL_DEBTS;
    const parsed = JSON.parse(raw) as CustomerDebt[];
    return Array.isArray(parsed) && parsed.length > 0 ? parsed : INITIAL_DEBTS;
  } catch {
    return INITIAL_DEBTS;
  }
}

export async function saveCustomerDebts(debts: CustomerDebt[]): Promise<void> {
  try {
    await AsyncStorage.setItem(DEBTS_STORAGE_KEY, JSON.stringify(debts));
  } catch {
    // Non-fatal
  }
}

export function formatDebtReminder(debt: CustomerDebt): string {
  const balance = Math.max(0, debt.totalNaira - debt.paidNaira);
  return [
    `Hello ${debt.customerName},`,
    `This is a polite reminder regarding your balance of *₦${balance.toLocaleString('en-NG')}* for *${debt.itemNote}*.`,
    ...(debt.dueDate && debt.dueDate !== 'Settled'
      ? [`Due date: ${debt.dueDate}.`]
      : []),
    `Kindly let us know once transfer is made so we can update your account. Thank you! 🙏`,
  ].join(' ');
}
