import { COMMON_TYPO_HINTS } from './lexiconData';
import { DictionaryEntry } from './types';

const QWERTY_NEIGHBORS: Record<string, string> = {
  q: 'wa',
  w: 'qeas',
  e: 'wsdr',
  r: 'edft',
  t: 'rfgy',
  y: 'tghu',
  u: 'yhji',
  i: 'ujko',
  o: 'iklp',
  p: 'ol',
  a: 'qwsz',
  s: 'awedxz',
  d: 'serfcx',
  f: 'drtgvc',
  g: 'ftyhbv',
  h: 'gyujnb',
  j: 'huikmn',
  k: 'jiolm',
  l: 'kop',
  z: 'asx',
  x: 'zsdc',
  c: 'xdfv',
  v: 'cfgb',
  b: 'vghn',
  n: 'bhjm',
  m: 'njk',
};

function isKeyboardNeighbor(a: string, b: string): boolean {
  return (QWERTY_NEIGHBORS[a] ?? '').includes(b);
}

// Scratch buffers reused across weightedEditDistance calls. JS is
// single-threaded and the function never calls out to user code, so sharing
// them is safe and keeps the hot loop allocation-free. Float64, not Int32 —
// the weights are fractional (0.65 neighbour / 0.6 transposition) and an
// integer buffer silently truncates every non-whole distance to 0.
let scratchPrev2: Float64Array = new Float64Array(0);
let scratchPrev1: Float64Array = new Float64Array(0);
let scratchCur: Float64Array = new Float64Array(0);

function ensureScratch(cols: number): void {
  if (scratchPrev1.length < cols) {
    scratchPrev1 = new Float64Array(cols);
    scratchPrev2 = new Float64Array(cols);
    scratchCur = new Float64Array(cols);
  }
}

/** 26 letter bits plus one shared bucket for anything else (apostrophes…). */
function charBit(code: number): number {
  return code >= 97 && code <= 122 ? 1 << (code - 97) : 1 << 26;
}

/**
 * Cheap lower bound on the weighted edit distance: the length difference plus
 * how many characters each side is missing from the other. Returns `Infinity`
 * when the two strings clearly cannot be within `maxDist`.
 *
 * Weighted-safe: the cheapest substitution costs 0.65, so a character that is
 * absent from the other string can never be fixed for less than 0.65.
 *
 * This is what lets the spell-correction scan skip the full DP matrix for the
 * vast majority of dictionary words.
 */
function distanceLowerBound(
  s: string,
  t: string,
  maskS: number,
  maskT: number,
  maxDist: number,
): number {
  const lenDiff = Math.abs(s.length - t.length);
  if (lenDiff > maxDist) return Infinity;

  const cheapestOp = 0.65;
  const maxMissing = maxDist / cheapestOp;

  let missingInT = 0;
  for (let i = 0; i < s.length; i++) {
    if ((maskT & charBit(s.charCodeAt(i))) === 0) {
      missingInT++;
      if (missingInT > maxMissing) return Infinity;
    }
  }

  let missingInS = 0;
  for (let i = 0; i < t.length; i++) {
    if ((maskS & charBit(t.charCodeAt(i))) === 0) {
      missingInS++;
      if (missingInS > maxMissing) return Infinity;
    }
  }

  const lb = Math.max(lenDiff, cheapestOp * missingInT, cheapestOp * missingInS);
  return lb > maxDist ? Infinity : lb;
}

/**
 * Weighted Damerau-Levenshtein distance with QWERTY keyboard-neighbor awareness.
 * Substitutions between adjacent keys cost 0.65 instead of 1.0.
 *
 * Uses three rolling rows over reusable scratch buffers instead of allocating
 * a full (m+1)×(n+1) matrix per call.
 */
