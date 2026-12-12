<script setup lang="ts">
import { AgGridVue } from 'ag-grid-vue3';
import { AllCommunityModule, ModuleRegistry, themeQuartz, type ColDef, type GridApi, type GridReadyEvent, type RowSelectedEvent } from 'ag-grid-community';
import { computed, onBeforeUnmount, onMounted, reactive, ref, shallowRef } from 'vue';
import { density, ROW_HEIGHT, toggleDensity } from '../density';

ModuleRegistry.registerModules([AllCommunityModule]);

// The theme reads the tokens of tokens.css, so light and dark follow the page.
const theme = themeQuartz.withParams({
  backgroundColor: 'var(--ag-bg)',
  browserColorScheme: 'inherit',
  foregroundColor: 'var(--text)',
  headerBackgroundColor: 'var(--ag-header-bg)',
  oddRowBackgroundColor: 'var(--ag-odd-row)',
  rowHoverColor: 'var(--ag-hover)',
  borderColor: 'var(--border)',
  headerFontSize: 12,
  headerFontWeight: 600,
  headerTextColor: 'var(--text-muted)',
  borderRadius: 4,
  wrapperBorder: false,
  wrapperBorderRadius: 0,
  spacing: 6,
  fontFamily: 'var(--font)',
  fontSize: 14
});

/** A named group of column keys, such as the metric category Size. */
export type ColumnGroup = [name: string, keys: readonly string[]];

const props = withDefaults(defineProps<{ rows: object[]; columns: ColDef[]; height?: string; selectable?: boolean; groups?: readonly ColumnGroup[]; pageSize?: number; empty?: string }>(), {
  height: '420px',
  pageSize: 10,
  selectable: false,
  groups: undefined,
  empty: 'No rows'
});
const emit = defineEmits<{ ready: [api: GridApi]; select: [row: object | null] }>();
const api = shallowRef<GridApi>();

// Paging as in the old report: rows per page 5, 10, 20, 50, 100 or all, first, previous, next and last page.
const PAGE_SIZES = ['5', '10', '20', '50', '100', 'all'];
const size = ref(String(props.pageSize));
// "All" grows the table to its rows; only a long table gets a fixed, scrolling height (the page's height, at least 600px).
const ALL_GROWS_UP_TO = 100;
const scrolls = computed(() => size.value === 'all' && props.rows.length > ALL_GROWS_UP_TO);
const rowsPerPage = computed(() => (size.value === 'all' ? Math.max(props.rows.length, 1) : Number(size.value)));
const pager = reactive({ page: 1, pages: 1, first: 0, last: 0, total: 0 });
function updatePager() {
  const grid = api.value;
  if (!grid) return;
  const total = grid.paginationGetRowCount();
  const perPage = grid.paginationGetPageSize();
  pager.page = grid.paginationGetCurrentPage() + 1;
  pager.pages = Math.max(1, grid.paginationGetTotalPages());
  pager.total = total;
  pager.first = total === 0 ? 0 : (pager.page - 1) * perPage + 1;
  pager.last = Math.min(total, pager.page * perPage);
}

const rowHeight = computed(() => ROW_HEIGHT[density.value]);
const noRows = computed(() => `<span class="no-rows">${props.empty}</span>`);

// Shift+click on a second header adds it to the sort (AG Grid Community multi-sort); the Columns menu hides columns.
const defaultColDef: ColDef = { sortable: true, filter: true, resizable: true, minWidth: 90 };
const shown = reactive<Record<string, boolean>>(Object.fromEntries(props.columns.map((c) => [String(c.colId), c.hide !== true])));

