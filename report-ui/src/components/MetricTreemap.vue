<script setup lang="ts">
import { computed, ref } from 'vue';
import type { Row } from '../data/loader';
import { labelOf } from '../labels';
import { limitOf, limitSteps } from '../limits';
import EChart from './EChart.vue';

const props = defineProps<{ packages: Row[]; classes: Row[]; thresholds?: Record<string, string> }>();
const emit = defineEmits<{ pick: [name: string] }>();

// Ready-made pairs as in NDepend: the area is always the size (instructions), the colour a metric where high is bad.
const PRESETS = [
  { id: 'complexity', label: 'Complexity × size', classKey: 'wmc', packageKey: 'maxWmc', packageAgg: 'the highest class complexity' },
  { id: 'coupling', label: 'Coupling × size', classKey: 'cbo', packageKey: 'coupling', packageAgg: 'Ca + Ce of the package' },
  { id: 'cohesion', label: 'Lack of cohesion × size', classKey: 'lcom4', packageKey: 'avgLcom4', packageAgg: 'the average of its classes' },
  { id: 'method', label: 'Most complex method × size', classKey: 'maxMethodCc', packageKey: 'maxMethodCc', packageAgg: 'the most complex method' },
  { id: 'instability', label: 'Instability × size', classKey: 'instability', packageKey: 'instability', packageAgg: 'the package value' }
];
const TOP = [0, 10, 20, 50, 100];

const level = ref<'classes' | 'packages'>('classes');
const preset = ref('complexity');
const top = ref(0);
const css = (name: string) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();

const rows = computed(() => {
  const p = PRESETS.find((x) => x.id === preset.value)!;
  const isClass = level.value === 'classes';
  const key = isClass ? p.classKey : p.packageKey;
  const sizeKey = isClass ? 'instructions' : 'totalInstructions';
  const all = (isClass ? props.classes : props.packages)
    .map((r) => ({ r, name: String(r[isClass ? 'class' : 'package']), size: Number(r[sizeKey]) || 0, color: Number(r[key]) || 0 }))
    .sort((a, b) => b.size - a.size);
  return { items: top.value > 0 ? all.slice(0, top.value) : all, key, isClass, total: all.length };
});

// The colour steps are fixed by the limit of the metric, so a dark tile means the same in every project; only a metric
// without a limit falls back to the range of the data.
const note = computed(() => {
  const { key, isClass } = rows.value;
  const limit = limitOf(key, props.thresholds);
  const p = PRESETS.find((x) => x.id === preset.value)!;
  const what = `${labelOf(key)}${isClass ? '' : `: ${p.packageAgg}`}`;
  return limit === undefined ? `Colour: ${what}; no limit, so the scale follows the data.` : `Colour: ${what}; steps at half the limit, the limit (${limit}) and twice the limit.`;
});

const option = computed(() => {
  const { items, key, isClass } = rows.value;
  const limit = limitOf(key, props.thresholds);
  const max = Math.max(...items.map((i) => i.color), 1);
  const visualMap = limit === undefined
    ? {
        type: 'continuous', min: 0, max, dimension: 1, seriesIndex: 0, calculable: false, orient: 'horizontal', left: 'right', top: 0,
        text: [`${max} ${key}`, '0'], textStyle: { color: css('--text-muted') },
        inRange: { color: [css('--level-ok'), css('--level-low'), css('--level-medium'), css('--level-critical')] }
      }
    : {
        type: 'piecewise', dimension: 1, seriesIndex: 0, orient: 'horizontal', left: 'right', top: 0, itemWidth: 14, itemHeight: 14, textStyle: { color: css('--text-muted') },
        pieces: limitSteps(limit).map((step, i) => ({ ...step, color: [css('--level-ok'), css('--level-low'), css('--level-high'), css('--level-critical')][i] }))
      };
  const leaves = items.map((i) => ({ name: i.name, value: [i.size, i.color], package: String(i.r.package) }));
  let data: object[] = leaves;
  if (isClass) {
    const byPackage = new Map<string, object[]>();
    for (const leaf of leaves) byPackage.set(leaf.package, [...(byPackage.get(leaf.package) ?? []), leaf]);
    data = [...byPackage].map(([name, children]) => ({ name, children }));
  }
  return {
    tooltip: {
      formatter: (p: { value: number[] | number; treePathInfo: { name: string }[] }) => {
        const path = p.treePathInfo.map((n) => n.name).filter(Boolean).join(' › ');
        return Array.isArray(p.value) ? `${path}<br/>${p.value[0]} instructions<br/>${key} <b>${p.value[1]}</b>` : `${path}<br/>${p.value} instructions`;
      }
    },
    visualMap,
    series: [{
      type: 'treemap',
      top: 40,
      roam: false,
      leafDepth: isClass ? 2 : undefined, // package first; a click opens it, the breadcrumb goes back
      visualDimension: 1,
      breadcrumb: { bottom: 0 },
      label: { color: '#fff', overflow: 'truncate' },
      upperLabel: { show: isClass, height: 22, color: css('--text') },
      itemStyle: { borderColor: css('--surface'), gapWidth: 1 },
      levels: [{ itemStyle: { borderWidth: 0, gapWidth: 3 } }, { itemStyle: { gapWidth: 1 }, colorMappingBy: 'value' }],
      data
    }]
  };
});
</script>

<template>
  <div>
    <div class="controls">
      <label>Show
        <select v-model="level"><option value="classes">classes by package</option><option value="packages">packages</option></select>
      </label>
      <label>Area and colour
        <select v-model="preset"><option v-for="p in PRESETS" :key="p.id" :value="p.id">{{ p.label }}</option></select>
      </label>
      <label>Largest
        <select v-model.number="top"><option v-for="n in TOP" :key="n" :value="n">{{ n === 0 ? 'all' : n }}</option></select>
      </label>
      <span class="muted">{{ rows.items.length }} of {{ rows.total }} {{ level }}; hover for the path, click a package to open it.</span>
      <span class="muted">{{ note }}</span>
    </div>
    <EChart :option="option" height="440px" @pick="emit('pick', $event)" />
  </div>
</template>

<style scoped>
.controls { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-3); margin-bottom: var(--space-2); }
label { display: inline-flex; gap: var(--space-2); align-items: center; }
</style>
