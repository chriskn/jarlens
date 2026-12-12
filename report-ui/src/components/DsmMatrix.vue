<script setup lang="ts">
import { computed, ref } from 'vue';
import type { Row } from '../data/loader';
import { aggregate, buildTree, dependenciesOfCell, siblingDependencies, visibleRows, type ClassDep, type TreeFilter } from '../dsmTree';
import { link } from '../links';
import EChart from './EChart.vue';

const props = defineProps<{ nodes: Row[]; packageDependencies: Row[]; classDependencies: Row[]; filter?: TreeFilter }>();

const MAX_ROWS = 400;
const css = (name: string) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();

const tree = computed(() => buildTree(props.nodes, props.filter));
const deps = computed<ClassDep[]>(() => props.classDependencies.map((d) => ({ from: String(d.from), to: String(d.to), cyclic: d.cyclic === true })));
const siblings = computed(() => siblingDependencies(tree.value, deps.value));

// A package is in a tangle if a package dependency says so, a class if a class dependency does.
const componentOfId = computed(() => {
  const map = new Map<string, string>();
  for (const d of props.packageDependencies) {
    if (d.component) {
      map.set(String(d.from), String(d.component));
      map.set(String(d.to), String(d.component));
    }
  }
  for (const d of props.classDependencies) {
    if (d.component) {
      map.set(String(d.from), String(d.component));
      map.set(String(d.to), String(d.component));
    }
  }
  return map;
});
const componentOf = (id: string) => componentOfId.value.get(id) ?? '';

// With one root, start one level down; otherwise start with the roots.
const expanded = ref<Set<string>>(new Set(tree.value.roots.length === 1 ? tree.value.roots : []));
const rows = computed(() => visibleRows(tree.value, expanded.value, siblings.value, componentOf));
const tooMany = computed(() => rows.value.length > MAX_ROWS);
const shownRows = computed(() => rows.value.slice(0, MAX_ROWS));
const cells = computed(() => aggregate(tree.value, shownRows.value, deps.value, componentOf).filter((c) => c.row < MAX_ROWS && c.col < MAX_ROWS));

const isExpandable = (id: string) => (tree.value.nodes.get(id)?.children.length ?? 0) > 0;
function toggle(id: string) {
  const next = new Set(expanded.value);
  if (next.has(id)) next.delete(id);
  else next.add(id);
  expanded.value = next;
}
function collapseAll() {
  expanded.value = new Set();
}
function expandLevel() {
  const next = new Set(expanded.value);
  for (const id of rows.value) if (isExpandable(id)) next.add(id);
  expanded.value = next;
}
function expandAll() {
  expanded.value = new Set([...tree.value.nodes.values()].filter((n) => n.children.length > 0).map((n) => n.id));
}

function ancestors(id: string): string[] {
  const chain: string[] = [];
  for (let n = tree.value.nodes.get(id); n; n = n.parent ? tree.value.nodes.get(n.parent) : undefined) chain.unshift(n.id);
  return chain;
}

// The outline: every row with the expanded packages above it, indented by depth. The rows are in hierarchy order,
// so the first row under a package brings the package, and a +/- stands in front of a node that has children.
const outline = computed(() => {
  const out: { id: string; depth: number; expandable: boolean; open: boolean; size: number; level: string }[] = [];
  const emitted = new Set<string>();
  for (const row of rows.value) {
    ancestors(row).forEach((id, depth) => {
      if (emitted.has(id)) return;
      emitted.add(id);
      const node = tree.value.nodes.get(id)!;
      out.push({ id, depth, expandable: node.children.length > 0, open: expanded.value.has(id) && node.children.length > 0, size: node.size, level: node.level });
    });
  }
  return out;
});

const prefix = computed(() => {
  const names = shownRows.value;
  if (names.length < 2) return '';
  let p = names[0];
  for (const n of names) while (!n.startsWith(p)) p = p.slice(0, -1);
  return p.slice(0, p.lastIndexOf('.') + 1);
});
const labels = computed(() => shownRows.value.map((id) => `${tree.value.nodes.get(id)?.level === 'package' ? '▸ ' : ''}${id.slice(prefix.value.length) || id}`));

const maxCount = computed(() => Math.max(...cells.value.map((c) => c.count), 1));
const option = computed(() => {
  const names = shownRows.value;
  const showLabels = names.length <= 60;
  return {
    animation: false,
    tooltip: {
      formatter: (p: { data: { value: number[] } }) => `${names[p.data.value[1]]}<br/>depends on<br/>${names[p.data.value[0]]}<br/><b>${p.data.value[2]}</b> class ${p.data.value[2] === 1 ? 'dependency' : 'dependencies'}`
    },
    grid: { left: 10, right: 20, top: 10, bottom: 10, containLabel: true },
    xAxis: { type: 'category', data: labels.value, position: 'top', splitLine: { show: true }, axisLabel: { color: css('--text-muted'), rotate: 60, interval: 0, show: showLabels } },
    yAxis: { type: 'category', data: labels.value, inverse: true, splitLine: { show: true }, axisLabel: { color: css('--text-muted'), interval: 0, show: showLabels } },
    series: [{
      type: 'heatmap',
      data: cells.value.map((c) => ({
        value: [c.col, c.row, c.count],
        itemStyle: { color: c.cyclic ? css('--level-critical') : css('--accent'), opacity: 0.35 + (0.65 * c.count) / maxCount.value }
      })),
      emphasis: { itemStyle: { borderColor: css('--text'), borderWidth: 1 } }
    }]
  };
});

