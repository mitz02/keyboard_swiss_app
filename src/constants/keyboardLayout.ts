export const NUMBER_ROW = ['1', '2', '3', '4', '5', '6', '7', '8', '9', '0'];

export const QWERTY_ROWS = [
  ['q', 'w', 'e', 'r', 't', 'y', 'u', 'i', 'o', 'p'],
  ['a', 's', 'd', 'f', 'g', 'h', 'j', 'k', 'l'],
  ['z', 'x', 'c', 'v', 'b', 'n', 'm'],
];

export const SYMBOL_ROWS_PRIMARY = [
  ['1', '2', '3', '4', '5', '6', '7', '8', '9', '0'],
  ['@', '#', '₦', '$', '€', '£', '¥', '&', '-', '+'],
  ['*', '"', "'", ':', ';', '!', '?'],
];

export const SYMBOL_ROWS_SECONDARY = [
  ['~', '`', '|', '•', '√', 'π', '÷', '×', '¶', 'Δ'],
  ['%', '^', '=', '{', '}', '\\', '[', ']', '<', '>'],
  ['©', '®', '™', '✓', '(', ')', '/'],
];

export interface EmojiCategory {
  id: string;
  label: string;
  icon: string;
  emojis: string[];
}

export const EMOJI_CATEGORIES: EmojiCategory[] = [
  {
    id: 'frequent',
    label: 'Frequent',
    icon: 'clock-outline',
    emojis: [
      '🙏', '✅', '🔥', '💯', '❤️', '😊', '👍', '🎉',
      '🛍️', '📦', '💳', '🚚', '💰', '✨', '🤝', '🙌',
      '😍', '👌', '⚡', '💬', '📱', '🏷️', '⭐', '🥳',
    ],
  },
  {
    id: 'smileys',
    label: 'Smileys',
    icon: 'emoticon-happy-outline',
    emojis: [
      '😀', '😃', '😄', '😁', '😅', '😂', '🤣', '😊',
      '😇', '🙂', '😉', '😌', '😍', '🥰', '😘', '😋',
      '😎', '🤩', '🥳', '🤔', '🤗', '🤭', '😴', '🙏',
    ],
  },
  {
    id: 'people',
    label: 'People',
    icon: 'account-outline',
    emojis: [
      '👋', '🤚', '👌', '✌️', '🤞', '👍', '👎', '👏',
      '🙌', '👐', '🤝', '🙏', '💪', '✍️', '🤳', '💅',
      '👩🏾', '👨🏾', '🧑🏾‍💼', '👩🏾‍💻', '👨🏾‍💻', '🏃🏾‍♂️', '💃🏾', '🕺🏾',
    ],
  },
  {
    id: 'food',
    label: 'Food',
    icon: 'food-apple-outline',
    emojis: [
      '🍲', '🍛', '🍗', '🍖', '🍚', '🍞', '🥐', '🍕',
      '🍔', '🍟', '🌮', '🥗', '🍰', '🧁', '🍩', '🍪',
      '☕', '🧃', '🥤', '🍹', '🍉', '🥭', '🍌', '🍍',
    ],
  },
  {
    id: 'objects',
    label: 'Objects',
    icon: 'shopping-outline',
    emojis: [
      '🛍️', '👜', '👟', '⌚', '🎧', '📱', '💻', '📦',
      '🚚', '💳', '💵', '🪙', '🏷️', '🧾', '🎁', '💎',
      '🪡', '👗', '👔', '🕶️', '🔑', '📍', '🛒', '🏪',
    ],
  },
  {
    id: 'symbols',
    label: 'Symbols',
    icon: 'pound',
    emojis: [
      '✅', '✔️', '❌', '⭐', '🌟', '💯', '🔥', '⚡',
      '💥', '❤️', '💚', '🖤', '💛', '💬', '🔔', '📢',
      '⚠️', '♻️', '🆕', '🆓', '🔝', '➡️', '⬅️', '⬆️',
    ],
  },
];

const CONTEXT_SUGGESTIONS: { keywords: string[]; suggestions: string[] }[] = [
  {
    keywords: ['price', 'how much', 'cost', 'naira', '₦'],
    suggestions: ['₦35,000', 'Delivery is ₦2,500', 'Send your address'],
  },
  {
    keywords: ['pay', 'paid', 'transfer', 'account', 'bank', 'confirm'],
    suggestions: ['Payment confirmed ✅', 'Thank you!', 'Sending receipt now'],
  },
  {
    keywords: ['deliver', 'dispatch', 'rider', 'lagos', 'abuja', 'shipping'],
    suggestions: ['2–3 business days', 'Same-day Lagos delivery', 'Track your order'],
  },
  {
    keywords: ['order', 'buy', 'want', 'available', 'stock'],
    suggestions: ['Yes, it is available!', 'How many pieces?', 'Here is our catalogue'],
  },
  {
    keywords: ['hello', 'hi', 'good', 'morning', 'afternoon', 'evening'],
    suggestions: ['Welcome! How can I help?', 'Good day!', 'Thanks for reaching out'],
  },
];

const DEFAULT_SUGGESTIONS = ['Thank you', 'Available in stock', 'Send your location'];

export function getContextualSuggestions(
  text: string,
  personalDictionary: string[] = [],
): string[] {
  const trimmed = text.trim();
  const lower = trimmed.toLowerCase();

  // Check if user is mid-word and match personal dictionary or common vendor words
  const lastWordMatch = lower.match(/([a-z0-9]+)$/);
  if (lastWordMatch && lastWordMatch[1].length >= 2) {
    const prefix = lastWordMatch[1];
    const commonWords = [
      ...personalDictionary,
      'available',
      'confirmed',
      'delivery',
      'discount',
      'dispatch',
      'invoice',
      'location',
      'Nigeria',
      'payment',
      'please',
      'receipt',
      'thank you',
      'transfer',
      'yesterday',
    ];
    const matches = commonWords
      .filter((w) => w.toLowerCase().startsWith(prefix) && w.toLowerCase() !== prefix)
      .slice(0, 3);
    if (matches.length > 0) {
      while (matches.length < 3) {
        matches.push(DEFAULT_SUGGESTIONS[matches.length]);
      }
      return matches;
    }
  }

  for (const rule of CONTEXT_SUGGESTIONS) {
    if (rule.keywords.some((kw) => lower.includes(kw))) {
      return rule.suggestions;
    }
  }

  return DEFAULT_SUGGESTIONS;
}
