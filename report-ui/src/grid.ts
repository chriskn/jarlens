import type { ColDef, ICellRendererParams } from 'ag-grid-community';
import EnumFilter from './components/EnumFilter.vue';
import RegexFilter from './components/RegexFilter.vue';
import { labelOf } from './labels';
import { link, type LinkParams, type Page } from './links';
import { loadFile, type Row } from './data/loader';
import { compareCells, fillWidth, formatCell, isEmpty, listedValues, relativeName, rootPackage, shareWidth, widthOf } from './cells';
import { colourLimits, stepColor, type ColorStep } from './colourSteps';
import { severityLevel, severityName } from './levels';

export interface ColumnOptions {
  /** Columns that show a link: key -> the page and the parameter the value fills. */
  links?: Record<string, { page: Page; param: keyof LinkParams }>;
  /** Columns that get the regex filter instead of the text filter. */
  regex?: string[];
  /** Columns that start hidden; the Columns menu of the grid shows them. */
  hide?: string[];
  /** Count columns: the cell shows the number as a link to the href of the row, and a dash for zero. */
  counts?: Record<string, (row: Row) => string>;
  /** The data file of the rows: the descriptions of its legend entries become the tooltip of the headers. */
  file?: string;
  /** Columns whose name in the legend differs from their key: key -> key in the legend of [file]. */
  legendKeys?: Record<string, string>;
  /** Columns whose header differs from the legend label and from the key: key -> header text. */
  labels?: Record<string, string>;
  /** Descriptions of columns the legend does not have: key -> text. */
  describe?: Record<string, string>;
  /** Name columns that share the width: each gets room as long as its longest shown name (at least 120 px). */
  share?: string[];
}

/** Names of classes, packages and methods: monospace, relative to the root package, the tooltip has the whole name. */
export const NAME_COLUMNS = new Set(['package', 'class', 'method', 'name', 'declaringClass', 'member', 'from', 'to', 'topMethod', 'descriptor']);

/** What the legend says about a column: the name and description of the model and the colour steps of its values. */
interface LegendColumn { key: string; label?: string; shortLabel?: string; description: string; colors?: ColorStep[] }

function legendOf(file: string | undefined): Map<string, LegendColumn> {
  const map = new Map<string, LegendColumn>();
  if (!file) {
    return map;
  }
  try {
    const legend = loadFile('legend') as unknown as { files: { file: string; columns: LegendColumn[] }[] };
    for (const c of legend.files.find((f) => f.file === file)?.columns ?? []) {
      map.set(c.key, c);
    }
  } catch {
    // no legend loaded: the headers have no description
  }
  return map;
}

/** The classes and packages behind the names of these columns lie in the root package; a method or descriptor does not. */
const PACKAGE_NAMES = new Set(['package', 'class', 'declaringClass', 'member', 'from', 'to', 'name']);

/** The text colour of a value from the colour steps of its metric; none for a low value. Only the number is coloured. */
function colorOf(value: unknown, steps: ColorStep[] | undefined): string | undefined {
  if (typeof value !== 'number' || !steps) {
    return undefined;
  }
  const color = stepColor(value, steps);
  return color === 'HIGH' ? 'lt-high' : color === 'MEDIUM' ? 'lt-medium' : undefined;
}

/** The count columns of the violations by severity, and the severity they stand for. */

function linkRenderer(page: Page, param: keyof LinkParams) {
  return (params: ICellRendererParams) => {
    if (!params.value) {
      return '';
    }
    const a = document.createElement('a');
    a.href = link(page, { [param]: String(params.value) });
    a.textContent = String(params.valueFormatted ?? params.value);
    return a;
  };
}

function countRenderer(href: (row: Row) => string) {
  return (params: ICellRendererParams) => {
    // a count is a number: none is 0, not a dash
    if (!params.value) {
      return '0';
    }
    const a = document.createElement('a');
    a.href = href(params.data as Row);
    a.textContent = String(params.value);
    return a;
  };
}

