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


/** A step of the colour of a metric as the legend writes it: `op` is gt, gte, lt, lte, eq, between or else. */
export interface ColorStep { op: string; value?: number; from?: number; to?: number; color: string }

const COLOUR_WORD: Record<string, string> = { MEDIUM: 'Medium', HIGH: 'High' };

/** The comparison of a step as people read it: `> 100`, `≥ 20`, `1.5 to 4`. */
function stepText(s: ColorStep): string {
  switch (s.op) {
    case 'gt': return `> ${s.value}`;
    case 'gte': return `≥ ${s.value}`;
    case 'lt': return `< ${s.value}`;
    case 'lte': return `≤ ${s.value}`;
    case 'eq': return `= ${s.value}`;
    case 'between': return `${s.from} to ${s.to}`;
    default: return '';
  }
}

/** What the colour of a value means, from the steps of the legend: `Medium > 50, High > 100`. Empty if there is none. */
export function colourLimits(steps: ColorStep[] | undefined): string {
  const parts = (steps ?? [])
    .filter((s) => s.op !== 'else' && COLOUR_WORD[s.color])
    .map((s) => `${COLOUR_WORD[s.color]} ${stepText(s)}`);
  return parts.reverse().join(', ');
}

/** The colour name (NONE, LOW, MEDIUM, HIGH) of the first step that holds for the value. */
export function stepColor(value: number, steps: ColorStep[]): string | undefined {
  const holds = (s: ColorStep): boolean => {
    switch (s.op) {
      case 'gt': return value > s.value!;
      case 'gte': return value >= s.value!;
      case 'lt': return value < s.value!;
      case 'lte': return value <= s.value!;
      case 'eq': return value === s.value;
      case 'between': return value >= s.from! && value <= s.to!;
      default: return true;
    }
  };
  return steps.find(holds)?.color;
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
