<script setup lang="ts">
import { computed, ref } from 'vue';
import type { Row } from '../data/loader';
import { rankHeatmap } from '../viz';
import EChart from './EChart.vue';

const props = defineProps<{ packages: Row[]; classes: Row[] }>();

const PACKAGE_METRICS = ['classes', 'cohesion', 'avgWmc', 'maxWmc', 'avgLcom4', 'maxMethodCc', 'totalInstructions', 'ca', 'ce', 'instability', 'abstractness', 'distance', 'cycles', 'dataClassShare'];
const CLASS_METRICS = ['wmc', 'maxMethodCc', 'lcom4', 'cbo', 'rfc', 'afferentCoupling', 'efferentCoupling', 'instability', 'atfd', 'instructions', 'cycles'];
const TOP = 40;

const mode = ref<'packages' | 'classes'>('packages');
const css = (name: string) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();

// Classes are too many for a matrix: the TOP classes by WMC stand in for the rest.
const view = computed(() => {
  if (mode.value === 'packages') {
    return { rows: props.packages, label: 'package', keys: PACKAGE_METRICS };
  }
  const top = [...props.classes].sort((a, b) => Number(b.wmc) - Number(a.wmc)).slice(0, TOP);
  return { rows: top, label: 'class', keys: CLASS_METRICS };
});

const option = computed(() => {
  const { rows, label, keys } = view.value;
  const cells = rankHeatmap(rows, keys);
  const names = rows.map((r) => String(r[label]));
  const prefix = names.length > 1 ? commonPrefix(names) : '';
  return {
    tooltip: {
      formatter: (p: { data: { value: number[]; raw: number } }) => `${names[p.data.value[1]]}<br/>${keys[p.data.value[0]]}: ${p.data.raw}`
    },
    grid: { left: 10, right: 20, top: 30, bottom: 70, containLabel: true },
    xAxis: { type: 'category', data: keys, position: 'top', splitArea: { show: true }, axisLabel: { color: css('--text-muted'), rotate: 40, interval: 0 } },
    yAxis: { type: 'category', data: names.map((n) => n.slice(prefix.length) || n), inverse: true, axisLabel: { color: css('--text-muted') } },
    visualMap: {
      min: 0, max: 1, calculable: false, orient: 'horizontal', left: 'center', bottom: 0, text: ['high rank', 'low rank'],
      textStyle: { color: css('--text-muted') },
      inRange: { color: [css('--level-ok-bg'), css('--level-low-bg'), css('--level-medium'), css('--level-critical')] }
    },
    series: [{ type: 'heatmap', data: cells.map((c) => ({ value: [c.x, c.y, c.norm], raw: c.raw })), emphasis: { itemStyle: { borderColor: css('--text'), borderWidth: 1 } } }]
  };
});

function commonPrefix(names: string[]): string {
  let prefix = names[0];
  for (const name of names) {
    while (!name.startsWith(prefix)) prefix = prefix.slice(0, -1);
  }
  return prefix.slice(0, prefix.lastIndexOf('.') + 1);
}
</script>

<template>
  <div>
    <button :disabled="mode === 'packages'" @click="mode = 'packages'">Packages</button>
    <button :disabled="mode === 'classes'" @click="mode = 'classes'">Top {{ TOP }} classes by WMC</button>
    <span class="muted"> Colour is the rank within the metric, so one outlier does not hide the rest; hover shows the value.</span>
    <EChart :option="option" :height="`${Math.max(260, view.rows.length * 22 + 130)}px`" />
  </div>
</template>

<style scoped>
button { margin-right: var(--space-2); }
</style>