const selected = ref<{ row: number; col: number } | undefined>();
function onPoint(data: unknown) {
  const value = (data as { value?: number[] } | undefined)?.value;
  if (value) selected.value = { col: value[0], row: value[1] };
}
const behind = computed(() => {
  if (!selected.value) return [];
  return dependenciesOfCell(tree.value, shownRows.value, deps.value, selected.value.row, selected.value.col);
});
const typeOf = (d: ClassDep) => props.classDependencies.find((x) => x.from === d.from && x.to === d.to)?.type ?? '';
</script>

<template>
  <div class="dsm">
    <div class="bar">
      <button type="button" :disabled="expanded.size === 0" @click="collapseAll">Collapse all</button>
      <button type="button" @click="expandLevel">Expand one level</button>
      <button type="button" @click="expandAll">Expand all</button>
      <span class="muted">{{ shownRows.length }} rows, {{ cells.length }} cells</span>
    </div>
    <p class="muted note">
      A row depends on the column; a cell is the number of class dependencies between the two. Click a <b>+</b> to open a package into its sub-packages and classes.
      Tangles stay together and are red; any other cell on the wrong side of the diagonal is a dependency against the layering.
    </p>
    <p v-if="tooMany" class="warn">{{ rows.length }} rows are too many to read; the first {{ MAX_ROWS }} are drawn. Collapse a package to see fewer.</p>
    <div class="body">
      <ul class="outline" aria-label="Hierarchy">
        <li v-for="item in outline" :key="item.id" :style="{ paddingLeft: item.depth * 14 + 'px' }">
          <button v-if="item.expandable" type="button" class="toggle" :aria-expanded="item.open" :title="item.open ? 'Collapse' : 'Expand'" @click="toggle(item.id)">{{ item.open ? '−' : '+' }}</button>
          <span v-else class="toggle none" />
          <span :class="['name', item.level]" :title="item.id">{{ item.id.slice(item.id.lastIndexOf('.') + 1) }}</span>
          <span v-if="item.level === 'package'" class="muted size">{{ item.size }}</span>
        </li>
      </ul>
      <div class="matrix">
        <EChart :option="option" :height="`${Math.min(900, Math.max(320, shownRows.length * (shownRows.length <= 60 ? 22 : 6) + 160))}px`" @point="onPoint" />
      </div>
    </div>
    <section v-if="selected" class="behind card">
      <h3>{{ shownRows[selected.row] }} depends on {{ shownRows[selected.col] }}</h3>
      <table>
        <thead><tr><th>From</th><th>To</th><th>Type</th></tr></thead>
        <tbody>
          <tr v-for="d in behind.slice(0, 100)" :key="d.from + d.to">
            <td><a :href="link('metrics', { class: d.from })">{{ d.from }}</a></td>
            <td><a :href="link('metrics', { class: d.to })">{{ d.to }}</a></td>
            <td>{{ typeOf(d) }}</td>
          </tr>
        </tbody>
      </table>
      <p v-if="behind.length > 100" class="muted">{{ behind.length - 100 }} more dependencies.</p>
    </section>
  </div>
</template>

<style scoped>
.bar { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-2); }
.note { margin: var(--space-2) 0; max-width: 100ch; }
.warn { color: var(--level-medium); }
.body { display: grid; grid-template-columns: minmax(180px, 280px) 1fr; gap: var(--space-3); align-items: start; }
.outline { list-style: none; margin: 0; padding: var(--space-2); max-height: 640px; overflow: auto; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius); font-size: 0.9em; }
.outline li { display: flex; align-items: center; gap: var(--space-1); white-space: nowrap; }
.toggle { width: 18px; height: 18px; padding: 0; line-height: 1; display: inline-flex; align-items: center; justify-content: center; flex: none; }
.toggle.none { visibility: hidden; }
.name.package { font-weight: 600; }
.size { font-size: 0.85em; }
.matrix { min-width: 0; }
.behind { margin-top: var(--space-3); }
.behind h3 { margin: 0 0 var(--space-2); font-size: 1rem; word-break: break-all; }
table { border-collapse: collapse; width: 100%; }
th, td { padding: 2px var(--space-2); border-bottom: 1px solid var(--border); text-align: left; word-break: break-all; }
th { color: var(--text-muted); font-size: 0.85em; }
@media (max-width: 800px) { .body { grid-template-columns: 1fr; } }
</style>
