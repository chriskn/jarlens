<script setup lang="ts">
import { computed, ref } from 'vue';
import type { Row } from '../data/loader';
import { escapeHtml } from '../html';
import { labelOf } from '../labels';
import { limitOf, limitSteps } from '../limits';
import { relativeName, rootPackage } from '../cells';
import { COLOURS, groupByPackage, SIZES, sizesFor, tiles, type Level } from '../treemapModel';
import EChart from './EChart.vue';

// [flat] is the treemap of classes alone: no package level, no package tiles around the classes.
const props = withDefaults(defineProps<{ packages?: Row[]; classes: Row[]; thresholds?: Record<string, string>; flat?: boolean }>(), { packages: () => [], thresholds: undefined, flat: false });

const level = ref<Level>('classes'); // flat: always the classes
const sizeId = ref(SIZES[0].id);
const colourId = ref(COLOURS[0].id);
const chart = ref<InstanceType<typeof EChart>>();
// The tile the reader clicked: it gets a frame and its values show above the chart.
const marked = ref<{ name: string; size: number; colour: number } | undefined>();
const root = rootPackage();
const css = (name: string) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();

// A size that only the other level has falls back to the first one.
function changeLevel() {
  marked.value = undefined;
  if (!sizesFor(level.value).some((s) => s.id === sizeId.value)) {
    sizeId.value = SIZES[0].id;
  }
}

const size = computed(() => SIZES.find((s) => s.id === sizeId.value)!);
const colour = computed(() => COLOURS.find((c) => c.id === colourId.value)!);
const isClass = computed(() => level.value === 'classes');
const key = computed(() => (isClass.value ? colour.value.classKey : colour.value.packageKey));
const data = computed(() => tiles(level.value, props.packages, props.classes, size.value, colour.value));

// The colour steps are fixed by the limit of the metric, so a dark tile means the same in every project; only a metric
// without a limit falls back to the range of the data.
const note = computed(() => {
  const limit = limitOf(key.value, props.thresholds);
  const what = `${labelOf(key.value)}${isClass.value ? '' : `: ${colour.value.packageAgg}`}`;
  return limit === undefined ? `Colour: ${what}; no limit, so the scale follows the data.` : `Colour: ${what}; steps at half the limit, the limit (${limit}) and twice the limit.`;
});
const count = computed(() => `${data.value.tiles.length} ${isClass.value ? 'classes' : 'packages'}${data.value.skipped ? `, ${data.value.skipped} without area left out` : ''}`);

const option = computed(() => {
  const limit = limitOf(key.value, props.thresholds);
  const max = Math.max(...data.value.tiles.map((t) => t.colour), 1);
  const visualMap = limit === undefined
    ? {
        type: 'continuous', min: 0, max, dimension: 1, seriesIndex: 0, calculable: false, orient: 'horizontal', left: 'right', top: 0,
        text: [`${max} ${labelOf(key.value)}`, '0'], textStyle: { color: css('--text-muted') },
        inRange: { color: [css('--level-ok'), css('--level-low'), css('--level-medium'), css('--level-critical')] }
      }
    : {
        type: 'piecewise', dimension: 1, seriesIndex: 0, orient: 'horizontal', left: 'right', top: 0, itemWidth: 14, itemHeight: 14, textStyle: { color: css('--text-muted') },
        pieces: limitSteps(limit).map((step, i) => ({ ...step, color: [css('--level-ok'), css('--level-low'), css('--level-high'), css('--level-critical')][i] }))
      };
  // `full` is the name the tables know; `name` is the one shown: a class by its simple name inside its package tile, a
  // package relative to the root package of the JAR.
  const simple = (name: string) => name.slice(name.lastIndexOf('.') + 1);
  const taken = new Map<string, number>();
  for (const t of data.value.tiles) taken.set(simple(t.name), (taken.get(simple(t.name)) ?? 0) + 1);
  // Flat: no package tile names the package, so a simple name that occurs twice carries its package.
  const shown = (name: string, pkg: string) => (!isClass.value ? relativeName(name, root) : props.flat && (taken.get(simple(name)) ?? 0) > 1 ? `${simple(name)} (${relativeName(pkg, root)})` : simple(name));
  const frame = { borderColor: css('--accent'), borderWidth: 3 };
  const leaves = data.value.tiles.map((t) => ({
    name: shown(t.name, t.package), full: t.name, value: [t.size, t.colour], package: relativeName(t.package, root),
    ...(marked.value?.name === t.name ? { itemStyle: frame } : {})
  }));
  const tree: object[] = isClass.value && !props.flat ? groupByPackage(leaves) : leaves;
  return {
    tooltip: {
      formatter: (p: { value: number[] | number; treePathInfo: { name: string }[]; data?: { full?: string } }) => {
        const path = escapeHtml(props.flat && p.data?.full ? relativeName(p.data.full, root) : p.treePathInfo.map((n) => n.name).filter(Boolean).join(' › '));
        return Array.isArray(p.value)
          ? `${path}<br/>${size.value.label[level.value]}: <b>${p.value[0]}</b><br/>${labelOf(key.value)}: <b>${p.value[1]}</b>`
          : `${path}<br/>${size.value.label[level.value]}: ${p.value}`;
      }
    },
    visualMap,
    series: [{
      type: 'treemap',
      top: 40,
      roam: false,
      visualDimension: 1,
      nodeClick: false, // a tile is marked, not opened: both levels are drawn at once, and a drill-down would reset on every mark
      breadcrumb: { show: false },
      label: { color: '#fff', overflow: 'truncate' },
      upperLabel: { show: isClass.value && !props.flat, height: 22, color: css('--text') },
      itemStyle: { borderColor: css('--surface'), gapWidth: 1 },
      levels: props.flat ? [{ itemStyle: { borderWidth: 0, gapWidth: 1 }, colorMappingBy: 'value' }] : [{ itemStyle: { borderWidth: 0, gapWidth: 3 } }, { itemStyle: { gapWidth: 1 }, colorMappingBy: 'value' }],
      data: tree
    }]
  };
});

