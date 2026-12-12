import { BankOption, PlatformAccount } from '@/types/keyboard';

export const NIGERIAN_BANKS: BankOption[] = [
  { id: 'opay', name: 'OPay', shortCode: 'OPY', code: '999992', color: '#00B875' },
  { id: 'gtb', name: 'GTBank', shortCode: 'GTB', code: '058', color: '#EA580C' },
  { id: 'access', name: 'Access Bank', shortCode: 'ACC', code: '044', color: '#0284C7' },
  { id: 'zenith', name: 'Zenith Bank', shortCode: 'ZEN', code: '057', color: '#DC2626' },
  { id: 'uba', name: 'UBA', shortCode: 'UBA', code: '033', color: '#B91C1C' },
  { id: 'first', name: 'First Bank', shortCode: 'FBN', code: '011', color: '#1D4ED8' },
  { id: 'moniepoint', name: 'Moniepoint', shortCode: 'MNP', code: '50515', color: '#2563EB' },
  { id: 'kuda', name: 'Kuda Bank', shortCode: 'KUD', code: '50211', color: '#7C3AED' },
];

export const PLATFORM_ACCOUNTS: PlatformAccount[] = [
  {
    koraId: 'AB4K',
    fullName: 'Amina Bello',
    businessName: 'Amina Luxe Lagos',
    verified: true,
  },
  {
    koraId: 'MN2P',
    fullName: 'Chidi Okafor',
    businessName: 'Chidi Electronics Hub',
    verified: true,
  },
  {
    koraId: 'ZD9Q',
    fullName: 'Zara Danjuma',
    businessName: 'Zara Ankara & Fabrics',
    verified: true,
  },
  {
    koraId: 'KR7X',
    fullName: 'Tunde Adeyemi',
    businessName: 'KoraGlow Ventures',
    verified: true,
  },
];

export const QUICK_SEND_AMOUNTS = [1000, 5000, 10000, 25000, 50000, 100000];

export function matchKoraId(code: string): PlatformAccount | null {
  const normalized = code.trim().toUpperCase();
  if (normalized.length !== 4) return null;
  const exact = PLATFORM_ACCOUNTS.find((acc) => acc.koraId === normalized);
  if (exact) return exact;
  // Deterministic fallback match for any 4-char ID in prototype mode
  return {
    koraId: normalized,
    fullName: 'Kora Member',
    businessName: `Verified Vendor (${normalized})`,
    verified: true,
  };
}

export function resolveMockBankAccount(
  accountNumber: string,
  bankName: string,
): string | null {
  const digits = accountNumber.replace(/\D/g, '');
  if (digits.length !== 10 || !bankName) return null;
  const names = [
    'CHIDI EMEKA OKAFOR',
    'AMINA YUSUF BELLO',
    'OLUWASEUN ADEYEMI',
    'FATIMA IBRAHIM MUSA',
  ];
  const idx = parseInt(digits.slice(-1), 10) % names.length;
  return names[idx];
}

/**
 * Generates a deterministic 11x11 QR-like visual matrix from a seed string
 * for prototype display without external QR dependencies.
 */
export function buildQrMatrix(seed: string): boolean[][] {
  const size = 11;
  const grid: boolean[][] = Array.from({ length: size }, () =>
    Array.from({ length: size }, () => false),
  );

  // Finder patterns (3 corners)
  const paintCorner = (r0: number, c0: number) => {
    for (let r = 0; r < 3; r++) {
      for (let c = 0; c < 3; c++) {
        grid[r0 + r][c0 + c] = r === 1 && c === 1 ? true : r === 0 || r === 2 || c === 0 || c === 2;
      }
    }
  };
  paintCorner(0, 0);
  paintCorner(0, size - 3);
  paintCorner(size - 3, 0);

  let hash = 2166136261;
  for (let i = 0; i < seed.length; i++) {
    hash ^= seed.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }

  for (let r = 0; r < size; r++) {
    for (let c = 0; c < size; c++) {
      const inCorner =
        (r < 3 && c < 3) ||
        (r < 3 && c >= size - 3) ||
        (r >= size - 3 && c < 3);
      if (inCorner) continue;
      hash ^= (r * 31 + c * 17) & 0xff;
      hash = Math.imul(hash, 16777619);
      grid[r][c] = (hash & 1) === 1;
    }
  }
  return grid;
}