function onReady(event: GridReadyEvent) {
  api.value = event.api;
  updatePager();
  emit('ready', event.api);
}
function onSelected(event: RowSelectedEvent) {
  if (props.selectable) {
    emit('select', event.node.isSelected() ? (event.data as object) : null);
  }
}
// Columns in a group of their own; those the groups do not name collect under Other.
const menuGroups = computed(() => {
  const labels = new Map(props.columns.map((c) => [String(c.colId), String(c.headerName ?? c.colId)]));
  if (!props.groups) {
    return [{ name: '', columns: [...labels].map(([key, label]) => ({ key, label })) }];
  }
  const named = new Set(props.groups.flatMap(([, keys]) => keys));
  const rest = [...labels.keys()].filter((key) => !named.has(key));
  const all = rest.length > 0 ? [...props.groups, ['Other', rest] as ColumnGroup] : props.groups;
  return all
    .map(([name, keys]) => ({ name, columns: keys.filter((k) => labels.has(k)).map((key) => ({ key, label: labels.get(key)! })) }))
    .filter((g) => g.columns.length > 0);
});
const allShown = (keys: string[]) => keys.every((k) => shown[k]);
const someShown = (keys: string[]) => keys.some((k) => shown[k]) && !allShown(keys);
function toggleGroup(keys: string[], visible: boolean) {
  for (const key of keys) shown[key] = visible;
  api.value?.setColumnsVisible(keys, visible);
}

function toggle(key: string) {
  api.value?.setColumnsVisible([key], shown[key]);
}
function setAll(visible: boolean) {
  for (const c of props.columns) {
    shown[String(c.colId)] = visible;
  }
  api.value?.setColumnsVisible(props.columns.map((c) => String(c.colId)), visible);
}
function reset() {
  api.value?.resetColumnState();
  api.value?.setFilterModel(null);
  for (const c of props.columns) {
    shown[String(c.colId)] = c.hide !== true;
  }
}

/** The rows that pass the filter, in the displayed order (what the buttons above a table work on). */
function visibleRows(): object[] {
  const rows: object[] = [];
  api.value?.forEachNodeAfterFilterAndSort((node) => {
    if (node.data) rows.push(node.data as object);
  });
  return rows;
}

/** Filters a column to one value through its own column filter (what clicking a package does to the class table). */
function filterColumn(colId: string, value: string | null) {
  const grid = api.value;
  if (!grid) {
    return;
  }
  grid.setColumnFilterModel(colId, value === null ? null : { filterType: 'text', type: 'equals', filter: value });
  grid.onFilterChanged();
}

// AG Grid adds a column to the sort with one modifier key only; both Shift and Ctrl (Cmd) should do it.
let ctrlSort = false;
function sortKeys(event: KeyboardEvent) {
  const ctrl = event.ctrlKey || event.metaKey;
  if (ctrl !== ctrlSort) {
    ctrlSort = ctrl;
    api.value?.setGridOption('multiSortKey', ctrl ? 'ctrl' : undefined);
  }
}
onMounted(() => {
  window.addEventListener('keydown', sortKeys);
  window.addEventListener('keyup', sortKeys);
});
onBeforeUnmount(() => {
  window.removeEventListener('keydown', sortKeys);
  window.removeEventListener('keyup', sortKeys);
});

defineExpose({ visibleRows, filterColumn });
</script>

