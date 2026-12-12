// The search of the graph page as pure functions: an index of every package and class of the JAR (not only the ones
// in the picture), a query with a scope and the camel-case match of an IDE, and the ranking of the hits.

import type { Row } from './data/loader';

export type SearchScope = 'all' | 'package' | 'class';
export type SearchKind = 'package' | 'class';

/** A package or a class of the JAR: its full name, the short name it is drawn with and the package that holds it. */
export interface Entry {
  name: string;
  label: string;
  kind: SearchKind;
  /** The package of a class, the parent package of a package. */
  pkg: string;
}

export interface Query {
  text: string;
  regex: RegExp;
  /** The camel-case reading of the text (`HRW` for `HtmlReportWriter`); null when it does not apply. */
  camel: RegExp | null;
  scope: SearchScope;
}

const text = (value: unknown) => String(value ?? '');
const lastSegment = (name: string) => name.slice(name.lastIndexOf('.') + 1);
const parentOf = (name: string) => name.slice(0, Math.max(name.lastIndexOf('.'), 0));

/** The packages and classes of the JAR from the rows of `nodes.js`, inside [within] (the page's start package, empty for all). */
export function indexOf(rows: Row[], within = ''): Entry[] {
  const inside = (name: string) => within === '' || name.startsWith(`${within}.`);
  return rows
    .filter((r) => r.external !== true && (r.level === 'package' || r.level === 'class') && inside(text(r.name)))
    .map((r) => {
      const name = text(r.name);
      return { name, label: lastSegment(name), kind: r.level as SearchKind, pkg: r.level === 'class' ? text(r.package) || parentOf(name) : parentOf(name) };
    });
}

const escapeRegex = (s: string) => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
const HUMP = '[a-z0-9_$]*';

/**
 * The camel-case reading of [query]: every capital starts a hump of the short name, so `HRW` and `HtmlRW` find
 * `HtmlReportWriter`. Only for a query of name characters; case matters here, the first letter is taken as a capital.
 */
export function camelRegex(query: string): RegExp | null {
  if (!/^[A-Za-z0-9_$]+$/.test(query) || !/[A-Z]/.test(query)) return null;
  const capitalised = query[0].toUpperCase() + query.slice(1);
  const parts = capitalised.match(/[A-Z][^A-Z]*|[^A-Z]+/g) ?? [];
  return new RegExp(`^${parts.map((p) => escapeRegex(p) + HUMP).join('')}`);
}

/** The compiled query; `query` is null for an empty text, `error` set for text that is no regular expression. */
export function compileQuery(input: string, scope: SearchScope): { query: Query | null; error: boolean } {
  const trimmed = input.trim();
  if (trimmed === '') return { query: null, error: false };
  try {
    return { query: { text: trimmed, regex: new RegExp(trimmed, 'i'), camel: camelRegex(trimmed), scope }, error: false };
  } catch {
    return { query: null, error: true };
  }
}

/** Whether a package or class matches: it is in the scope, and its short or full name matches, or its short name reads as the camel-case text. */
export function matchesQuery(query: Query, name: string, label: string, kind: SearchKind): boolean {
  if (query.scope !== 'all' && query.scope !== kind) return false;
  return query.regex.test(label) || query.regex.test(name) || (query.camel?.test(label) ?? false);
}

function rank(query: Query, entry: Entry): number {
  const wanted = query.text.toLowerCase();
  const label = entry.label.toLowerCase();
  if (label === wanted) return 0;
  if (label.startsWith(wanted)) return 1;
  if (label.includes(wanted)) return 2;
  if (query.camel?.test(entry.label)) return 3;
  return 4;
}

/** The hits for [query], best first (short name equal, then starting with, then containing, then camel case, then the rest); at most [limit], `total` counts all. */
export function search(index: Entry[], query: Query, limit: number): { hits: Entry[]; total: number } {
  const found = index.filter((e) => matchesQuery(query, e.name, e.label, e.kind));
  const ranked = found
    .map((entry) => ({ entry, rank: rank(query, entry) }))
    .sort((a, b) => a.rank - b.rank || a.entry.label.length - b.entry.label.length || a.entry.name.localeCompare(b.entry.name));
  return { hits: ranked.slice(0, limit).map((r) => r.entry), total: found.length };
}