export function weightedEditDistance(a: string, b: string): number {
  const s = a.toLowerCase();
  const t = b.toLowerCase();
  const m = s.length;
  const n = t.length;

  if (m === 0) return n;
  if (n === 0) return m;

  const cols = n + 1;
  ensureScratch(cols);

  // prev1 = row i-1, prev2 = row i-2 (transpositions only), cur = row i.
  let prev1 = scratchPrev1;
  let prev2 = scratchPrev2;
  let cur = scratchCur;

  for (let j = 0; j < cols; j++) prev1[j] = j;
  for (let j = 0; j < cols; j++) prev2[j] = 0;

  for (let i = 1; i <= m; i++) {
    cur[0] = i;
    const chS = s.charCodeAt(i - 1);
    const chS2 = i > 1 ? s.charCodeAt(i - 2) : -1;
    for (let j = 1; j < cols; j++) {
      const chT = t.charCodeAt(j - 1);
      const subCost =
        chS === chT ? 0 : isKeyboardNeighbor(s[i - 1], t[j - 1]) ? 0.65 : 1.0;

      let best = prev1[j] + 1;
      const ins = cur[j - 1] + 1;
      if (ins < best) best = ins;
      const del = prev1[j - 1] + subCost;
      if (del < best) best = del;

      // Damerau transposition (e.g. recieve -> receive)
      if (i > 1 && j > 1 && chS === t.charCodeAt(j - 2) && chS2 === chT) {
        const trans = prev2[j - 2] + 0.6;
        if (trans < best) best = trans;
      }

      cur[j] = best;
    }
    // Rotate: recycle the oldest row as the next scratch buffer.
    const recycled = prev2;
    prev2 = prev1;
    prev1 = cur;
    cur = recycled;
  }

  return prev1[n];
}

export function matchCase(source: string, target: string): string {
  if (!source) return target;
  if (source === source.toUpperCase() && source.length > 1) {
    return target.toUpperCase();
  }
  if (source[0] === source[0].toUpperCase()) {
    return target.charAt(0).toUpperCase() + target.slice(1);
  }
  return target;
}

export interface SpellCorrectionMatch {
  word: string;
  distance: number;
  confidence: number;
}

export type SpellContextBoostFn = (normalizedCandidate: string) => number;

/**
 * Finds the best spelling correction for `rawWord`, respecting protected words
 * (Nigerian Pidgin, local names, personal dictionary, product names).
 * Optional `contextBoost` re-ranks near-ties using surrounding-word n-grams
 * (e.g. after "payment", prefer "received" over an equal-distance distractor).
 */
export function findBestSpellCorrection(
  rawWord: string,
  entries: DictionaryEntry[],
  protectedWords: Set<string>,
  learnedCorrections: Map<string, string>,
  contextBoost?: SpellContextBoostFn,
): SpellCorrectionMatch | null {
  const lower = rawWord.toLowerCase().trim();
  if (lower.length < 3) return null;
  if (protectedWords.has(lower)) return null;

  // 1. User-learned correction or high-confidence common typo map
  const userFixed = learnedCorrections.get(lower);
  if (userFixed) {
    return {
      word: matchCase(rawWord, userFixed),
      distance: 0.5,
      confidence: 0.98,
    };
  }

  const hintFixed = COMMON_TYPO_HINTS[lower];
  if (hintFixed) {
    return {
      word: matchCase(rawWord, hintFixed),
      distance: 0.6,
      confidence: 0.95,
    };
  }

  // 2. If word already exists in dictionary, do not autocorrect
  if (entries.some((e) => e.normalized === lower)) {
    return null;
  }

  let best: SpellCorrectionMatch | null = null;
  let bestScore = -Infinity;
  const maxDist = lower.length <= 4 ? 1.1 : lower.length <= 7 ? 1.75 : 2.2;

  // Presence mask of the typed word, computed once for the whole scan.
  let maskLower = 0;
  for (let i = 0; i < lower.length; i++) {
    maskLower |= charBit(lower.charCodeAt(i));
  }

  for (const candidate of entries) {
    if (Math.abs(candidate.normalized.length - lower.length) > 2) continue;
    // Prefer same starting letter for high precision
    if (candidate.normalized[0] !== lower[0] && lower.length <= 5) continue;

    const norm = candidate.normalized;

    // Cheap lower bound — skips the DP matrix for candidates that are
    // clearly too far away to be a plausible correction.
    let maskCand = 0;
    for (let i = 0; i < norm.length; i++) {
      maskCand |= charBit(norm.charCodeAt(i));
    }
    if (distanceLowerBound(lower, norm, maskLower, maskCand, maxDist) === Infinity) {
      continue;
    }

    const dist = weightedEditDistance(lower, norm);
    if (dist <= maxDist) {
      const boost = contextBoost ? contextBoost(norm) : 0;
      const score = candidate.baseWeight / 100 - dist * 0.35 + boost;
      const confidence = Math.max(0.5, Math.min(0.95, 1 - dist / (maxDist + 0.8)));
      if (score > bestScore + 0.02) {
        bestScore = score;
        best = {
          word: matchCase(rawWord, candidate.word),
          distance: dist,
          confidence: Math.min(0.97, confidence + boost * 0.4),
        };
      }
    }
  }

  return best;
}
