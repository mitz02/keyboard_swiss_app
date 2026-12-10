import { DataBundle, NetworkProviderId } from '@/types/keyboard';

export interface NetworkProvider {
  id: NetworkProviderId;
  name: string;
  color: string;
  shortCode: string;
}

export const NETWORK_PROVIDERS: NetworkProvider[] = [
  { id: 'mtn', name: 'MTN', color: '#FACC15', shortCode: 'MTN' },
  { id: 'airtel', name: 'Airtel', color: '#EF4444', shortCode: 'AIR' },
  { id: 'glo', name: 'Glo', color: '#22C55E', shortCode: 'GLO' },
  { id: '9mobile', name: '9mobile', color: '#10B981', shortCode: '9MB' },
];

export const QUICK_AIRTIME_AMOUNTS = [50, 100, 200, 500, 1000, 2000];

export const AIRTIME_TIERS: { amount: number; cashback: string }[] = [
  { amount: 50, cashback: '₦1.00 Cashback' },
  { amount: 100, cashback: '₦2.00 Cashback' },
  { amount: 200, cashback: '₦4.00 Cashback' },
  { amount: 300, cashback: '₦6.00 Cashback' },
  { amount: 500, cashback: '₦10.00 Cashback' },
  { amount: 1000, cashback: '₦20.00 Cashback' },
  { amount: 1500, cashback: '₦30.00 Cashback' },
  { amount: 2000, cashback: '₦40.00 Cashback' },
  { amount: 5000, cashback: '₦100.00 Cashback' },
];

export const DATA_BUNDLES: DataBundle[] = [
  { id: 'mtn-1', network: 'mtn', size: '1 GB', validity: '1 Day', priceNaira: 350 },
  { id: 'mtn-2', network: 'mtn', size: '2.5 GB', validity: '2 Days', priceNaira: 600 },
  { id: 'mtn-3', network: 'mtn', size: '6 GB', validity: '7 Days', priceNaira: 1500 },
  { id: 'mtn-4', network: 'mtn', size: '10 GB', validity: '30 Days', priceNaira: 3000 },
  { id: 'mtn-5', network: 'mtn', size: '20 GB', validity: '30 Days', priceNaira: 5500 },
  { id: 'mtn-6', network: 'mtn', size: '40 GB', validity: '30 Days', priceNaira: 10000 },

  { id: 'air-1', network: 'airtel', size: '1.5 GB', validity: '2 Days', priceNaira: 500 },
  { id: 'air-2', network: 'airtel', size: '5 GB', validity: '7 Days', priceNaira: 1500 },
  { id: 'air-3', network: 'airtel', size: '10 GB', validity: '30 Days', priceNaira: 3000 },
  { id: 'air-4', network: 'airtel', size: '25 GB', validity: '30 Days', priceNaira: 6000 },

  { id: 'glo-1', network: 'glo', size: '1.8 GB', validity: '14 Days', priceNaira: 500 },
  { id: 'glo-2', network: 'glo', size: '5.8 GB', validity: '30 Days', priceNaira: 1500 },
  { id: 'glo-3', network: 'glo', size: '14 GB', validity: '30 Days', priceNaira: 3000 },
  { id: 'glo-4', network: 'glo', size: '29.5 GB', validity: '30 Days', priceNaira: 5000 },

  { id: '9mb-1', network: '9mobile', size: '1.5 GB', validity: '30 Days', priceNaira: 1000 },
  { id: '9mb-2', network: '9mobile', size: '4.5 GB', validity: '30 Days', priceNaira: 2000 },
  { id: '9mb-3', network: '9mobile', size: '11 GB', validity: '30 Days', priceNaira: 4000 },
];

export function formatVtuChatMessage(params: {
  mode: 'airtime' | 'data';
  networkName: string;
  phone: string;
  amountNaira: number;
  bundleLabel?: string;
}): string {
  const { mode, networkName, phone, amountNaira, bundleLabel } = params;
  const formattedPrice = `₦${amountNaira.toLocaleString('en-NG')}`;
  if (mode === 'airtime') {
    return `📱 *Airtime Top-Up*\nNetwork: ${networkName}\nPhone: ${phone || 'Pending'}\nAmount: ${formattedPrice}\n\nReady to process — please confirm!`;
  }
  return `🌐 *Data Bundle*\nNetwork: ${networkName}\nPlan: ${bundleLabel ?? ''}\nPhone: ${phone || 'Pending'}\nPrice: ${formattedPrice}\n\nReady to activate — please confirm!`;
}