export function formatPaymentReceipt(params: {
  recipient: string;
  methodLabel: string;
  amountNaira: number;
  note?: string;
}): string {
  const { recipient, methodLabel, amountNaira, note } = params;
  const formatted = `₦${amountNaira.toLocaleString('en-NG')}`;
  const ref = `PAY-${Date.now().toString().slice(-6)}`;
  return `💸 *Payment Sent (${methodLabel})*\nTo: ${recipient}\nAmount: ${formatted}${note ? `\nNote: ${note}` : ''}\nRef: ${ref} ✅`;
}

export interface VoicePaymentTransfer {
  amount: number;
  recipient: string;
}

function parseNairaAmount(raw: string): number {
  let t = raw.toLowerCase().replace(/[₦,\s]/g, '');
  let multiplier = 1;
  if (t.endsWith('thousand')) {
    multiplier = 1000;
    t = t.slice(0, -'thousand'.length);
  } else if (t.endsWith('k')) {
    multiplier = 1000;
    t = t.slice(0, -1);
  } else if (t.endsWith('m') || t.endsWith('million')) {
    multiplier = 1_000_000;
    t = t.replace(/million$/, '').replace(/m$/, '');
  }
  const n = parseFloat(t);
  if (Number.isNaN(n) || n <= 0) return 0;
  return Math.round(n * multiplier);
}

/**
 * Parses commands like:
 *   "send 40k to mum and 10k to dad"
 *   "pay ₦15,000 to Amina Bello"
 *   "transfer 5000 to Chidi and 2000 to Zara"
 */
export function parseVoicePaymentCommand(
  transcript: string,
): VoicePaymentTransfer[] {
  const text = transcript.trim();
  if (!text) return [];

  const cleaned = text
    .replace(/[.!?]+$/g, '')
    .replace(/\b(please|kindly|now|to my|my)\b/gi, ' ')
    .replace(/\s+/g, ' ')
    .trim();

  // Split multi-recipient commands on " and " / "," when they look like separate sends
  const segments = cleaned
    .split(/\s+(?:and|then|also)\s+|,\s*/i)
    .map((s) => s.trim())
    .filter(Boolean);

  const amountRe =
    /(?:₦|ngn\s*)?(\d+(?:[.,]\d+)?)\s*(k|thousand|m|million)?\b/i;
  const transfers: VoicePaymentTransfer[] = [];

  for (const segment of segments) {
    const amountMatch = segment.match(amountRe);
    if (!amountMatch) continue;
    const amount = parseNairaAmount(
      `${amountMatch[1]}${amountMatch[2] ?? ''}`,
    );
    if (amount <= 0) continue;

    // Recipient = text after "to" (or after the amount if no "to")
    let recipient = '';
    const toIdx = segment.search(/\bto\b/i);
    if (toIdx >= 0) {
      recipient = segment.slice(toIdx + 2).trim();
    } else {
      recipient = segment
        .replace(amountRe, ' ')
        .replace(/^\s*(send|pay|transfer|move|give)\b/i, ' ')
        .trim();
    }
    recipient = recipient
      .replace(/^(a|an|the)\s+/i, '')
      .replace(/\s+on\s+\w+$/i, '')
      .replace(/\s*\(id:.*\)\s*$/i, '')
      .trim();

    if (!recipient) recipient = 'Recipient';
    // Capitalize first letter of each word for display
    recipient = recipient
      .split(/\s+/)
      .map((w) => w.charAt(0).toUpperCase() + w.slice(1))
      .join(' ');

    transfers.push({ amount, recipient });
  }

  return transfers;
}

export function formatVoicePaymentReceipt(
  transfers: VoicePaymentTransfer[],
): string {
  if (transfers.length === 0) return '';
  const lines = transfers.map(
    (t) => `→ ${t.recipient}: ₦${t.amount.toLocaleString('en-NG')}`,
  );
  const total = transfers.reduce((sum, t) => sum + t.amount, 0);
  const ref = `PAY-${Date.now().toString().slice(-6)}`;
  return `💸 *Voice Payment*\n${lines.join('\n')}\nTotal: ₦${total.toLocaleString('en-NG')}\nRef: ${ref} ✅`;
}
