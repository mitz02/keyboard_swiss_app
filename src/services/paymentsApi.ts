import { getAccessToken } from './supabase';

const API_URL = (process.env.EXPO_PUBLIC_API_URL ?? 'https://korakey-backend.netlify.app').replace(
  /\/$/,
  '',
);

export class ApiError extends Error {
  status: number;
  body: unknown;

  constructor(status: number, message: string, body?: unknown) {
    super(message);
    this.status = status;
    this.body = body;
  }
}

async function apiFetch<T>(path: string, options: RequestInit = {}): Promise<T> {
  const token = await getAccessToken();
  if (!token) throw new ApiError(401, 'Not signed in');

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 15000);

  let res: Response;
  try {
    res = await fetch(`${API_URL}${path}`, {
      ...options,
      signal: controller.signal,
      headers: {
        Authorization: `Bearer ${token}`,
        'Content-Type': 'application/json',
        ...(options.headers ?? {}),
      },
    });
  } catch {
    throw new ApiError(
      0,
      'Server unreachable (timed out) — check your network; a VPN like WARP may be required',
    );
  } finally {
    clearTimeout(timer);
  }

  let body: unknown = null;
  try {
    body = await res.json();
  } catch {
    // non-JSON body
  }

  if (!res.ok) {
    const message =
      typeof body === 'object' && body !== null && 'error' in body
        ? String((body as { error: unknown }).error)
        : `Request failed (${res.status})`;
    throw new ApiError(res.status, message, body);
  }

  return body as T;
}

export async function registerPushToken(expoPushToken: string): Promise<void> {
  await apiFetch('/api/notifications/register', {
    method: 'POST',
    body: JSON.stringify({ expoPushToken }),
  });
}

// ---------------------------------------------------------------------------
// Types
// ---------------------------------------------------------------------------

export interface WalletBalance {
  balanceKobo: number;
  balanceNaira: number;
  currency: string;
  updatedAt: string;
}

export interface VirtualAccount {
  id: string;
  customerIdentifier: string;
  virtualAccountNumber: string;
  bankCode: string;
  beneficiaryAccount: string;
  firstName: string;
  lastName: string;
  email: string;
  phone: string;
  status: string;
  createdAt: string;
}

export interface CreateVirtualAccountInput {
  firstName: string;
  lastName: string;
  middleName?: string;
  mobileNum: string;
  dob: string; // mm/dd/yyyy
  email: string;
  bvn: string;
  gender: '1' | '2';
  address: string;
  beneficiaryAccount?: string;
}

export interface AccountLookupResult {
  account_name: string;
  account_number?: string;
  bank_name?: string;
}

export interface TransferInput {
  amountNaira: number;
  bankCode: string;
  accountNumber: string;
  accountName?: string;
  remark?: string;
}

export interface PaymentTransaction {
  id: string;
  type: 'credit' | 'debit';
  status: string;
  transactionReference: string;
  amountNaira: number;
  settledNaira: number;
  feeNaira: number;
  currency: string;
  channel: string;
  direction: string;
  virtualAccountNumber: string | null;
  counterpartyName: string | null;
  counterpartyAccount: string | null;
  counterpartyBankCode: string | null;
  remark: string | null;
  nipTransactionRef: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface TransferResult {
  transfer: PaymentTransaction;
  balanceNaira?: number;
  transactionReference?: string;
  message?: string;
  squad?: unknown;
}

// ---------------------------------------------------------------------------
// Payments API
// ---------------------------------------------------------------------------

export function getBalance() {
  return apiFetch<WalletBalance>('/api/payments/balance');
}

export function listVirtualAccounts() {
  return apiFetch<{ virtualAccounts: VirtualAccount[] }>('/api/payments/virtual-accounts');
}

export function createVirtualAccount(input: CreateVirtualAccountInput) {
  return apiFetch<{ virtualAccount: VirtualAccount }>('/api/payments/virtual-accounts', {
    method: 'POST',
    body: JSON.stringify(input),
  });
}

export function lookupAccount(bankCode: string, accountNumber: string) {
  return apiFetch<{ account: AccountLookupResult }>('/api/payments/lookup', {
    method: 'POST',
    body: JSON.stringify({ bankCode, accountNumber }),
  });
}

export function createTransfer(input: TransferInput) {
  return apiFetch<TransferResult>('/api/payments/transfers', {
    method: 'POST',
    body: JSON.stringify(input),
  });
}

export function listTransactions(type?: 'credit' | 'debit') {
  const qs = type ? `?type=${type}` : '';
  return apiFetch<{ transactions: PaymentTransaction[] }>(`/api/payments/transactions${qs}`);
}

export function listTransfers() {
  return apiFetch<{ transfers: PaymentTransaction[] }>('/api/payments/transfers');
}

export function requeryTransfer(reference: string) {
  return apiFetch<{ transfer: PaymentTransaction; alreadyFinal?: boolean; squad?: unknown }>(
    `/api/payments/transfers/${encodeURIComponent(reference)}/requery`,
    { method: 'POST' },
  );
}
