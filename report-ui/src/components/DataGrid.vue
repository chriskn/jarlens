<script setup lang="ts">
import { AgGridVue } from 'ag-grid-vue3';
import { AllCommunityModule, ModuleRegistry, themeQuartz, type ColDef, type GridApi, type GridReadyEvent, type IRowNode, type SelectionChangedEvent } from 'ag-grid-community';
import { escapeHtml } from '../html';
import Icon from './Icon.vue';
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, shallowRef } from 'vue';

ModuleRegistry.registerModules([AllCommunityModule]);

// The theme reads the tokens of tokens.css, so light and dark follow the page.
const theme = themeQuartz.withParams({
  backgroundColor: 'var(--ag-bg)',
  browserColorScheme: 'inherit',
  foregroundColor: 'var(--text)',
  headerBackgroundColor: 'var(--ag-header-bg)',
  oddRowBackgroundColor: 'var(--ag-odd-row)',
  rowHoverColor: 'var(--ag-hover)',
  selectedRowBackgroundColor: 'var(--accent-bg)',
  accentColor: 'var(--accent)',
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

const props = withDefaults(defineProps<{ rows: object[]; columns: ColDef[]; height?: string; selectable?: boolean; list?: boolean; groups?: readonly ColumnGroup[]; pageSize?: number; empty?: string }>(), {
  height: '420px',
  pageSize: 20,
  selectable: false,
  list: false,
  groups: undefined,
  empty: 'No rows'
});
// filter-reset: the reader cleared all filters of this table (a filter set by a selection in another table is gone then too).
const emit = defineEmits<{ ready: [api: GridApi]; select: [row: object | null]; filterReset: [] }>();
const api = shallowRef<GridApi>();

// Paging as in the old report: rows per page 5, 10, 20, 50, 100 or all, first, previous, next and last page.
const PAGE_SIZES = ['5', '10', '20', '50', '100', 'all'];
const size = ref(String(props.pageSize));
// "All" grows the table to its rows; only a long table gets a fixed, scrolling height (the page's height, at least 600px).
const ALL_GROWS_UP_TO = 100;
const scrolls = computed(() => size.value === 'all' && props.rows.length > ALL_GROWS_UP_TO);
// Fit is for the fullscreen: as many rows per page as the window shows.
const fitRows = ref(10);
const rowsPerPage = computed(() => (size.value === 'all' ? Math.max(props.rows.length, 1) : size.value === 'fit' ? fitRows.value : Number(size.value)));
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

const rowHeight = 40;
const noRows = computed(() => `<span class="no-rows">${escapeHtml(props.empty)}</span>`);

// Shift+click on a second header adds it to the sort (AG Grid Community multi-sort); the Columns menu hides columns.
const defaultColDef: ColDef = { sortable: true, filter: true, resizable: true, lockPinned: true, minWidth: 60, suppressAutoSize: true, wrapHeaderText: true, autoHeaderHeight: true };
const shown = reactive<Record<string, boolean>>(Object.fromEntries(props.columns.map((c) => [String(c.colId), c.hide !== true])));

function onReady(event: GridReadyEvent) {
  api.value = event.api;
  updatePager();
  void nextTick(watchBody);
  emit('ready', event.api);
}
// One event per change of the selection, with the row that is selected now. A row-selected event comes per row, and the
// deselect of the old row can arrive after the select of the new one (after a sort it does): that would clear the choice.
function onSelectionChanged(event: SelectionChangedEvent) {
  // a selection the page made itself (selectWhere, new rows) is no choice of the reader
  if (props.selectable && event.source !== 'api' && event.source !== 'rowDataChanged') {
    emit('select', (event.api.getSelectedRows()[0] as object | undefined) ?? null);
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

// Pinned columns stay at the left when the table scrolls sideways. Dragging a column to the edge does not pin it (lockPinned),
// the Columns menu does.
const startsPinned = (c: ColDef) => c.pinned === 'left' || c.pinned === true;
const pinned = reactive<Record<string, boolean>>(Object.fromEntries(props.columns.map((c) => [String(c.colId), startsPinned(c)])));
function togglePin(key: string) {
  pinned[key] = !pinned[key];
  api.value?.applyColumnState({ state: [{ colId: key, pinned: pinned[key] ? 'left' : null }] });
}
function setAll(visible: boolean) {
  for (const c of props.columns) {
    shown[String(c.colId)] = visible;
  }
  api.value?.setColumnsVisible(props.columns.map((c) => String(c.colId)), visible);
}
// The sort is part of AG Grid's column state: a reset of the columns puts the sort back as it was.
function resetColumns() {
  const sorted = (api.value?.getColumnState() ?? []).filter((c) => c.sort).map(({ colId, sort, sortIndex }) => ({ colId, sort, sortIndex }));
  api.value?.resetColumnState();
  for (const c of props.columns) pinned[String(c.colId)] = startsPinned(c);
  if (sorted.length > 0) api.value?.applyColumnState({ state: sorted });
  for (const c of props.columns) {
    shown[String(c.colId)] = c.hide !== true;
  }
}

function resetSort() {
  api.value?.applyColumnState({ defaultState: { sort: null } });
}

function resetFilters() {
  api.value?.setFilterModel(null);
  emit('filterReset');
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

// The Columns menu closes on a click outside of it (and on Escape).
const columnsMenu = ref<HTMLDetailsElement>();
function closeMenu(event: Event) {
  const menu = columnsMenu.value;
  if (menu?.open && !(event.target instanceof Node && menu.contains(event.target))) {
    menu.open = false;
  }
}
function escapeMenu(event: KeyboardEvent) {
  if (event.key === 'Escape' && columnsMenu.value) {
    columnsMenu.value.open = false;
  }
}

// AG Grid has its horizontal scrollbar below the rows only; this one above the rows is kept in step with it.
const root = ref<HTMLElement>();
const topScroll = ref<HTMLElement>();
const topWidth = ref(0);
const topVisible = ref(false);
let syncing = false;
const viewport = () => root.value?.querySelector<HTMLElement>('.ag-grid-viewport') ?? undefined;
function measureTop() {
  const body = viewport();
  if (!body) {
    return;
  }
  topWidth.value = body.scrollWidth;
  topVisible.value = body.scrollWidth > body.clientWidth + 1;
}
function followBody() {
  const body = viewport();
  if (body && topScroll.value && !syncing) {
    syncing = true;
    topScroll.value.scrollLeft = body.scrollLeft;
    requestAnimationFrame(() => (syncing = false));
  }
}
function followTop() {
  const body = viewport();
  if (body && topScroll.value && !syncing) {
    syncing = true;
    body.scrollLeft = topScroll.value.scrollLeft;
    requestAnimationFrame(() => (syncing = false));
  }
}
let observer: ResizeObserver | undefined;
function watchBody() {
  const body = viewport();
  if (body && !observer) {
    observer = new ResizeObserver(measureTop);
    observer.observe(body);
    const content = body.querySelector('.ag-grid-scrollable-area');
    if (content) {
      observer.observe(content);
    }
    body.addEventListener('scroll', followBody, { passive: true });
  }
  measureTop();
}

onMounted(() => {
  window.addEventListener('keydown', sortKeys);
  window.addEventListener('keyup', sortKeys);
  document.addEventListener('click', closeMenu);
  document.addEventListener('keydown', escapeMenu);
});
onBeforeUnmount(() => {
  window.removeEventListener('keydown', sortKeys);
  window.removeEventListener('keyup', sortKeys);
  document.removeEventListener('click', closeMenu);
  document.removeEventListener('keydown', escapeMenu);
  observer?.disconnect();
});


// Fullscreen as in the dialogs of the tools: the table fills the window (the browser bar stays), Escape and Close end it.
const fullscreen = ref(false);
let sizeBefore = size.value;
function measureFit() {
  const el = root.value;
  if (!el || !fullscreen.value) return;
  // the grid fills what the toolbar, the pager and the top scrollbar leave; its header and its scrollbar take theirs
  const height = (selector: string) => el.querySelector<HTMLElement>(selector)?.offsetHeight ?? 0;
  const free = height('.grid') - height('.ag-header') - height('.ag-body-horizontal-scroll');
  fitRows.value = Math.max(1, Math.floor(free / rowHeight));
}
function toggleFullscreen() {
  fullscreen.value = !fullscreen.value;
  if (fullscreen.value) {
    sizeBefore = size.value;
    size.value = 'fit';
  } else if (size.value === 'fit') {
    size.value = sizeBefore;
  }
  void nextTick(() => { measureFit(); measureTop(); });
}
function escapeFullscreen(event: KeyboardEvent) {
  if (event.key === 'Escape' && fullscreen.value && !columnsMenu.value?.open) toggleFullscreen();
}
// A tool of the toolbar (DSM, Treemap, Scatter) opens a dialog of the page: the table steps back first.
function leaveFullscreen() {
  if (fullscreen.value) toggleFullscreen();
}
onMounted(() => {
  document.addEventListener('keydown', escapeFullscreen);
  window.addEventListener('resize', measureFit);
});
onBeforeUnmount(() => {
  document.removeEventListener('keydown', escapeFullscreen);
  window.removeEventListener('resize', measureFit);
});

// A list has no toolbar and no pager and takes the height its page gives it. The arrow keys move the selection, as a click does.
function moveSelection(event: KeyboardEvent) {
  const grid = api.value;
  const step = event.key === 'ArrowDown' ? 1 : event.key === 'ArrowUp' ? -1 : 0;
  if (!props.list || !props.selectable || !grid || step === 0 || event.target instanceof HTMLInputElement || event.target instanceof HTMLSelectElement) {
    return;
  }
  const current = grid.getSelectedNodes()[0]?.rowIndex ?? (step > 0 ? -1 : grid.getDisplayedRowCount());
  const next = grid.getDisplayedRowAtIndex(current + step);
  if (next) {
    event.preventDefault();
    grid.setNodesSelected({ nodes: [next], newValue: true, source: 'api' });
    grid.ensureNodeVisible(next);
    emit('select', (next.data as object | undefined) ?? null);
  }
}

/** Deselects the selected row (the selection-changed event follows). */
function clearSelection() {
  api.value?.deselectAll();
}

/**
 * Selects the row whose [field] is [value] and shows its page, or clears the selection when no row has it. It sends no
 * select event: the page that calls it knows the choice already.
 */
function selectWhere(field: string, value: string | undefined) {
  const grid = api.value;
  if (!grid) return;
  let found: IRowNode | undefined;
  if (value !== undefined) {
    grid.forEachNode((node) => {
      if (!found && String((node.data as Record<string, unknown> | undefined)?.[field]) === value) found = node;
    });
  }
  if (found) {
    grid.setNodesSelected({ nodes: [found], newValue: true, source: 'api' });
    grid.ensureNodeVisible(found);
  } else if (grid.getSelectedNodes().length > 0) {
    grid.setNodesSelected({ nodes: grid.getSelectedNodes(), newValue: false, source: 'api' });
  }
}

defineExpose({ visibleRows, filterColumn, clearSelection, selectWhere });
</script>

<template>
  <div ref="root" :class="['wrap', { fullscreen, list }]" :tabindex="list && selectable ? 0 : undefined" @keydown="moveSelection">
    <div v-if="!list" class="toolbar">
      <details ref="columnsMenu" class="columns">
        <summary><Icon name="columns" />Columns</summary>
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
            <div v-for="c in group.columns" :key="c.key" :class="['col-row', { indent: group.name }]">
              <label>
                <input v-model="shown[c.key]" type="checkbox" @change="toggle(c.key)" />
                {{ c.label }}
              </label>
              <button
                type="button"
                :class="['pin', { on: pinned[c.key] }]"
                :aria-pressed="pinned[c.key] === true"
                :title="pinned[c.key] ? 'Unpin this column' : 'Keep this column at the left when the table scrolls sideways'"
                @click="togglePin(c.key)"
              >{{ pinned[c.key] ? 'Pinned' : 'Pin' }}</button>
            </div>
          </section>
        </div>
      </details>
      <button type="button" class="btn-quiet" title="Show the default columns, order and widths. The sort stays" @click="resetColumns"><Icon name="reset" />Reset columns</button>
      <button type="button" class="btn-quiet" title="Clear the sorting" @click="resetSort"><Icon name="reset" />Reset sort</button>
      <button type="button" class="btn-quiet" title="Clear the filters of all columns" @click="resetFilters"><Icon name="reset" />Reset filter</button>
      <span class="spacer" />
      <span class="tools" @click="leaveFullscreen"><slot name="toolbar" /></span>
      <button type="button" class="btn-icon" :title="fullscreen ? 'Close the fullscreen' : 'Open the table in fullscreen'" :aria-label="fullscreen ? 'Close the fullscreen' : 'Open the table in fullscreen'" @click="toggleFullscreen"><Icon :name="fullscreen ? 'minimize' : 'maximize'" /></button>
    </div>
    <div v-if="!list" v-show="topVisible" ref="topScroll" class="top-scroll" aria-hidden="true" @scroll="followTop"><div :style="{ width: topWidth + 'px' }" /></div>
    <AgGridVue
      class="grid"
      :style="fullscreen || list ? { flex: 1, minHeight: 0 } : scrolls ? { height: `max(${height}, 600px)` } : undefined"
      :domLayout="scrolls || fullscreen || list ? 'normal' : 'autoHeight'"
      :pagination="!list"
      :paginationPageSize="rowsPerPage"
      :paginationPageSizeSelector="false"
      :suppressPaginationPanel="true"
      :theme="theme"
      :enableFilterHandlers="true"
      :rowData="rows"
      :columnDefs="columns"
      :defaultColDef="defaultColDef"
      :rowSelection="selectable ? { mode: 'singleRow', checkboxes: false, enableClickSelection: true } : undefined"
      :rowHeight="rowHeight"
      :headerHeight="rowHeight"
      :overlayNoRowsTemplate="noRows"
      :enableBrowserTooltips="true"
      :suppressCellFocus="true"
      :enableCellTextSelection="true"
      :ensureDomOrder="true"
      @grid-ready="onReady"
      @selection-changed="onSelectionChanged"
      @pagination-changed="updatePager"
      @column-resized="measureTop"
      @column-visible="measureTop"
      @displayed-columns-changed="measureTop"
      @first-data-rendered="watchBody"
    />
    <div v-if="!list" class="pager">
      <label class="size">
        Rows per page:
        <select v-model="size" aria-label="Rows per page">
          <option v-if="fullscreen" value="fit" title="As many rows as the window shows">{{ fitRows }}</option>
          <option v-for="n in PAGE_SIZES" :key="n" :value="n">{{ n === 'all' ? 'All' : n }}</option>
        </select>
      </label>
      <span class="muted range">{{ pager.first }}-{{ pager.last }} of {{ pager.total }}</span>
      <span class="spacer" />
      <nav class="pages" aria-label="Pages of the table">
        <button type="button" class="btn-icon" title="First page" aria-label="First page" :disabled="pager.page <= 1" @click="api?.paginationGoToFirstPage()"><Icon name="first" /></button>
        <button type="button" class="btn-icon" title="Previous page" aria-label="Previous page" :disabled="pager.page <= 1" @click="api?.paginationGoToPreviousPage()"><Icon name="prev" /></button>
        <span class="page-info">Page {{ pager.page }} of {{ pager.pages }}</span>
        <button type="button" class="btn-icon" title="Next page" aria-label="Next page" :disabled="pager.page >= pager.pages" @click="api?.paginationGoToNextPage()"><Icon name="next" /></button>
        <button type="button" class="btn-icon" title="Last page" aria-label="Last page" :disabled="pager.page >= pager.pages" @click="api?.paginationGoToLastPage()"><Icon name="last" /></button>
      </nav>
    </div>
  </div>
</template>

<style scoped>
.wrap { width: 100%; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius); margin-bottom: var(--space-2); }
.grid { width: 100%; }
.tools { display: contents; }
.wrap.list { height: 100%; display: flex; flex-direction: column; margin-bottom: 0; overflow: hidden; }
.wrap.list:focus-visible { outline: 2px solid var(--accent); outline-offset: -2px; }
.wrap.fullscreen { overflow: hidden; position: fixed; inset: 0; z-index: 100; display: flex; flex-direction: column; margin: 0; border: 0; border-radius: 0; }
.top-scroll { overflow-x: auto; overflow-y: hidden; height: 14px; border-bottom: 1px solid var(--border); background: var(--bg-subtle); }
.top-scroll > div { height: 1px; }
.toolbar { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-2); padding: var(--space-2) var(--space-3); background: var(--bg-bar); border-bottom: 1px solid var(--border); border-radius: var(--radius) var(--radius) 0 0; }
.spacer { flex: 1; }
.pager { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-3); padding: var(--space-2) var(--space-3); background: var(--bg-bar); border-top: 1px solid var(--border); border-radius: 0 0 var(--radius) var(--radius); }
.size { display: inline-flex; align-items: center; gap: var(--space-2); }
.pages { display: flex; align-items: center; gap: var(--space-2); }
.pages button:disabled { opacity: 0.4; cursor: default; }
.page-info { min-width: 12ch; text-align: center; font-variant-numeric: tabular-nums; }
.range { font-variant-numeric: tabular-nums; }
.columns { position: relative; }
.columns summary { cursor: pointer; display: inline-flex; align-items: center; height: 28px; border: 1px solid var(--border-strong); border-radius: var(--radius); padding: 0 var(--space-3); background: var(--surface); list-style: none; transition: background-color 120ms, border-color 120ms, color 120ms; }
.columns summary:hover { background: var(--accent-bg); border-color: var(--accent-border); color: var(--accent); }
.columns summary::-webkit-details-marker { display: none; }
.menu { position: absolute; z-index: 20; top: 100%; left: 0; margin-top: var(--space-1); max-height: 420px; overflow: auto; min-width: 220px; background: var(--surface); border: 1px solid var(--border-strong); border-radius: var(--radius); padding: var(--space-2); box-shadow: 0 4px 12px rgb(0 0 0 / 0.18); }
.menu label { display: block; white-space: nowrap; cursor: pointer; padding: 1px 0; }
.group { padding: var(--space-2) 0; }
.group + .group { border-top: 1px solid var(--border-strong); }
.group-name { font-weight: 600; background: var(--bg-head); margin: 0 calc(var(--space-2) * -1) var(--space-1); padding: 2px var(--space-2) !important; }
.indent { padding-left: var(--space-3); }
.col-row { display: flex; align-items: center; justify-content: space-between; gap: var(--space-3); }
.pin { height: 20px; padding: 0 var(--space-2); font-size: var(--fs-1); border: 1px solid var(--border-strong); border-radius: var(--radius); background: var(--surface); color: var(--text-muted); cursor: pointer; }
.pin:hover { background: var(--accent-bg); border-color: var(--accent-border); color: var(--accent); }
.pin.on { background: var(--accent-bg); color: var(--accent); border-color: var(--accent); }
.menu-actions { display: flex; gap: var(--space-2); margin-bottom: var(--space-2); }
</style>
