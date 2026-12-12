<script setup lang="ts">
import type { GridApi } from 'ag-grid-community';
import DataGrid, { type ColumnGroup } from '../components/DataGrid.vue';
import Layout from '../components/Layout.vue';
import { COLUMNS } from '../data/columns';
import { guard, loadFile, loadRows } from '../data/loader';
import { columnsFor } from '../grid';
import { parseParams } from '../links';

interface Legend { groups: { violations: ColumnGroup[] } }

const loaded = guard(() => ({
  rows: loadRows('violations', 'violations'),
  groups: (loadFile('legend') as unknown as Legend).groups.violations
}));
const data = loaded.value;

const columns = data
  ? columnsFor(COLUMNS.violations.keys, data.rows, {
      file: 'violations',
      regex: ['package', 'class', 'title'],
      links: { class: { page: 'metrics', param: 'class' }, package: { page: 'metrics', param: 'pkg' } },
      hide: ['descriptor', 'declaringClass']
    })
  : [];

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
  <Layout page="violations" title="Violations" :error="loaded.error">
    <template v-if="data">
      <p class="muted">{{ data.rows.length }} violations. The package, class and title filters take a regular expression.</p>
      <DataGrid :rows="data.rows" :columns="columns" :groups="data.groups" height="520px" empty="No violations found" @ready="onReady" />
    </template>
  </Layout>
</template>
