import type { Product } from '../../types/product';

import {
  CORE_LEXICON,
  SEED_BIGRAMS,
  SEED_TRIGRAMS,
  SENTENCE_COMPLETIONS,
} from './lexiconData';
import { findBestSpellCorrection, matchCase } from './spellCorrector';
import { TrieDictionary } from './trieDictionary';
import type {
  CorrectionRecord,
  LanguageLocale,
  LearnedWordRecord,
  NgramRecord,
  PredictionCandidate,
  PredictionResult,
  RankingWeights,
  TypingContextTag,
} from './types';

export const DEFAULT_RANKING_WEIGHTS: RankingWeights = {
  prefixMatch: 35,
  contextMatch: 18,
  personalFrequency: 30,
  globalFrequency: 14,
  recency: 18,
  ngramProbability: 36,
  userCorrection: 24,
  negativePenalty: 14,
  languageBoost: 10,
};

/** Auto-replace on space only above this confidence (hints/learned sit at 0.95+). */
export const AUTOCORRECT_CONFIDENCE_THRESHOLD = 0.72;

export interface LearningSnapshot {
  learnedWords: LearnedWordRecord[];
  ngrams: NgramRecord[];
  corrections: CorrectionRecord[];
}

export interface PredictOptions {
  isSensitiveField?: boolean;
  locales?: LanguageLocale[];
  autocorrectEnabled?: boolean;
  sentenceCompletionEnabled?: boolean;
}

export class PredictionEngine {
  private trie: TrieDictionary;
  private learnedWords: Map<string, LearnedWordRecord> = new Map();
  private ngrams: Map<string, NgramRecord[]> = new Map();
  private corrections: Map<string, CorrectionRecord> = new Map();
  private protectedWords: Set<string> = new Set();
  private products: Product[] = [];
  private weights: RankingWeights;
  private learningEnabled = true;

  // Simple LRU-style lookup cache for prefix queries
  private prefixCache: Map<string, PredictionCandidate[]> = new Map();

  // Derived "typo -> correction" view, rebuilt only when corrections change.
  private correctionsDirty = true;
  private learnedCorrCache: Map<string, string> = new Map();

  constructor(weights: RankingWeights = DEFAULT_RANKING_WEIGHTS) {
    this.weights = weights;
    this.trie = new TrieDictionary(CORE_LEXICON);
    for (const e of CORE_LEXICON) {
      if (e.isProtected) {
        this.protectedWords.add(e.normalized);
      }
    }
  }

  setLearningEnabled(enabled: boolean): void {
    this.learningEnabled = enabled;
  }

  setProducts(products: Product[]): void {
    this.products = products;
    for (const p of products) {
      const tokens = p.name.split(/\s+/).filter((t) => t.length >= 2);
      for (const tok of tokens) {
        const norm = tok.toLowerCase();
        this.protectedWords.add(norm);
        if (!this.trie.has(norm)) {
          this.trie.insert({
            word: tok,
            normalized: norm,
            baseWeight: 84,
            locales: ['en-NG'],
            context: 'business_sales',
            isProtected: true,
          });
        }
      }
    }
    this.prefixCache.clear();
  }

  syncPersonalDictionary(words: string[]): void {
    for (const w of words) {
      const trimmed = w.trim();
      if (!trimmed) continue;
      this.addUserDictionaryWord(trimmed);
    }
  }

  loadSnapshot(snapshot: LearningSnapshot): void {
    this.learnedWords.clear();
    this.ngrams.clear();
    this.corrections.clear();

    for (const lw of snapshot.learnedWords) {
      this.learnedWords.set(lw.normalized, lw);
      if (lw.source === 'user') {
        this.protectedWords.add(lw.normalized);
      }
      if (!this.trie.has(lw.normalized)) {
        this.trie.insert({
          word: lw.preferredCase || lw.word,
          normalized: lw.normalized,
          baseWeight: Math.min(98, 72 + lw.frequency * 2),
          locales: ['en-NG'],
          context: lw.contextTag,
          isProtected: lw.source === 'user',
        });
      }
    }

    for (const ng of snapshot.ngrams) {
      const list = this.ngrams.get(ng.contextKey) ?? [];
      list.push(ng);
      this.ngrams.set(ng.contextKey, list);
    }

    for (const corr of snapshot.corrections) {
      this.corrections.set(corr.typo, corr);
    }
    this.correctionsDirty = true;
    this.prefixCache.clear();
  }

