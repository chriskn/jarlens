import type { ColDef } from 'ag-grid-community';
import type { Row } from './data/loader';
import { bandRank } from './levels';

function namedObject(v: object): string {
  const o = v as { name?: string; from?: string; to?: string };
  return o.name ?? (o.from !== undefined ? `${o.from} -> ${o.to}` : JSON.stringify(v));
}

export function formatCell(value: unknown): string {
  if (Array.isArray(value)) {
    return value.map((v) => (typeof v === 'object' && v !== null ? (namedObject(v)) : String(v))).join('; ');
  }
  return value == null ? '' : String(value);
}

/** An empty cell: nothing, an empty text or an empty list. */
export const isEmpty = (value: unknown): boolean => value === null || value === undefined || value === '' || (Array.isArray(value) && value.length === 0);

/**
 * The sort of every column: empty cells come last in both directions (as in Excel), bands (severity) run from
 * the most severe or best band down, numbers by value, text without regard to case and with numbers inside by value.
 */
export function compareCells(a: unknown, b: unknown, descending: boolean): number {
  const emptyA = isEmpty(a);
  const emptyB = isEmpty(b);
  if (emptyA || emptyB) {
    // the grid reverses the result of a descending sort; a blank must stay below either way
    return emptyA && emptyB ? 0 : (emptyA ? 1 : -1) * (descending ? -1 : 1);
  }
  const rankA = bandRank(a);
  const rankB = bandRank(b);
  if (rankA !== undefined && rankB !== undefined) {
    return rankA - rankB;
  }
  if (typeof a === 'number' && typeof b === 'number') {
    return a - b;
  }
  return formatCell(a).localeCompare(formatCell(b), undefined, { numeric: true, sensitivity: 'base' });
}

/** Pixels of a character in the table font, and of the padding, the sort arrow and the filter button of a header. */
const CHAR = 7.6;
const MONO_CHAR = 8.2;
const CELL_PADDING = 36;
const HEADER_EXTRA = 84;
/** A cell shows at most this many characters; longer text is cut with an ellipsis (the tooltip has all of it). */
const MAX_CHARS = 100;
const MIN_WIDTH = 60;

/** Width of a column that shows its header and its widest cell whole (at most 100 characters); a sort leaves it alone. */
export function widthOf(label: string, texts: Iterable<string>, mono: boolean): number {
  let longest = 0;
  for (const text of texts) {
    longest = Math.max(longest, Math.min(text.length, MAX_CHARS));
  }
  const cells = longest * (mono ? MONO_CHAR : CHAR) + CELL_PADDING;
  // a header wraps at its spaces, so only its longest word has to fit
  const header = Math.max(...label.split(/\s+/).map((word) => word.length)) * CHAR + HEADER_EXTRA;
  return Math.ceil(Math.max(MIN_WIDTH, cells, header));
}

/** Columns with few distinct values (severity, kind, category ...) get a filter that lists them. */
const MAX_LISTED_VALUES = 24;
export function listedValues(key: string, rows: Row[]): string[] | undefined {
  const values = new Set<string>();
  for (const row of rows) {
    const value = row[key];
    if (!isEmpty(value)) {
      values.add(formatCell(value));
      if (values.size > MAX_LISTED_VALUES) {
        return undefined;
      }
    }
  }
  return [...values].sort((a, b) => compareCells(a, b, false));
}


/** A name without the root package of the JAR (`org.acme.web.Page` is `web.Page` under `org.acme`). */
export function relativeName(name: string, root: string): string {
  return root && name.startsWith(`${root}.`) ? name.slice(root.length + 1) : name;
}

/** The root package of the JAR, from the summary; names show relative to it. Empty when the page has no summary. */
export function rootPackage(): string {
  const summary = (window as unknown as { JARLENS?: { summary?: { provenance?: { rootPackage?: string } } } }).JARLENS?.summary;
  return summary?.provenance?.rootPackage ?? '';
}

/**
 * The first visible name column takes the room the others leave, so a table with few columns still reaches the right edge.
 * It never gets narrower than its content width; a column the user resizes drops out of the flex by itself.
 */
export function fillWidth(defs: ColDef[], names: ReadonlySet<string>): ColDef[] {
  const first = defs.find((d) => d.hide !== true && names.has(String(d.field)));
  return defs.map((d) => (d === first ? { ...d, flex: 1, minWidth: d.width } : d));
}

/** The least width of a column that shares the room with others. */
const SHARED_MIN_WIDTH = 120;

/**
 * Columns that share the room: each takes a part of it as long as its longest shown name, so a short name does not get
 * what a long one needs. The columns of [longest] (key -> characters of the longest name) change, the others stay.
 */
export function shareWidth(defs: ColDef[], longest: ReadonlyMap<string, number>): ColDef[] {
  return defs.map((d) => {
    const chars = longest.get(String(d.field));
    return chars === undefined ? d : { ...d, flex: Math.max(chars, 1), minWidth: SHARED_MIN_WIDTH };
  });
}
