import { QuickReply, QuickReplyCategory } from '@/types/keyboard';

export const QUICK_REPLY_CATEGORIES: QuickReplyCategory[] = [
  'All',
  'Sales',
  'Payments',
  'Delivery',
  'Customer Support',
];

export const INITIAL_QUICK_REPLIES: QuickReply[] = [
  {
    id: 'qr-1',
    title: 'Order appreciation',
    message: 'Thank you for your order.',
    category: 'Sales',
  },
  {
    id: 'qr-2',
    title: 'Payment confirmed',
    message: 'Your payment has been confirmed.',
    category: 'Payments',
  },
  {
    id: 'qr-3',
    title: 'Order processing',
    message: 'Your order is being processed.',
    category: 'Sales',
  },
  {
    id: 'qr-4',
    title: 'Delivery timeline',
    message: 'Delivery will take 2–3 business days.',
    category: 'Delivery',
  },
  {
    id: 'qr-5',
    title: 'Item unavailable',
    message: 'Sorry, this item is currently unavailable.',
    category: 'Customer Support',
  },
  {
    id: 'qr-6',
    title: 'Share catalogue',
    message: 'Here is our product catalogue.',
    category: 'Sales',
  },
  {
    id: 'qr-7',
    title: 'Patronage thanks',
    message: 'We appreciate your patronage.',
    category: 'Customer Support',
  },
];
