<script setup lang="ts">
import type { GridApi } from 'ag-grid-community';
import DataGrid, { type ColumnGroup } from '../components/DataGrid.vue';
import Layout from '../components/Layout.vue';
import { columnKeys, guard, loadFile, loadRows } from '../data/loader';
import { columnsFor } from '../grid';
import { parseParams } from '../links';
import { severityLevel } from '../levels';

interface Legend { groups: { violations: ColumnGroup[] } }

const loaded = guard(() => ({
  rows: loadRows('violations', 'violations'),
  keys: columnKeys('violations'),
  groups: (loadFile('legend') as unknown as Legend).groups.violations
}));
const data = loaded.value;

// The columns a reader needs first, in this order; the others are in the Columns menu.
const FIRST = ['package', 'class', 'method', 'severity', 'category', 'id', 'metric', 'value', 'threshold', 'unit', 'suppressed', 'cycle'];
const columns = data
  ? columnsFor([...FIRST, ...data.keys.filter((k) => !FIRST.includes(k))], data.rows, {
      file: 'violations',
      regex: ['package', 'class', 'title'],
      links: { class: { page: 'metrics', param: 'class' }, package: { page: 'metrics', param: 'pkg' } },
      hide: data.keys.filter((k) => !FIRST.includes(k))
    })
  : [];
// most severe first; the number of a violation takes the colour of its severity, the cell keeps its background (a low one stays plain)
for (const column of columns) {
  if (column.colId === 'severity') {
    column.sort = 'asc';
  }
  if (column.colId === 'value') {
    column.cellClass = (p) => {
      const level = severityLevel(String((p.data as { severity?: string } | undefined)?.severity ?? ''));
      return level === 'low' ? 'ag-right-aligned-cell' : ['ag-right-aligned-cell', `lt-${level}`];
    };
  }
}

const HELP = [
  'Every row is one finding: a metric of a package, class or method is outside its acceptable range. The severity says how far, by the steps of the thresholds. The table starts with the most severe.',
  'Package, Class and Method say where it is. Metric, Value, Threshold and Unit say what: the value measured and the limit it breaks. Id names the violation, Cycle names the tangle of a circular dependency.',
  'A suppressed violation is expected for the kind of class (a data class is no God class). It stays in the list, with the reason in Suppressed, but is not counted in the scores or in the violation counts of the tables.',
  'Severity, Category, Type and the other columns with few values filter from a list. Package, Class and Title take a regular expression. A link from another page opens this table already filtered.'
];

function onReady(grid: GridApi) {
  const params = parseParams(window.location.search);
  const model: Record<string, unknown> = {};
  // links from other pages mean this very package, class or method: anchored and escaped, not a loose pattern
  const exact = (value: string) => ({ text: `^${value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}$` });
  if (params.pkg) model.package = exact(params.pkg);
  if (params.class) model.class = exact(params.class);
  if (params.method) model.method = { filterType: 'text', type: 'equals', filter: params.method };
  if (params.type) model.type = { filterType: 'text', type: 'equals', filter: params.type };
  if (params.severity) model.severity = { filterType: 'text', type: 'equals', filter: params.severity };
  if (Object.keys(model).length > 0) {
    grid.setFilterModel(model);
  }
}
</script>

<template>
  <Layout page="violations" wide title="Violations" :error="loaded.error" :help="HELP">
    <template v-if="data">
      <p class="muted">{{ data.rows.length }} violations.</p>
      <DataGrid :rows="data.rows" :columns="columns" :groups="data.groups" height="520px" empty="No violations found" @ready="onReady" />
    </template>
  </Layout>
</template>