<template>
  <div class="wrap">
    <div class="toolbar">
      <details class="columns">
        <summary>Columns</summary>
        <div class="menu">
          <div class="menu-actions">
            <button type="button" @click="setAll(true)">All</button>
            <button type="button" @click="setAll(false)">None</button>
          </div>
          <section v-for="group in menuGroups" :key="group.name" class="group">
            <label v-if="group.name" class="group-name">
              <input
                type="checkbox"
                :checked="allShown(group.columns.map((c) => c.key))"
                :indeterminate="someShown(group.columns.map((c) => c.key))"
                @change="toggleGroup(group.columns.map((c) => c.key), ($event.target as HTMLInputElement).checked)"
              />
              {{ group.name }}
            </label>
            <label v-for="c in group.columns" :key="c.key" :class="{ indent: group.name }">
              <input v-model="shown[c.key]" type="checkbox" @change="toggle(c.key)" />
              {{ c.label }}
            </label>
          </section>
        </div>
      </details>
      <button type="button" title="Show the default columns, clear sorting and filters" @click="reset">Reset</button>
      <button type="button" title="Row height of all tables" @click="toggleDensity">{{ density === 'compact' ? 'Comfortable rows' : 'Compact rows' }}</button>
      <span class="muted hint">Sort: click a header; Shift+click or Ctrl+click adds a column to the sort.</span>
      <span class="spacer" />
      <slot name="toolbar" />
    </div>
    <AgGridVue
      class="grid"
      :style="scrolls ? { height: `max(${height}, 600px)` } : undefined"
      :domLayout="scrolls ? 'normal' : 'autoHeight'"
      :pagination="true"
      :paginationPageSize="rowsPerPage"
      :paginationPageSizeSelector="false"
      :suppressPaginationPanel="true"
      :theme="theme"
      :rowData="rows"
      :columnDefs="columns"
      :defaultColDef="defaultColDef"
      :rowSelection="selectable ? { mode: 'singleRow', checkboxes: false, enableClickSelection: true } : undefined"
      :rowHeight="rowHeight"
      :headerHeight="rowHeight"
      :overlayNoRowsTemplate="noRows"
      :enableBrowserTooltips="true"
      :suppressCellFocus="true"
      @grid-ready="onReady"
      @row-selected="onSelected"
      @pagination-changed="updatePager"
    />
    <div class="pager">
      <label class="size">
        Rows per page:
        <select v-model="size" aria-label="Rows per page">
          <option v-for="n in PAGE_SIZES" :key="n" :value="n">{{ n === 'all' ? 'All' : n }}</option>
        </select>
      </label>
      <span class="muted range">{{ pager.first }}-{{ pager.last }} of {{ pager.total }}</span>
      <span class="spacer" />
      <nav class="pages" aria-label="Pages of the table">
        <button type="button" title="First page" :disabled="pager.page <= 1" @click="api?.paginationGoToFirstPage()">&laquo;</button>
        <button type="button" title="Previous page" :disabled="pager.page <= 1" @click="api?.paginationGoToPreviousPage()">&lsaquo;</button>
        <span class="page-info">Page {{ pager.page }} of {{ pager.pages }}</span>
        <button type="button" title="Next page" :disabled="pager.page >= pager.pages" @click="api?.paginationGoToNextPage()">&rsaquo;</button>
        <button type="button" title="Last page" :disabled="pager.page >= pager.pages" @click="api?.paginationGoToLastPage()">&raquo;</button>
      </nav>
    </div>
  </div>
</template>

<style scoped>
.wrap { width: 100%; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius); margin-bottom: var(--space-2); }
.grid { width: 100%; }
.toolbar { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-2); padding: var(--space-2) var(--space-3); background: var(--bg-subtle); border-bottom: 1px solid var(--border); border-radius: var(--radius) var(--radius) 0 0; }
.spacer { flex: 1; }
.pager { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-3); padding: var(--space-2) var(--space-3); background: var(--bg-subtle); border-top: 1px solid var(--border); border-radius: 0 0 var(--radius) var(--radius); }
.size { display: inline-flex; align-items: center; gap: var(--space-2); }
.pages { display: flex; align-items: center; gap: var(--space-2); }
.pages button:disabled { opacity: 0.4; cursor: default; }
.hint { font-size: var(--fs-1); }
.page-info { min-width: 12ch; text-align: center; font-variant-numeric: tabular-nums; }
.range { font-variant-numeric: tabular-nums; }
.columns { position: relative; }
.columns summary { cursor: pointer; display: inline-flex; align-items: center; height: 28px; border: 1px solid var(--border-strong); border-radius: var(--radius); padding: 0 var(--space-3); background: var(--surface); list-style: none; }
.columns summary:hover { background: var(--bg-subtle); }
.columns summary::-webkit-details-marker { display: none; }
.menu { position: absolute; z-index: 20; top: 100%; left: 0; margin-top: var(--space-1); max-height: 420px; overflow: auto; min-width: 220px; background: var(--surface); border: 1px solid var(--border-strong); border-radius: var(--radius); padding: var(--space-2); }
.menu label { display: block; white-space: nowrap; cursor: pointer; padding: 1px 0; }
.group + .group { margin-top: var(--space-2); }
.group-name { font-weight: 600; }
.indent { padding-left: var(--space-3); }
.menu-actions { display: flex; gap: var(--space-2); margin-bottom: var(--space-2); }
</style>
