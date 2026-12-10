export type LanguageLocale =
  | 'en-NG'
  | 'en-GB'
  | 'en-US'
  | 'pcm'
  | 'yo'
  | 'ig'
  | 'ha';

export type TypingContextTag =
  | 'general'
  | 'greeting'
  | 'business_sales'
  | 'payment'
  | 'delivery'
  | 'support';

export interface DictionaryEntry {
  word: string;
  normalized: string;
  baseWeight: number;
  locales: LanguageLocale[];
  context?: TypingContextTag;
  isProtected?: boolean; // Never aggressively autocorrect (Pidgin, local names, products)
}

export interface LearnedWordRecord {
  word: string;
  normalized: string;
  frequency: number;
  lastUsedMs: number;
  source: 'auto' | 'user';
  preferredCase: string;
  contextTag: TypingContextTag;
  rejectedCount: number;
}

export interface NgramRecord {
  contextKey: string; // e.g. "thank you for" or "your order"
  nextWord: string;
  frequency: number;
  lastUsedMs: number;
  rejectedCount: number;
}

export interface CorrectionRecord {
  typo: string;
  corrected: string;
  frequency: number;
  rejectedCount: number;
}

export interface RankingWeights {
  prefixMatch: number;
  contextMatch: number;
  personalFrequency: number;
  globalFrequency: number;
  recency: number;
  ngramProbability: number;
  userCorrection: number;
  negativePenalty: number;
  languageBoost: number;
}

export interface PredictionCandidate {
  text: string;
  kind: 'completion' | 'next_word' | 'autocorrect' | 'sentence' | 'product';
  score: number;
  isAutocorrect?: boolean;
  isPersonal?: boolean;
  originalWord?: string;
  /** 0..1 — how confident the engine is (autocorrect auto-apply uses this). */
  confidence?: number;
}

export interface PredictionResult {
  suggestions: PredictionCandidate[];
  autocorrectCandidate: PredictionCandidate | null;
  sentenceCompletion: string | null;
  unknownWordToAdd: string | null;
  detectedContext: TypingContextTag;
  latencyMs: number;
}

export interface UndoAutocorrectState {
  originalWord: string;
  correctedWord: string;
}