function severityRenderer(params: ICellRendererParams) {
  if (!params.value) {
    return '';
  }
  const badge = document.createElement('span');
  const level = severityLevel(String(params.value));
  badge.className = `sev lt-${level} shape-${level}`;
  badge.textContent = severityName(String(params.value));
  return badge;
}

/** One column per key, in the order of the JSON file; numbers get the number filter, the rest the text filter. */
export function columnsFor(keys: readonly string[], rows: Row[], options: ColumnOptions = {}): ColDef[] {
  const legend = legendOf(options.file);
  const root = rootPackage();
  const defs = keys
    .map((key) => {
      const sample = rows.find((r) => !isEmpty(r[key]))?.[key];
      const entry = legend.get(options.legendKeys?.[key] ?? key);
      const label = options.labels?.[key] ?? entry?.label ?? labelOf(key);
      // a narrow column shows the short name of the model, the tooltip has the full name
      const def: ColDef = { field: key, headerName: options.labels?.[key] ?? entry?.shortLabel ?? label, colId: key, hide: options.hide?.includes(key) === true };
      const description = options.describe?.[key] ?? entry?.description;
      const limits = colourLimits(entry?.colors);
      def.headerTooltip = [description ? `${label}: ${description}` : label, limits ? `Colour: ${limits}. The Legend lists the limits.` : ''].filter(Boolean).join(' ');
      def.comparator = (a, b, _nodeA, _nodeB, descending) => compareCells(a, b, descending);
      const named = NAME_COLUMNS.has(key);
      if (typeof sample === 'number') {
        def.type = 'numericColumn';
        def.filter = 'agNumberColumnFilter';
      } else if (typeof sample === 'boolean') {
        def.valueFormatter = (p) => (p.value ? 'true' : 'false');
      } else {
        def.valueFormatter = (p) => formatCell(p.value);
        if (named) {
          def.cellClass = 'mono';
          def.tooltipField = key;
          if (PACKAGE_NAMES.has(key) && root) {
            def.valueFormatter = (p) => relativeName(formatCell(p.value), root);
          }
        } else {
          const values = listedValues(key, rows);
          const hasEmpty = rows.some((r) => isEmpty(r[key]));
          if (values && (values.length > 1 || (values.length === 1 && hasEmpty))) {
            def.filter = EnumFilter;
            def.filterParams = { values, hasEmpty };
          }
        }
      }
      const shown = (r: Row) => (options.counts?.[key] ? String(r[key] ?? '–') : PACKAGE_NAMES.has(key) ? relativeName(formatCell(r[key]), root) : formatCell(r[key]));
      def.width = widthOf(label, rows.map(shown), named);
      // the number takes the colour of its level, the cell keeps its background
      const steps = entry?.colors;
      if (typeof sample === 'number' && steps) {
        def.cellClass = (p) => ['ag-right-aligned-cell', colorOf(p.value, steps) ?? ''];
      }
      if (options.regex?.includes(key)) {
        def.filter = RegexFilter;
      }
      const count = options.counts?.[key];
      if (count) {
        def.cellRenderer = countRenderer(count);
        def.cellClass ??= 'ag-right-aligned-cell';
      }
      if (key === 'severity') {
        def.cellRenderer = severityRenderer;
      }
      const target = options.links?.[key];
      if (target) {
        def.cellRenderer = linkRenderer(target.page, target.param);
      }
      return def;
    });
  const filled = fillWidth(defs, NAME_COLUMNS);
  if (!options.share) {
    return filled;
  }
  const shownName = (key: string, r: Row) => (PACKAGE_NAMES.has(key) ? relativeName(formatCell(r[key]), root) : formatCell(r[key]));
  const longest = new Map(options.share.map((key) => [key, Math.max(0, ...rows.map((r) => shownName(key, r).length))]));
  return shareWidth(filled, longest);
}
