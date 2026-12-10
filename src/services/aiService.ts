import { AIActionOption, AIActionType, AIResult } from '@/types/keyboard';

export const AI_ACTIONS: AIActionOption[] = [
  {
    id: 'improve',
    label: 'Improve writing',
    description: 'Polish clarity, flow & tone',
    icon: 'auto-fix',
  },
  {
    id: 'grammar',
    label: 'Correct grammar',
    description: 'Fix spelling & punctuation',
    icon: 'spellcheck',
  },
  {
    id: 'professional',
    label: 'Rewrite professionally',
    description: 'Business-ready customer tone',
    icon: 'briefcase-outline',
  },
  {
    id: 'shorter',
    label: 'Make it shorter',
    description: 'Concise & direct message',
    icon: 'arrow-collapse-vertical',
  },
  {
    id: 'friendlier',
    label: 'Make it friendlier',
    description: 'Warm & approachable vibe',
    icon: 'emoticon-happy-outline',
  },
  {
    id: 'persuasive',
    label: 'Make it persuasive',
    description: 'Encourage customer checkout',
    icon: 'trending-up',
  },
  {
    id: 'translate',
    label: 'Translate',
    description: 'English ↔ Pidgin / French',
    icon: 'translate',
  },
  {
    id: 'reply',
    label: 'Generate a reply',
    description: 'Smart vendor response',
    icon: 'message-reply-text-outline',
  },
];

function cleanSentence(text: string): string {
  const trimmed = text.trim();
  if (!trimmed) return '';
  const capitalized = trimmed.charAt(0).toUpperCase() + trimmed.slice(1);
  return /[.!?]$/.test(capitalized) ? capitalized : `${capitalized}.`;
}

/**
 * Local mock AI writing service.
 * Structured as an async interface so a real LLM endpoint can be plugged in later
 * without changing UI components.
 */
export async function runAIAction(
  action: AIActionType,
  inputText: string,
  lastCustomerMessage?: string,
): Promise<AIResult> {
  // Simulate a brief network/inference delay for realistic UX
  await new Promise((resolve) => setTimeout(resolve, 350));

  const trimmed = inputText.trim();
  const base =
    trimmed ||
    'Hello! This item is currently available in stock. Let me know if you would like to place an order.';

  let generatedText = base;
  let note = 'Local prototype preview (connect API later)';

  switch (action) {
    case 'improve':
      generatedText = `${cleanSentence(base)} Please let us know if you need any further details or delivery options.`;
      break;

    case 'grammar':
      generatedText = cleanSentence(
        base
          .replace(/\bi\b/g, 'I')
          .replace(/\bu\b/g, 'you')
          .replace(/\bur\b/g, 'your')
          .replace(/\bpls\b/gi, 'please')
          .replace(/\bthx\b/gi, 'thank you')
          .replace(/\s+/g, ' '),
      );
      break;

    case 'professional':
      generatedText = `Good day. ${cleanSentence(base)} Kindly confirm your delivery address so we can process your order promptly. Thank you for choosing us.`;
      break;

    case 'shorter': {
      const words = base.split(/\s+/);
      generatedText =
        words.length > 10
          ? `${words.slice(0, 10).join(' ').replace(/[,;:]$/, '')}.`
          : cleanSentence(base);
      break;
    }

    case 'friendlier':
      generatedText = `Hi there! 😊 ${cleanSentence(base)} Happy to help anytime — just let us know! 🙏`;
      break;

    case 'persuasive':
      generatedText = `Great choice! ✨ ${cleanSentence(base)} Limited pieces are left in stock — order now for fast dispatch today! 🚚`;
      break;

    case 'translate':
      generatedText = `${cleanSentence(base)}\n\n[Pidgin]: How far! Dis item dey ground well-well. Make we package am send give you today?`;
      note = 'Mock English + Nigerian Pidgin preview';
      break;

    case 'reply': {
      const context = (lastCustomerMessage || trimmed).toLowerCase();
      if (context.includes('price') || context.includes('how much')) {
        generatedText =
          'Hello! Thank you for reaching out. The price is ₦35,000, and nationwide delivery takes 2–3 business days. Would you like me to reserve one for you?';
      } else if (context.includes('paid') || context.includes('transfer')) {
        generatedText =
          'Your payment has been confirmed! ✅ Thank you for your order. We are packaging it now and will share dispatch details shortly.';
      } else {
        generatedText =
          'Thank you for messaging us! Yes, this item is available and ready for dispatch. Kindly share your delivery location so we can confirm the total.';
      }
      break;
    }
  }

  return {
    action,
    originalText: inputText,
    generatedText,
    note,
  };
}
