<script setup lang="ts">
import { computed, ref } from 'vue';
import type { Row } from '../data/loader';
import { labelOf } from '../labels';
import { limitOf } from '../limits';
import EChart from './EChart.vue';

const props = defineProps<{ packages: Row[]; thresholds?: Record<string, string> }>();

const METRICS = ['instability', 'abstractness', 'distance', 'cohesion', 'avgWmc', 'maxWmc', 'avgLcom4', 'maxMethodCc', 'ca', 'ce', 'coupling', 'classes', 'totalInstructions', 'cycles', 'dataClassShare'];
// Code metrics are strongly skewed, so counts start on a log axis; the ratios between 0 and 1 stay linear.
const RATIOS = new Set(['instability', 'abstractness', 'distance', 'cohesion', 'dataClassShare']);

// The pairs that answer a question each (as in the style guide); choosing an axis yourself switches to "Custom".
const PRESETS: Record<string, { label: string; x: string; y: string; size: string }> = {
  main: { label: 'Main sequence: abstractness × instability', x: 'instability', y: 'abstractness', size: 'classes' },
  risk: { label: 'Risk: complexity × depended on by', x: 'maxWmc', y: 'ca', size: 'classes' },
  size: { label: 'God classes: complexity × size', x: 'totalInstructions', y: 'maxWmc', size: 'classes' }
};
const preset = ref('main');
const x = ref(PRESETS.main.x);
const y = ref(PRESETS.main.y);
const size = ref(PRESETS.main.size);
const logX = ref(false);
const logY = ref(false);

function applyPreset() {
  const p = PRESETS[preset.value];
  if (!p) {
    return;
  }
  x.value = p.x;
  y.value = p.y;
  size.value = p.size;
  logX.value = !RATIOS.has(p.x);
  logY.value = !RATIOS.has(p.y);
}
function pickAxis() {
  preset.value = 'custom';
  logX.value = !RATIOS.has(x.value);
  logY.value = !RATIOS.has(y.value);
}

const css = (name: string) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();
const num = (p: Row, key: string) => Number(p[key]) || 0;

// A zero cannot be drawn on a log axis; those packages are counted, not silently dropped.
const shown = computed(() => props.packages.filter((p) => (!logX.value || num(p, x.value) > 0) && (!logY.value || num(p, y.value) > 0)));

// The packages to name in the chart: highest combined position, as share of the limit (or of the maximum without one).
const named = computed(() => {
  const scale = (key: string) => limitOf(key, props.thresholds) ?? Math.max(...shown.value.map((p) => num(p, key)), 1);
  const sx = scale(x.value);
  const sy = scale(y.value);
  return new Set([...shown.value].sort((a, b) => num(b, x.value) / sx + num(b, y.value) / sy - (num(a, x.value) / sx + num(a, y.value) / sy)).slice(0, 5).map((p) => String(p.package)));
});

const zones = computed(() => x.value === 'instability' && y.value === 'abstractness' && !logX.value && !logY.value);

const option = computed(() => {
  const muted = css('--text-muted');
  const maxSize = Math.max(...shown.value.map((p) => num(p, size.value)), 1);
  const axis = (key: string, log: boolean) => ({
    name: `${labelOf(key)}${log ? ' (log)' : ''}`, type: log ? 'log' : 'value', logBase: 10, ...(!log && RATIOS.has(key) ? { min: 0, max: 1 } : {}), nameLocation: 'middle', nameGap: 28,
    axisLabel: { color: muted }, nameTextStyle: { color: muted }, axisLine: { lineStyle: { color: muted } }, splitLine: { lineStyle: { opacity: 0.25 } }
  });
  const limitX = limitOf(x.value, props.thresholds);
  const limitY = limitOf(y.value, props.thresholds);
  const lines: object[] = [];
  if (limitX !== undefined) lines.push({ xAxis: limitX, label: { formatter: `limit ${limitX}`, color: muted, position: 'insideEndTop' } });
  if (limitY !== undefined) lines.push({ yAxis: limitY, label: { formatter: `limit ${limitY}`, color: muted, position: 'insideEndTop' } });
  if (zones.value) lines.push([{ coord: [0, 1], symbol: 'none' }, { coord: [1, 0], symbol: 'none', label: { show: true, formatter: 'main sequence', color: muted, position: 'middle' } }]);
  const areas: object[] = [];
  const zone = (name: string, from: (number | string)[], to: (number | string)[]) => [{ name, xAxis: from[0], yAxis: from[1], label: { color: muted } }, { xAxis: to[0], yAxis: to[1] }];
  if (zones.value) {
    areas.push(zone('Zone of Pain', [0, 0], [0.5, 0.5]), zone('Zone of Uselessness', [0.5, 0.5], [1, 1]));
  } else if (limitX !== undefined && limitY !== undefined) {
    areas.push(zone('over both limits', [limitX, limitY], ['max', 'max']));
  }
  return {
    tooltip: {
      formatter: (p: { data: { name: string; value: number[] } }) =>
        `${p.data.name}<br/>${labelOf(x.value)}: <b>${p.data.value[0]}</b><br/>${labelOf(y.value)}: <b>${p.data.value[1]}</b><br/>${labelOf(size.value)}: ${p.data.value[2]}`
    },
    grid: { left: 70, right: 40, top: 20, bottom: 50 },
    xAxis: axis(x.value, logX.value),
    yAxis: { ...axis(y.value, logY.value), nameGap: 48, nameRotate: 90 },
    series: [{
      type: 'scatter',
      itemStyle: { color: css('--accent'), opacity: 0.75 },
      symbolSize: (value: number[]) => 8 + (22 * value[2]) / maxSize,
      markLine: { silent: true, symbol: 'none', lineStyle: { color: muted, type: 'dashed' }, data: lines },
      markArea: { silent: true, itemStyle: { color: css('--level-critical'), opacity: 0.07 }, data: areas },
      data: shown.value.map((p) => {
        const name = String(p.package);
        return {
          name, value: [num(p, x.value), num(p, y.value), num(p, size.value)],
          label: { show: named.value.has(name), position: 'right', color: css('--text'), formatter: name.slice(name.lastIndexOf('.') + 1) }
        };
      })
    }]
  };
});
</script>

<template>
  <div>
    <div class="controls">
      <label>Question
        <select v-model="preset" @change="applyPreset">
          <option v-for="(p, id) in PRESETS" :key="id" :value="id">{{ p.label }}</option>
          <option value="custom">Custom</option>
        </select>
      </label>
      <label>X <select v-model="x" @change="pickAxis"><option v-for="m in METRICS" :key="m" :value="m">{{ labelOf(m) }}</option></select></label>
      <label><input v-model="logX" type="checkbox" /> log</label>
      <label>Y <select v-model="y" @change="pickAxis"><option v-for="m in METRICS" :key="m" :value="m">{{ labelOf(m) }}</option></select></label>
      <label><input v-model="logY" type="checkbox" /> log</label>
      <label>Size <select v-model="size"><option v-for="m in METRICS" :key="m" :value="m">{{ labelOf(m) }}</option></select></label>
    </div>
    <p class="muted note">
      {{ shown.length }} of {{ packages.length }} packages<span v-if="shown.length < packages.length"> (a value of 0 cannot be drawn on a log axis)</span>.
      Dashed lines are the limits; the five packages furthest out are named.
    </p>
    <EChart :option="option" height="440px" />
  </div>
</template>

<style scoped>
.controls { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-3); }
.note { margin: var(--space-1) 0 var(--space-2); }
label { display: inline-flex; gap: var(--space-2); align-items: center; }
</style>
