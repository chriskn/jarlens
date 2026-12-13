<script setup lang="ts">
import { SORT_HELP, type HelpBlock } from '../help';
import type { GridApi } from 'ag-grid-community';
import { computed, ref } from 'vue';
import DataGrid, { type ColumnGroup } from '../components/DataGrid.vue';
import Layout from '../components/Layout.vue';
import { columnKeys, guard, loadFile, loadRows } from '../data/loader';
import { isEmpty } from '../cells';
import { columnsFor } from '../grid';
import { SEVERITIES, severityLevel, severityName } from '../levels';
import { parseParams } from '../links';
import { COLUMN_ORDER, LEVEL_LABEL, TYPE_LABEL, pickView, tabs, typeChips, viewRows, type ViolationLevel, type ViolationRow } from '../violationsModel';

interface Legend { groups: { violations: ColumnGroup[] } }

const loaded = guard(() => ({
  rows: loadRows('violations', 'violations') as ViolationRow[],
  keys: columnKeys('violations'),
  groups: (loadFile('legend') as unknown as Legend).groups.violations
}));
const data = loaded.value;

const params = parseParams(window.location.search);
const start = data ? pickView(data.rows, params) : { level: 'packages' as ViolationLevel, type: undefined };
const level = ref<ViolationLevel>(start.level);
const type = ref<string | undefined>(start.type);
// the places a link named filter the table it opens, not the tabs the reader opens later
const linkView = { level: start.level, type: start.type };

const tabList = computed(() => (data ? tabs(data.rows) : []));
const chips = computed(() => (data ? typeChips(data.rows, level.value) : []));
const rows = computed(() => (data ? viewRows(data.rows, level.value, type.value) : []));

function openLevel(next: ViolationLevel) {
  level.value = next;
  type.value = undefined;
}

// Each tab starts with its own columns, in the order of COLUMN_ORDER and only those the rows have a value for; the others are in the Columns menu.
const columns = computed(() => {
  if (!data) {
    return [];
  }
  const first = COLUMN_ORDER[level.value].filter((k) => data.keys.includes(k) && rows.value.some((r) => !isEmpty(r[k])));
  const rest = data.keys.filter((k) => !first.includes(k));
  const defs = columnsFor([...first, ...rest], rows.value, {
    file: 'violations',
    regex: ['package', 'class', 'title'],
    links: { class: { page: 'metrics', param: 'class' }, package: { page: 'metrics', param: 'pkg' } },
    hide: rest
  });
  // most severe first; the number of a violation takes the colour of its severity, the cell keeps its background (a low one stays plain)
  for (const column of defs) {
    if (column.colId === 'severity') {
      column.sort = 'asc';
    }
    if (column.colId === 'value') {
      column.cellClass = (p) => {
        const sev = severityLevel(String((p.data as { severity?: string } | undefined)?.severity ?? ''));
        return sev === 'low' ? 'ag-right-aligned-cell' : ['ag-right-aligned-cell', `lt-${sev}`];
      };
    }
  }
  return defs;
});

const HELP: HelpBlock[] = [
  {
    heading: 'What a row is',
    text: 'Every row is one violation: a metric of a package, class or method is outside its acceptable range. The severity says how far, by the steps of the thresholds, and each table starts with the most severe.'
  },
  {
    heading: 'Tabs and chips',
    text: 'The tabs split the violations by the place: packages, classes and methods. Under a tab the chips narrow the table to one type of violation, and the bar in a tab shows its violations by severity.'
  },
  {
    heading: 'Columns',
    text: 'Metric, Value, Threshold and Unit say what was measured and the limit it breaks. Tangle Hubs names the members of a tangle that sit in most of its cycles.'
  },
  {
    heading: 'Suppressed violations',
    text: 'A suppressed violation is expected for the kind of class, as a data class is no God class. It stays in the list with the reason in Suppressed, but it is not counted in the scores or in the violation counts of the tables.'
  },
  {
    heading: 'Filters',
    text: 'Severity, Category and the other columns with few values filter from a list. Package, Class and Title take a regular expression. A link from another page opens the tab that has its violations, already filtered.'
  },
  SORT_HELP
];

function onReady(grid: GridApi) {
  if (level.value !== linkView.level || type.value !== linkView.type) {
    return;
  }
  const model: Record<string, unknown> = {};
  // links from other pages mean this very package, class or method: anchored and escaped, not a loose pattern
  const exact = (value: string) => ({ text: `^${value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}$` });
  if (params.pkg) model.package = exact(params.pkg);
  if (params.class) model.class = exact(params.class);
  if (params.method) model.method = { filterType: 'text', type: 'equals', filter: params.method };
  if (params.severity) model.severity = { filterType: 'text', type: 'equals', filter: params.severity };
  if (Object.keys(model).length > 0) {
    grid.setFilterModel(model);
  }
}
</script>

<template>
  <Layout page="violations" wide title="Violations" :error="loaded.error" :help="HELP">
    <template v-if="data">
      <div class="tabs" role="tablist">
        <button v-for="t in tabList" :key="t.level" type="button" role="tab" class="tab" :class="{ on: t.level === level }" :aria-selected="t.level === level" @click="openLevel(t.level)">
          <span><span class="name">{{ LEVEL_LABEL[t.level] }}</span> <span class="count">{{ t.count }}</span></span>
          <span v-if="t.count > 0" class="bar" aria-hidden="true">
            <span v-for="s in SEVERITIES" :key="s" :style="{ flexGrow: t.severities[s], background: `var(--level-${severityLevel(s)})` }" :title="`${severityName(s)}: ${t.severities[s]}`" />
          </span>
        </button>
      </div>
      <div v-if="chips.length > 0" class="chips">
        <button v-for="c in chips" :key="c.type ?? 'all'" type="button" class="type" :class="{ on: c.type === type }" @click="type = c.type">
          {{ c.type ? (TYPE_LABEL[c.type] ?? c.type) : 'All' }} <span class="count">{{ c.count }}</span>
        </button>
      </div>
      <DataGrid :key="`${level}/${type ?? ''}`" :rows="rows" :columns="columns" :groups="data.groups" height="520px" empty="No violations found" @ready="onReady" />
    </template>
  </Layout>
</template>

<style scoped>
.bar { display: flex; min-width: 100px; height: 4px; border-radius: 2px; overflow: hidden; background: var(--data-track); }
.bar > span { flex-basis: 0; min-width: 0; }
.chips { display: flex; flex-wrap: wrap; gap: var(--space-2); margin-bottom: var(--space-3); }
</style>
