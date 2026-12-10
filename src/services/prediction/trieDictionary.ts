import { DictionaryEntry } from './types';

interface TrieNode {
  children: Map<string, TrieNode>;
  entries: DictionaryEntry[];
}

/**
 * Memory-efficient Prefix Trie for fast O(L + k) dictionary prefix lookups.
 */
export class TrieDictionary {
  private root: TrieNode = { children: new Map(), entries: [] };
  private byNormalized: Map<string, DictionaryEntry> = new Map();

  // Derived views, rebuilt lazily whenever the dictionary changes so the
  // per-keystroke prediction path never re-allocates them.
  private allEntriesCache: DictionaryEntry[] | null = null;
  private spellCandidatesCache: Map<string, DictionaryEntry[]> = new Map();

  constructor(initialEntries: DictionaryEntry[] = []) {
    for (const item of initialEntries) {
      this.insert(item);
    }
  }

  insert(item: DictionaryEntry): void {
    const key = item.normalized;
    if (!key) return;
    this.byNormalized.set(key, item);
    this.invalidateDerived();

    let node = this.root;
    for (let i = 0; i < key.length; i++) {
      const ch = key[i];
      let next = node.children.get(ch);
      if (!next) {
        next = { children: new Map(), entries: [] };
        node.children.set(ch, next);
      }
      node = next;
    }

    const existingIdx = node.entries.findIndex((e) => e.normalized === key);
    if (existingIdx >= 0) {
      node.entries[existingIdx] = item;
    } else {
      node.entries.push(item);
    }
  }

  private invalidateDerived(): void {
    this.allEntriesCache = null;
    if (this.spellCandidatesCache.size > 0) {
      this.spellCandidatesCache.clear();
    }
  }

  has(word: string): boolean {
    return this.byNormalized.has(word.toLowerCase());
  }

  get(word: string): DictionaryEntry | undefined {
    return this.byNormalized.get(word.toLowerCase());
  }

  /**
   * Cached snapshot of every entry. The returned array is shared — treat it
   * as read-only.
   */
  allEntries(): DictionaryEntry[] {
    if (!this.allEntriesCache) {
      this.allEntriesCache = Array.from(this.byNormalized.values());
    }
    return this.allEntriesCache;
  }

  /**
   * Entries whose normalized length is within ±`delta` of `length`, cached
   * per (length, delta) so spell correction never rebuilds the list.
   * The returned array is shared — treat it as read-only.
   */
  spellCandidates(length: number, delta = 2): DictionaryEntry[] {
    const key = `${length}:${delta}`;
    const cached = this.spellCandidatesCache.get(key);
    if (cached) return cached;

    const out: DictionaryEntry[] = [];
    for (const e of this.byNormalized.values()) {
      if (Math.abs(e.normalized.length - length) <= delta) out.push(e);
    }
    this.spellCandidatesCache.set(key, out);
    return out;
  }

  /**
   * Finds up to `limit` entries matching `prefix`, including simple plural/suffix variants.
   */
  searchPrefix(prefix: string, limit = 16): DictionaryEntry[] {
    const norm = prefix.toLowerCase().trim();
    if (!norm) return [];

    let node: TrieNode | undefined = this.root;
    for (let i = 0; i < norm.length; i++) {
      node = node.children.get(norm[i]);
      if (!node) return [];
    }

    const results: DictionaryEntry[] = [];
    const stack: TrieNode[] = [node];

    while (stack.length > 0 && results.length < limit * 3) {
      const current = stack.pop()!;
      for (const e of current.entries) {
        results.push(e);
      }
      for (const child of current.children.values()) {
        stack.push(child);
      }
    }

    return results
      .sort((a, b) => b.baseWeight - a.baseWeight)
      .slice(0, limit);
  }
}