  exportSnapshot(): LearningSnapshot {
    const allNgrams: NgramRecord[] = [];
    for (const list of this.ngrams.values()) {
      allNgrams.push(...list);
    }
    return {
      learnedWords: Array.from(this.learnedWords.values()),
      ngrams: allNgrams,
      corrections: Array.from(this.corrections.values()),
    };
  }

  clearLearnedData(): void {
    this.learnedWords.clear();
    this.ngrams.clear();
    this.corrections.clear();
    this.correctionsDirty = true;
    this.prefixCache.clear();
  }

  addUserDictionaryWord(word: string): void {
    const cleaned = word.trim();
    if (!cleaned) return;
    const norm = cleaned.toLowerCase();
    this.protectedWords.add(norm);

    const existing = this.learnedWords.get(norm);
    this.learnedWords.set(norm, {
      word: cleaned,
      normalized: norm,
      frequency: (existing?.frequency ?? 0) + 3,
      lastUsedMs: Date.now(),
      source: 'user',
      preferredCase: cleaned,
      contextTag: existing?.contextTag ?? 'general',
      rejectedCount: 0,
    });

    this.trie.insert({
      word: cleaned,
      normalized: norm,
      baseWeight: 92,
      locales: ['en-NG', 'en-GB', 'en-US'],
      isProtected: true,
    });
    this.prefixCache.clear();
  }

  /**
   * How well `candidate` fits after `prevWord` in seed + learned n-grams.
   * Used to re-rank spell-correction near-ties (context-aware autocorrect).
   */
  private ngramContextBoost(candidateNorm: string, prevWord: string): number {
    if (!prevWord) return 0;
    let boost = 0;
    const seed = SEED_BIGRAMS[prevWord];
    if (seed?.some((w) => w.toLowerCase() === candidateNorm)) {
      boost += 0.22;
    }
    const learned = this.ngrams
      .get(prevWord)
      ?.find((n) => n.nextWord.toLowerCase() === candidateNorm);
    if (learned) {
      boost += Math.min(0.4, 0.08 * learned.frequency);
      if (learned.rejectedCount > 0) {
        boost -= 0.1 * learned.rejectedCount;
      }
    }
    return boost;
  }

  /**
   * Safely infers conversation context without assuming every chat is business.
   * Only the tail of the text is scanned — context keywords show up near the
   * cursor, and this keeps the cost flat as the message grows.
   */
  inferContext(text: string): TypingContextTag {
    const tail =
      text.length > 240 ? text.slice(-240).replace(/^\S*\s/, '') : text;
    const lower = tail.toLowerCase();
    if (/\b(pay|paid|transfer|account|bank|opay|moniepoint|receipt|gtbank)\b/.test(lower)) {
      return 'payment';
    }
    if (/\b(deliver|delivery|dispatch|rider|pickup|address|location|lagos|abuja|lekki)\b/.test(lower)) {
      return 'delivery';
    }
    if (/\b(order|price|available|stock|catalogue|patronage|buy|purchase|discount|wholesale)\b/.test(lower)) {
      return 'business_sales';
    }
    if (/\b(sorry|unavailable|refund|issue|help|apologize)\b/.test(lower)) {
      return 'support';
    }
    if (/\b(good morning|good afternoon|good evening|hello|hi|bawo|ndewo|sannu)\b/.test(lower)) {
      return 'greeting';
    }
    return 'general';
  }