// Only a class (or, on the Packages level, a package) is marked; the title of a package tile is no choice.
function onPoint(item: unknown) {
  const name = (item as { full?: string } | undefined)?.full;
  const tile = data.value.tiles.find((t) => t.name === name);
  if (tile) {
    marked.value = marked.value?.name === tile.name ? undefined : { name: tile.name, size: tile.size, colour: tile.colour };
  }
}

function exportImage(kind: 'png' | 'svg') {
  const background = css('--surface') || '#ffffff';
  const url = kind === 'png' ? chart.value?.png(background) : chart.value?.svg(background);
  if (url) {
    const a = document.createElement('a');
    a.href = url;
    a.download = `treemap-${props.flat ? 'classes-flat' : level.value}-${sizeId.value}-${colourId.value}.${kind}`;
    a.click();
  }
}
</script>

<template>
  <div>
    <div class="controls">
      <section v-if="!flat">
        <h4>Level</h4>
        <select v-model="level" aria-label="Level" @change="changeLevel">
          <option value="classes">Classes by package</option>
          <option value="packages">Packages</option>
        </select>
      </section>
      <section>
        <h4>Area</h4>
        <select v-model="sizeId" aria-label="Area">
          <option v-for="s in sizesFor(level)" :key="s.id" :value="s.id">{{ s.label[level] }}</option>
        </select>
      </section>
      <section>
        <h4>Colour</h4>
        <select v-model="colourId" aria-label="Colour">
          <option v-for="c in COLOURS" :key="c.id" :value="c.id">{{ c.label[level] }}</option>
        </select>
      </section>
      <section>
        <h4>Export</h4>
        <div class="buttons">
          <button type="button" title="Save the treemap as a bitmap image" @click="exportImage('png')">PNG</button>
          <button type="button" title="Save the treemap as a vector image" @click="exportImage('svg')">SVG</button>
        </div>
      </section>
      <span class="muted count">{{ count }}</span>
    </div>
    <p class="muted note">{{ note }}</p>
    <p class="marked">
      <template v-if="marked">
        <b>{{ marked.name }}</b>: {{ size.label[level] }} <b>{{ marked.size }}</b>, {{ labelOf(key) }} <b>{{ marked.colour }}</b>
        <button type="button" @click="marked = undefined">Unmark</button>
      </template>
      <span v-else class="muted">Click a {{ isClass ? 'class' : 'package' }} to mark it. Filter the {{ flat ? 'class' : 'package' }} table to see fewer tiles.</span>
    </p>
    <EChart ref="chart" :option="option" height="calc(100vh - 300px)" @point="onPoint" />
  </div>
</template>

<style scoped>
.controls { display: flex; flex-wrap: wrap; align-items: flex-end; gap: var(--space-2) var(--space-4); margin-bottom: var(--space-2); padding: var(--space-2) var(--space-3); background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius); }
.controls section { display: flex; flex-direction: column; gap: var(--space-1); }
.controls section + section { padding-left: var(--space-4); border-left: 1px solid var(--border); }
h4 { margin: 0; color: var(--text-muted); font-size: var(--fs-2); font-weight: 600; }
select { font: inherit; background: var(--surface); color: var(--text); border: 1px solid var(--border-strong); border-radius: var(--radius); padding: var(--space-1) var(--space-2); }
.buttons { display: flex; gap: var(--space-2); }
.count { margin-left: auto; }
.note { margin: 0 0 var(--space-1); }
.marked { margin: 0 0 var(--space-2); min-height: 1.8em; display: flex; align-items: center; gap: var(--space-2); }
</style>
