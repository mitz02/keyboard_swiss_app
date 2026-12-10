import { ClipboardEntry } from '@/types/keyboard';

export const INITIAL_CLIPBOARD_ENTRIES: ClipboardEntry[] = [
  {
    id: 'clip-1',
    content: 'GTBank • 0123456789 • KoraGlow Ventures',
    type: 'text',
    createdAt: '2m ago',
    pinned: true,
  },
  {
    id: 'clip-2',
    content: 'https://paystack.com/pay/koraglow-store',
    type: 'link',
    createdAt: '14m ago',
  },
  {
    id: 'clip-3',
    content: 'Lagos Island & Lekki dispatch: ₦2,500 | Mainland: ₦2,000',
    type: 'text',
    createdAt: '1h ago',
  },
  {
    id: 'clip-4',
    content: 'https://instagram.com/koraglow.ng',
    type: 'link',
    createdAt: '3h ago',
  },
  {
    id: 'clip-5',
    content: 'Thank you for shopping with us! Please send your full address & phone number.',
    type: 'text',
    createdAt: 'Yesterday',
  },
];