  /**
   * Learns a confirmed word + bigrams/trigrams after Space/Enter/accepted suggestion.
   * Strictly skipped in sensitive/password fields or when learning is disabled.
   */
  learnConfirmedWord(
    rawWord: string,
    previousTokens: string[],
    fullText: string,
    isSensitiveField = false,
  ): void {
    if (isSensitiveField || !this.learningEnabled) return;
    const cleaned = rawWord.replace(/^[.,!?;:"'()]+|[.,!?;:"'()]+$/g, '').trim();
    if (cleaned.length < 2 || /^\d+$/.test(cleaned)) return;

    const norm = cleaned.toLowerCase();
    const now = Date.now();
    const context = this.inferContext(fullText);

    const prev = this.learnedWords.get(norm);
    const nextFreq = (prev?.frequency ?? 0) + 1;
    this.learnedWords.set(norm, {
      word: cleaned,
      normalized: norm,
      frequency: nextFreq,
      lastUsedMs: now,
      source: prev?.source ?? 'auto',
      preferredCase: cleaned,
      contextTag: context,
      rejectedCount: Math.max(0, (prev?.rejectedCount ?? 0) - 0.5),
    });

    // Only promote into the completion/spell dictionary once the user has
    // confirmed the word twice — a single typo never becomes permanent.
    if (!this.trie.has(norm) && (nextFreq >= 2 || prev?.source === 'user')) {
      this.trie.insert({
        word: cleaned,
        normalized: norm,
        baseWeight: 74,
        locales: ['en-NG'],
        context,
      });
    }

    // Learn bigram & trigram from previousTokens
    if (previousTokens.length >= 1) {
      const prev1 = previousTokens[previousTokens.length - 1].toLowerCase();
      this.upsertNgram(prev1, cleaned, now);
    }
    if (previousTokens.length >= 2) {
      const prev2 = `${previousTokens[previousTokens.length - 2].toLowerCase()} ${previousTokens[previousTokens.length - 1].toLowerCase()}`;
      this.upsertNgram(prev2, cleaned, now);
    }

    this.prefixCache.clear();
  }

  private upsertNgram(contextKey: string, nextWord: string, nowMs: number): void {
    const list = this.ngrams.get(contextKey) ?? [];
    const existing = list.find(
      (n) => n.nextWord.toLowerCase() === nextWord.toLowerCase(),
    );
    if (existing) {
      existing.frequency += 1;
      existing.lastUsedMs = nowMs;
      existing.nextWord = nextWord;
    } else {
      list.push({
        contextKey,
        nextWord,
        frequency: 1,
        lastUsedMs: nowMs,
        rejectedCount: 0,
      });
    }
    this.ngrams.set(contextKey, list);
  }

  recordAcceptedSuggestion(suggestion: string, contextKey: string): void {
    if (!this.learningEnabled) return;
    const firstWord = suggestion.trim().split(/\s+/)[0];
    if (!firstWord) return;
    const norm = firstWord.toLowerCase();
    const lw = this.learnedWords.get(norm);
    if (lw) {
      lw.frequency += 2;
      lw.lastUsedMs = Date.now();
      lw.rejectedCount = Math.max(0, lw.rejectedCount - 1);
    } else {
      this.learnedWords.set(norm, {
        word: firstWord,
        normalized: norm,
        frequency: 2,
        lastUsedMs: Date.now(),
        source: 'auto',
        preferredCase: firstWord,
        contextTag: 'general',
        rejectedCount: 0,
      });
    }

    if (contextKey) {
      this.upsertNgram(contextKey.toLowerCase(), suggestion.trim(), Date.now());
    }
    this.prefixCache.clear();
  }

  /**
   * Negative learning: softly demotes ignored or undone suggestions in that context.
   * Never permanently blacklists a word from a single rejection.
   */
  recordRejectedSuggestion(suggestion: string, contextKey: string): void {
    if (!this.learningEnabled) return;
    const norm = suggestion.trim().toLowerCase();
    const lw = this.learnedWords.get(norm);
    if (lw) {
      lw.rejectedCount = Math.min(8, lw.rejectedCount + 1);
    }
    if (contextKey) {
      const list = this.ngrams.get(contextKey.toLowerCase());
      const item = list?.find((n) => n.nextWord.toLowerCase() === norm);
      if (item) {
        item.rejectedCount = Math.min(8, item.rejectedCount + 1);
      }
    }
    this.prefixCache.clear();
  }

  recordCorrection(typo: string, corrected: string): void {
    if (!this.learningEnabled) return;
    const t = typo.toLowerCase();
    const existing = this.corrections.get(t);
    this.corrections.set(t, {
      typo: t,
      corrected: corrected.toLowerCase(),
      frequency: (existing?.frequency ?? 0) + 1,
      rejectedCount: 0,
    });
    this.correctionsDirty = true;
  }

  recordCorrectionUndo(originalWord: string, correctedWord: string): void {
    if (!this.learningEnabled) return;
    const origNorm = originalWord.toLowerCase();
    // Protect user's intended word and demote the unwanted correction
    this.protectedWords.add(origNorm);
    const existing = this.corrections.get(origNorm);
    if (existing && existing.corrected === correctedWord.toLowerCase()) {
      existing.rejectedCount += 2;
    }
    this.correctionsDirty = true;
    this.addUserDictionaryWord(originalWord);
  }

  /**
   * `typo -> corrected` map used by spell correction. Rebuilt only when the
   * underlying corrections change instead of on every keystroke.
   */
  private learnedCorrectionsView(): Map<string, string> {
    if (this.correctionsDirty) {
      const map = new Map<string, string>();
      for (const v of this.corrections.values()) {
        if (v.rejectedCount < 2) map.set(v.typo, v.corrected);
      }
      this.learnedCorrCache = map;
      this.correctionsDirty = false;
    }
    return this.learnedCorrCache;
  }

  /**
   * Main prediction entry point. Returns top 3 suggestions, optional autocorrect,
   * and optional sentence completion.
   */
  predict(textBeforeCursor: string, options: PredictOptions = {}): PredictionResult {
    const start = Date.now();
    const {
      isSensitiveField = false,
      locales = ['en-NG', 'en-GB', 'en-US'],
      autocorrectEnabled = true,
      sentenceCompletionEnabled = true,
    } = options;

    if (isSensitiveField) {
      return {
        suggestions: [],
        autocorrectCandidate: null,
        sentenceCompletion: null,
        unknownWordToAdd: null,
        detectedContext: 'general',
        latencyMs: Date.now() - start,
      };
    }

    const detectedContext = this.inferContext(textBeforeCursor);
    const endsWithSpace = textBeforeCursor.length === 0 || /[\s\n]$/.test(textBeforeCursor);
    const tokens = textBeforeCursor
      .trim()
      .split(/\s+/)
      .filter(Boolean);

    // Case A: Mid-word prefix completion & spelling correction
    if (!endsWithSpace && tokens.length > 0) {
      const currentWord = tokens[tokens.length - 1];
      const prevTokens = tokens.slice(0, -1);
      const candidates = this.predictCurrentWord(
        currentWord,
        prevTokens,
        detectedContext,
        locales,
      );

      let autocorrectCandidate: PredictionCandidate | null = null;
      if (autocorrectEnabled && currentWord.length >= 3) {
        const lowerWord = currentWord.toLowerCase();
        const isUserWord =
          this.protectedWords.has(lowerWord) ||
          (this.learnedWords.get(lowerWord)?.frequency ?? 0) >= 2;

        // Never rewrite words the user has deliberately confirmed before
        if (!isUserWord) {
          const prev1 =
            prevTokens.length > 0
              ? prevTokens[prevTokens.length - 1].toLowerCase()
              : '';
          // `spellCandidates` is a cached, length-bounded view — the scan
          // never touches words that are too short/long to be a match, and
          // words already in the dictionary short-circuit entirely.
          const spell = this.trie.has(lowerWord)
            ? null
            : findBestSpellCorrection(
                currentWord,
                this.trie.spellCandidates(lowerWord.length),
                this.protectedWords,
                this.learnedCorrectionsView(),
                (candidateNorm) =>
                  this.ngramContextBoost(candidateNorm, prev1),
              );
          if (spell && spell.word.toLowerCase() !== currentWord.toLowerCase()) {
            autocorrectCandidate = {
              text: spell.word,
              kind: 'autocorrect',
              score: 90 * spell.confidence,
              isAutocorrect: true,
              originalWord: currentWord,
              confidence: spell.confidence,
            };
          }
        }
      }

      // Merge autocorrect into top 3 if prefix matches are sparse
      const merged = [...candidates];
      if (
        autocorrectCandidate &&
        !merged.some(
          (m) => m.text.toLowerCase() === autocorrectCandidate!.text.toLowerCase(),
        )
      ) {
        merged.unshift(autocorrectCandidate);
      }

      const unknownWordToAdd =
        currentWord.length >= 3 &&
        /^[a-zA-Z'-]+$/.test(currentWord) &&
        !this.trie.has(currentWord) &&
        !this.learnedWords.has(currentWord.toLowerCase())
          ? currentWord
          : null;

      return {
        suggestions: merged.slice(0, 3),
        autocorrectCandidate,
        sentenceCompletion: null,
        unknownWordToAdd,
        detectedContext,
        latencyMs: Date.now() - start,
      };
    }

    // Case B: Next-word prediction & optional sentence completion
    const nextCandidates = this.predictNextWord(tokens, detectedContext, locales);
    let sentenceCompletion: string | null = null;
    if (sentenceCompletionEnabled && tokens.length >= 2) {
      const last3 = tokens.slice(-3).join(' ').toLowerCase();
      const last2 = tokens.slice(-2).join(' ').toLowerCase();
      const match = SENTENCE_COMPLETIONS[last3] ?? SENTENCE_COMPLETIONS[last2];
      if (match && match.length > 0) {
        sentenceCompletion = match[0];
      }
    }

    return {
      suggestions: nextCandidates.slice(0, 3),
      autocorrectCandidate: null,
      sentenceCompletion,
      unknownWordToAdd: null,
      detectedContext,
      latencyMs: Date.now() - start,
    };
  }

  private predictCurrentWord(
    rawPrefix: string,
    prevTokens: string[],
    context: TypingContextTag,
    locales: LanguageLocale[],
  ): PredictionCandidate[] {
    const lower = rawPrefix.toLowerCase();
    const trieMatches = this.trie.searchPrefix(lower, 18);
    const now = Date.now();
    const prev1 = prevTokens.length > 0 ? prevTokens[prevTokens.length - 1].toLowerCase() : '';

    const scored: PredictionCandidate[] = trieMatches.map((entry) => {
      const learned = this.learnedWords.get(entry.normalized);
      const exactPrefixBonus = entry.normalized.startsWith(lower)
        ? this.weights.prefixMatch * (lower.length / Math.max(1, entry.normalized.length))
        : 0;
      const globalScore = (entry.baseWeight / 100) * this.weights.globalFrequency;
      const personalScore = learned
        ? Math.min(1, learned.frequency / 8) * this.weights.personalFrequency
        : 0;
      const recencyScore = learned
        ? Math.exp(-(now - learned.lastUsedMs) / (1000 * 60 * 60 * 24)) *
          this.weights.recency
        : 0;
      const contextScore =
        entry.context === context ? this.weights.contextMatch : 0;
      const langScore = entry.locales.some((l) => locales.includes(l))
        ? this.weights.languageBoost
        : 0;
      const negPenalty = learned
        ? learned.rejectedCount * this.weights.negativePenalty
        : 0;

      // Boost if bigram also predicts this word
      let ngramScore = 0;
      if (prev1) {
        const seedBigram = SEED_BIGRAMS[prev1] ?? [];
        if (seedBigram.some((w) => w.toLowerCase() === entry.normalized)) {
          ngramScore += this.weights.ngramProbability * 0.5;
        }
        const learnedNg = this.ngrams.get(prev1)?.find(
          (n) => n.nextWord.toLowerCase() === entry.normalized,
        );
        if (learnedNg) {
          ngramScore +=
            Math.min(1, learnedNg.frequency / 5) * this.weights.ngramProbability;
        }
      }

      const display =
        learned?.preferredCase && rawPrefix === rawPrefix.toLowerCase()
          ? learned.preferredCase
          : matchCase(rawPrefix, entry.word);

      return {
        text: display,
        kind: 'completion',
        score:
          exactPrefixBonus +
          globalScore +
          personalScore +
          recencyScore +
          contextScore +
          langScore +
          ngramScore -
          negPenalty,
        isPersonal: Boolean(learned),
      };
    });

    // Also include catalogue product name completions if prefix matches
    for (const prod of this.products) {
      if (
        prod.name.toLowerCase().startsWith(lower) &&
        !scored.some((s) => s.text.toLowerCase() === prod.name.toLowerCase())
      ) {
        scored.push({
          text: prod.name,
          kind: 'product',
          score: this.weights.prefixMatch + this.weights.contextMatch + 15,
          isPersonal: true,
        });
      }
    }

    return scored.sort((a, b) => b.score - a.score);
  }

  private predictNextWord(
    tokens: string[],
    context: TypingContextTag,
    locales: LanguageLocale[],
  ): PredictionCandidate[] {
    const candidates = new Map<string, PredictionCandidate>();
    const now = Date.now();

    const addCandidate = (
      word: string,
      score: number,
      kind: PredictionCandidate['kind'] = 'next_word',
      isPersonal = false,
    ) => {
      const norm = word.toLowerCase();
      const existing = candidates.get(norm);
      if (!existing || score > existing.score) {
        candidates.set(norm, { text: word, kind, score, isPersonal });
      }
    };

    const last2 =
      tokens.length >= 2
        ? `${tokens[tokens.length - 2].toLowerCase()} ${tokens[tokens.length - 1].toLowerCase()}`
        : '';
    const last1 =
      tokens.length >= 1 ? tokens[tokens.length - 1].toLowerCase() : '';

    // 0. Cold start — no tokens yet: suggest everyday openers
    if (tokens.length === 0) {
      const openers: [string, number][] = [
        ['Hello', 46],
        ['Hi', 44],
        ['Yes', 42],
        ['Thank you', 40],
        ['Please', 38],
        ['OK', 36],
        ['Good morning', 34],
        ['Sorry', 33],
        ['Available', 32],
        ['I', 30],
      ];
      for (const [w, s] of openers) {
        addCandidate(w, s);
      }
    }

    // 1. Learned trigrams (highest priority)
    if (last2) {
      for (const ng of this.ngrams.get(last2) ?? []) {
        const recency =
          Math.exp(-(now - ng.lastUsedMs) / (1000 * 60 * 60 * 24)) *
          this.weights.recency;
        const score =
          this.weights.ngramProbability * 1.4 +
          Math.min(1, ng.frequency / 4) * this.weights.personalFrequency +
          recency -
          ng.rejectedCount * this.weights.negativePenalty;
        addCandidate(ng.nextWord, score, 'next_word', true);
      }

      // Seed trigrams
      const seed3 = SEED_TRIGRAMS[last2] ?? [];
      seed3.forEach((w, idx) => {
        addCandidate(w, this.weights.ngramProbability * (1.2 - idx * 0.15));
      });
    }

    // 2. Learned bigrams
    if (last1) {
      for (const ng of this.ngrams.get(last1) ?? []) {
        const recency =
          Math.exp(-(now - ng.lastUsedMs) / (1000 * 60 * 60 * 24)) *
          this.weights.recency;
        const score =
          this.weights.ngramProbability +
          Math.min(1, ng.frequency / 5) * this.weights.personalFrequency +
          recency -
          ng.rejectedCount * this.weights.negativePenalty;
        addCandidate(ng.nextWord, score, 'next_word', true);
      }

      // Seed bigrams
      const seed2 = SEED_BIGRAMS[last1] ?? [];
      seed2.forEach((w, idx) => {
        addCandidate(w, this.weights.ngramProbability * (0.95 - idx * 0.15));
      });
    }

    // 3. Context-aware & language fallback if < 3 candidates
    if (candidates.size < 3) {
      const contextualFallbacks: Record<TypingContextTag, string[]> = {
        general: ['Hello', 'Thank you', 'Please', 'Yes', 'OK', 'I will'],
        greeting: ['How are you?', 'Good day', 'Welcome!', 'Thank you'],
        business_sales: ['Available', 'Thank you', 'Order', 'Price', 'In stock'],
        payment: ['Confirmed', 'Received', 'Receipt', 'Payment', 'Pending'],
        delivery: ['Lagos', 'Abuja', 'Address', 'Ready', 'Dispatch'],
        support: ['Kindly', 'Sorry', 'Please', 'I will check', 'No problem'],
      };
      const pool = contextualFallbacks[context];
      pool.forEach((w, idx) => {
        addCandidate(w, 28 - idx * 3);
      });
    }

    // Slight boost for locale-matched entries
    for (const cand of candidates.values()) {
      const entry = this.trie.get(cand.text);
      if (entry && entry.locales.some((l) => locales.includes(l))) {
        cand.score += this.weights.languageBoost * 0.3;
      }
    }

    return Array.from(candidates.values()).sort((a, b) => b.score - a.score);
  }
}
