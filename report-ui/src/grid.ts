import type { ColDef, ICellRendererParams } from 'ag-grid-community';
import RegexFilter from './components/RegexFilter.vue';
import { labelOf } from './labels';
import { shorten } from './names';
import { link, type LinkParams, type Page } from './links';
import { loadFile, type Row } from './data/loader';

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
}

/** Names of classes, packages and methods: monospace, and a long one is shortened in the middle (the end tells most). */
const NAME_COLUMNS = new Set(['package', 'class', 'method', 'name', 'declaringClass', 'member', 'from', 'to', 'topMethod', 'descriptor']);
function descriptionsOf(file: string | undefined): Map<string, string> {
  const map = new Map<string, string>();
  if (!file) {
    return map;
  }
  try {
    const legend = loadFile('legend') as unknown as { files: { file: string; columns: { key: string; description: string }[] }[] };
    for (const c of legend.files.find((f) => f.file === file)?.columns ?? []) {
      map.set(c.key, c.description);
    }
  } catch {
    // no legend loaded: the headers have no description
  }
  return map;
}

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

function namedObject(v: object): string {
  const o = v as { name?: string; from?: string; to?: string };
  return o.name ?? (o.from !== undefined ? `${o.from} -> ${o.to}` : JSON.stringify(v));
}

function countRenderer(href: (row: Row) => string) {
  return (params: ICellRendererParams) => {
    if (!params.value) {
      return '–';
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
  badge.className = `chip sev-${String(params.value)}`;
  badge.textContent = String(params.value);
  return badge;
}

function formatCell(value: unknown): string {
  if (Array.isArray(value)) {
    return value.map((v) => (typeof v === 'object' && v !== null ? (namedObject(v)) : String(v))).join('; ');
  }
  return value == null ? '' : String(value);
}

/** One column per key, in the order of the JSON file; numbers get the number filter, the rest the text filter. */
export function columnsFor(keys: readonly string[], rows: Row[], options: ColumnOptions = {}): ColDef[] {
  const descriptions = descriptionsOf(options.file);
  return keys
    .map((key) => {
      const sample = rows.find((r) => r[key] !== null && r[key] !== undefined)?.[key];
      const def: ColDef = { field: key, headerName: labelOf(key), colId: key, hide: options.hide?.includes(key) === true };
      const description = descriptions.get(key);
      def.headerTooltip = description ? `${key}: ${description}` : key;
      if (typeof sample === 'number') {
        def.type = 'numericColumn';
        def.filter = 'agNumberColumnFilter';
      } else if (typeof sample === 'boolean') {
        def.valueFormatter = (p) => (p.value ? 'true' : 'false');
      } else {
        def.valueFormatter = (p) => formatCell(p.value);
        if (NAME_COLUMNS.has(key)) {
          def.cellClass = 'mono';
          def.tooltipField = key;
          def.valueFormatter = (p) => shorten(formatCell(p.value));
        }
      }
      if (options.regex?.includes(key)) {
        def.filter = RegexFilter;
      }
      const count = options.counts?.[key];
      if (count) {
        def.cellRenderer = countRenderer(count);
        def.cellClass = 'num-link';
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
}
