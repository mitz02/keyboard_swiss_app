import AsyncStorage from '@react-native-async-storage/async-storage';

import { ReceiptBrandProfile, ReceiptLineItem } from '@/types/keyboard';

const RECEIPT_BRAND_KEY = 'korakey_receipt_brand_v1';

export const DEFAULT_RECEIPT_BRAND: ReceiptBrandProfile = {
  businessName: 'KoraGlow Ventures',
  tagline: 'Lagos Fashion & Lifestyle Store',
  phone: '+234 803 456 7890',
  logoUri: null,
  accentColor: '#25C16F',
};

export const RECEIPT_ACCENT_COLORS = [
  '#25C16F', // Emerald
  '#0EA5E9', // Sky Blue
  '#8B5CF6', // Violet
  '#F59E0B', // Amber Gold
  '#EC4899', // Rose
  '#111827', // Classic Noir
];

export const INITIAL_RECEIPT_ITEMS: ReceiptLineItem[] = [
  {
    id: 'ri-1',
    name: 'Premium Leather Handbag',
    qty: 1,
    unitPriceNaira: 35000,
  },
];

export async function loadReceiptBrand(): Promise<ReceiptBrandProfile> {
  try {
    const raw = await AsyncStorage.getItem(RECEIPT_BRAND_KEY);
    if (!raw) return DEFAULT_RECEIPT_BRAND;
    return {
      ...DEFAULT_RECEIPT_BRAND,
      ...(JSON.parse(raw) as Partial<ReceiptBrandProfile>),
    };
  } catch {
    return DEFAULT_RECEIPT_BRAND;
  }
}

export async function saveReceiptBrand(
  brand: ReceiptBrandProfile,
): Promise<void> {
  try {
    await AsyncStorage.setItem(RECEIPT_BRAND_KEY, JSON.stringify(brand));
  } catch {
    // Non-fatal
  }
}

export function formatReceiptText(params: {
  receiptNo: string;
  dateLabel: string;
  brand: ReceiptBrandProfile;
  customerName: string;
  items: ReceiptLineItem[];
  deliveryFeeNaira: number;
  discountNaira: number;
  paymentMethod: string;
  status: 'PAID' | 'PENDING';
}): string {
  const {
    receiptNo,
    dateLabel,
    brand,
    customerName,
    items,
    deliveryFeeNaira,
    discountNaira,
    paymentMethod,
    status,
  } = params;

  const subtotal = items.reduce(
    (sum, item) => sum + item.qty * item.unitPriceNaira,
    0,
  );
  const total = Math.max(0, subtotal + deliveryFeeNaira - discountNaira);

  const lines = items.map(
    (item) =>
      `• ${item.name} (x${item.qty}) — ₦${(
        item.qty * item.unitPriceNaira
      ).toLocaleString('en-NG')}`,
  );

  return [
    `🧾 *OFFICIAL RECEIPT — ${brand.businessName}*`,
    `Ref: ${receiptNo} • ${dateLabel}`,
    `Customer: ${customerName || 'Valued Customer'}`,
    '',
    ...lines,
    ...(deliveryFeeNaira > 0
      ? [`Delivery: ₦${deliveryFeeNaira.toLocaleString('en-NG')}`]
      : []),
    ...(discountNaira > 0
      ? [`Discount: -₦${discountNaira.toLocaleString('en-NG')}`]
      : []),
    '',
    `💰 *TOTAL: ₦${total.toLocaleString('en-NG')}* (${status})`,
    `Method: ${paymentMethod}`,
    '',
    `Thank you for shopping with ${brand.businessName}! 🙏`,
  ].join('\n');
}
