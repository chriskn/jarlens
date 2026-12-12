<script setup lang="ts">
import { computed, reactive, ref } from 'vue';
import type { Row } from '../data/loader';
import { escapeHtml } from '../html';
import { labelOf } from '../labels';
import { limitSteps } from '../limits';
import { relativeName, rootPackage } from '../cells';
import { defaultLog, formatValue, NONE, packageModel, plotPoints, scaleOf, strongest, trend, trendSegment, type Choice, type ScatterModel } from '../scatterModel';
import EChart from './EChart.vue';

// [rows] are the packages or the classes of [model]; the plot only differs in the metrics, questions and wording.
const props = withDefaults(defineProps<{ rows: Row[]; thresholds?: Record<string, string>; model?: ScatterModel }>(), { model: () => packageModel, thresholds: undefined });
const singular = computed(() => (props.model.noun === 'classes' ? 'class' : 'package'));

const FREE = 'free';
type Axis = keyof Choice;
const AXES: { id: Axis; title: string }[] = [
  { id: 'x', title: 'X axis' },
  { id: 'y', title: 'Y axis' },
  { id: 'size', title: 'Size' },
  { id: 'colour', title: 'Colour' }
];

const FIRST_AXES = AXES.filter((a) => a.id === 'x' || a.id === 'y');
const LAST_AXES = AXES.filter((a) => a.id === 'size' || a.id === 'colour');

const first = props.model.presets[0];
const preset = ref(first.id);
const choice = reactive<Choice>({ x: first.x, y: first.y, size: first.size, colour: first.colour });
const logs = reactive({ x: defaultLog(first.x, props.model.metrics), y: defaultLog(first.y, props.model.metrics) });
// Only classes: leave out the classes that hold no logic (data classes, records, enums ...), whose WMC and LCOM4 are inflated.
const logicOnly = ref(false);
const rowsShown = computed(() => (logicOnly.value && props.model.logicKinds ? props.rows.filter((r) => props.model.logicKinds!.includes(String(r.kind))) : props.rows));
const labels = ref<'top' | 'all' | 'none'>('top');
const showTrend = ref(false);
const chart = ref<InstanceType<typeof EChart>>();
// The package the reader clicked: it gets a frame and its values show above the chart.
const marked = ref<string | undefined>();
const root = rootPackage();
const css = (name: string) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();

function applyPreset() {
  const p = props.model.presets.find((q) => q.id === preset.value);
  if (!p) {
    return;
  }
  Object.assign(choice, { x: p.x, y: p.y, size: p.size, colour: p.colour });
  logs.x = defaultLog(p.x, props.model.metrics);
  logs.y = defaultLog(p.y, props.model.metrics);
}

// Any change of an axis is a question of the reader's own; the log choice follows the metric until the reader sets it.
function changed(axis: Axis) {
  preset.value = FREE;
  if (axis === 'x' || axis === 'y') {
    logs[axis] = defaultLog(choice[axis], props.model.metrics);
  }
}

const linear = computed(() => !logs.x && !logs.y);
const plot = computed(() => plotPoints(rowsShown.value, choice, logs.x, logs.y, { nameKey: props.model.nameKey, skipUndefined: props.model.skipUndefined }));
const shown = computed(() => plot.value.shown);
const hasColour = computed(() => choice.colour !== NONE);
const markedPoint = computed(() => shown.value.find((p) => p.name === marked.value));
const fit = computed(() => (showTrend.value && linear.value ? trend(shown.value) : undefined));
const zones = computed(() => choice.x === 'instability' && choice.y === 'abstractness' && linear.value);

// Only what the reader cannot see in the chart: points a log axis cannot draw, and the trend line.
const note = computed(() => {
  const parts: string[] = [];
  if (plot.value.hidden > 0) {
    parts.push(`${shown.value.length} of ${props.rows.length} ${props.model.noun} (${plot.value.hidden} with a value of 0 cannot be drawn on a log axis)`);
  }
  if (plot.value.missing > 0) {
    parts.push(`${plot.value.missing} ${plot.value.missing === 1 ? singular.value : props.model.noun} with an undefined ${labelOf(choice.x)} or ${labelOf(choice.y)} cannot be drawn`);
  }
  if (showTrend.value) {
    parts.push(fit.value ? `trend: y = ${formatValue(Math.round(fit.value.slope * 1000) / 1000)} · x + ${formatValue(Math.round(fit.value.intercept * 1000) / 1000)}, R² ${formatValue(Math.round(fit.value.r2 * 1000) / 1000)}` : 'no trend line for these points');
  }
  return parts.length > 0 ? `${parts.join('; ')}.` : '';
});

const option = computed(() => {
  const muted = css('--text-muted');
  const pts = shown.value;
  const maxSize = Math.max(...pts.map((p) => p.size), 1);
  const ratio = (key: string) => scaleOf(key, props.model.metrics) === 'ratio';
  const axis = (key: string, log: boolean) => ({
    name: `${labelOf(key)}${log ? ' (log)' : ''}`, type: log ? 'log' : 'value', logBase: 10, ...(!log && ratio(key) ? { min: 0, max: 1 } : {}), nameLocation: 'middle', nameGap: 28,
    axisLabel: { color: muted }, nameTextStyle: { color: muted }, axisLine: { lineStyle: { color: muted } }, splitLine: { lineStyle: { opacity: 0.25 } }
  });
  const limitX = props.model.limitOf(choice.x, props.thresholds);
  const limitY = props.model.limitOf(choice.y, props.thresholds);
  const lines: object[] = [];
  if (limitX !== undefined) lines.push({ xAxis: limitX, label: { formatter: `limit ${limitX}`, color: muted, position: 'insideEndTop' } });
  if (limitY !== undefined) lines.push({ yAxis: limitY, label: { formatter: `limit ${limitY}`, color: muted, position: 'insideEndTop' } });
  if (zones.value) lines.push([{ coord: [0, 1], symbol: 'none' }, { coord: [1, 0], symbol: 'none', label: { show: true, formatter: 'main sequence', color: muted, position: 'middle' } }]);
  if (fit.value && pts.length > 0) {
    const ys = pts.map((p) => p.y);
    const segment = trendSegment(
      fit.value, Math.min(...pts.map((p) => p.x)), Math.max(...pts.map((p) => p.x)),
      ratio(choice.y) ? 0 : Math.min(0, ...ys), ratio(choice.y) ? 1 : Math.max(...ys)
    );
    if (segment) {
      lines.push([
        { coord: segment[0], symbol: 'none', lineStyle: { color: css('--level-critical'), type: 'solid', width: 2 }, label: { show: false } },
        { coord: segment[1], symbol: 'none', label: { show: false } }
      ]);
    }
  }
  const areas: object[] = [];
  const zone = (name: string, from: (number | string)[], to: (number | string)[]) => [{ name, xAxis: from[0], yAxis: from[1], label: { color: muted } }, { xAxis: to[0], yAxis: to[1] }];
  if (zones.value) {
    areas.push(zone('Zone of Pain', [0, 0], [0.5, 0.5]), zone('Zone of Uselessness', [0.5, 0.5], [1, 1]));
  } else if (limitX !== undefined && limitY !== undefined) {
    areas.push(zone('over both limits', [limitX, limitY], ['max', 'max']));
  }

  // The colour steps are fixed by the limit of the metric, so a dark point means the same in every project; only a metric
  // without a limit falls back to the range of the data.
  const colourLimit = hasColour.value ? props.model.limitOf(choice.colour, props.thresholds) : undefined;
  const maxColour = Math.max(...pts.map((p) => p.colour).filter(Number.isFinite), 1);
  // A metric whose high end is the good one (TCC) runs its colours the other way round; an undefined value is grey.
  const flip = (colours: string[]) => (props.model.metrics.find((q) => q.key === choice.colour)?.higherIsBetter ? [...colours].reverse() : colours);
  const stepColours = [css('--level-ok'), css('--level-low'), css('--level-high'), css('--level-critical')];
  const visualMap = !hasColour.value
    ? undefined
    : colourLimit === undefined
      ? {
          type: 'continuous', min: 0, max: maxColour, dimension: 3, seriesIndex: 0, calculable: false, orient: 'horizontal', left: 'right', top: 0,
          text: [`${formatValue(maxColour)} ${labelOf(choice.colour)}`, '0'], textStyle: { color: muted },
          outOfRange: { color: muted },
          inRange: { color: flip([css('--level-ok'), css('--level-low'), css('--level-medium'), css('--level-critical')]) }
        }
      : {
          type: 'piecewise', dimension: 3, seriesIndex: 0, orient: 'horizontal', left: 'right', top: 0, itemWidth: 14, itemHeight: 14, textStyle: { color: muted },
          pieces: limitSteps(colourLimit).map((step, i) => ({ ...step, color: flip(stepColours)[i] }))
        };

  const scale = (key: string, values: number[]) => props.model.limitOf(key, props.thresholds) ?? Math.max(...values, 1);
  const named = labels.value === 'top'
    ? strongest(pts, 5, scale(choice.x, pts.map((p) => p.x)), scale(choice.y, pts.map((p) => p.y)))
    : new Set(labels.value === 'all' ? pts.map((p) => p.name) : []);
  // Size legend: three sample circles drawn with the same formula as the points, in the row of the colour legend, left.
  const sizeSymbol = (v: number) => 8 + (22 * v) / maxSize;
  const sizeTitle = `Size: ${labelOf(choice.size)}`;
  const legendChildren: object[] = [{ type: 'text', x: 0, y: 16, style: { text: sizeTitle, fill: muted, verticalAlign: 'middle', font: '12px sans-serif' } }];
  let cursor = sizeTitle.length * 7 + 12;
  for (const v of [maxSize / 4, maxSize / 2, maxSize]) {
    const d = sizeSymbol(v);
    const text = formatValue(Math.round(v * 100) / 100);
    legendChildren.push(
      { type: 'circle', x: cursor + d / 2, y: 16, shape: { r: d / 2 }, style: { fill: css('--accent'), opacity: 0.8 } },
      { type: 'text', x: cursor + d + 4, y: 16, style: { text, fill: muted, verticalAlign: 'middle', font: '12px sans-serif' } }
    );
    cursor += d + 4 + text.length * 7 + 14;
  }
  const frame = { borderColor: css('--accent'), borderWidth: 3 };
  return {
    tooltip: {
      formatter: (p: { data: { name: string; value: number[] } }) => {
        const [vx, vy, vs, vc] = p.data.value;
        return `${escapeHtml(relativeName(p.data.name, root))}<br/>${labelOf(choice.x)}: <b>${formatValue(vx)}</b><br/>${labelOf(choice.y)}: <b>${formatValue(vy)}</b><br/>${labelOf(choice.size)}: ${formatValue(vs)}${hasColour.value ? `<br/>${labelOf(choice.colour)}: ${formatValue(vc)}` : ''}`;
      }
    },
    ...(visualMap ? { visualMap } : {}),
    graphic: { type: 'group', left: 70, top: 0, silent: true, children: legendChildren },
    grid: { left: 70, right: 90, top: 64, bottom: 50 },
    xAxis: axis(choice.x, logs.x),
    yAxis: { ...axis(choice.y, logs.y), nameGap: 48, nameRotate: 90 },
    series: [{
      type: 'scatter',
      labelLayout: { hideOverlap: true },
      itemStyle: { color: css('--accent'), opacity: 0.8 },
      symbolSize: (value: number[]) => 8 + (22 * value[2]) / maxSize,
      markLine: { silent: true, symbol: 'none', lineStyle: { color: muted, type: 'dashed' }, data: lines },
      markArea: { silent: true, itemStyle: { color: css('--level-critical'), opacity: 0.07 }, data: areas },
      data: pts.map((p) => ({
        name: p.name,
        value: [p.x, p.y, p.size, p.colour],
        label: { show: named.has(p.name), position: 'right', color: css('--text'), formatter: relativeName(p.name, root) },
        ...(marked.value === p.name ? { itemStyle: frame } : {})
      }))
    }]
  };
});

// Click a point to mark it, click it again to unmark.
function onPoint(item: unknown) {
  const name = (item as { name?: string } | undefined)?.name;
  if (name && shown.value.some((p) => p.name === name)) {
    marked.value = marked.value === name ? undefined : name;
  }
}

function exportImage(kind: 'png' | 'svg') {
  const background = css('--surface') || '#ffffff';
  const url = kind === 'png' ? chart.value?.png(background) : chart.value?.svg(background);
  if (url) {
    const a = document.createElement('a');
    a.href = url;
    a.download = `scatter-${choice.x}-${choice.y}.${kind}`;
    a.click();
  }
}
</script>

<template>
  <div>
    <div class="controls">
      <section>
        <h4>Question</h4>
        <select v-model="preset" aria-label="Question" @change="applyPreset">
          <option v-for="p in model.presets" :key="p.id" :value="p.id">{{ p.label }}</option>
          <option :value="FREE">Free choice</option>
        </select>
      </section>
      <section v-for="a in FIRST_AXES" :key="a.id">
        <h4>{{ a.title }}</h4>
        <select v-model="choice[a.id]" :aria-label="a.title" @change="changed(a.id)">
          <option v-if="a.id === 'colour'" :value="NONE">None</option>
          <optgroup v-for="g in model.groups" :key="g" :label="g">
            <option v-for="q in model.metrics.filter((r) => r.group === g)" :key="q.key" :value="q.key">{{ labelOf(q.key) }}</option>
          </optgroup>
        </select>
        <label v-if="a.id === 'x' || a.id === 'y'" class="check"><input v-model="logs[a.id]" type="checkbox" /> Log scale</label>
      </section>
      <section>
        <h4>Show</h4>
        <select v-model="labels" aria-label="Names">
          <option value="top">Names: top 5</option>
          <option value="all">Names: all</option>
          <option value="none">Names: none</option>
        </select>
        <div class="checks">
        <label v-if="model.logicKinds" class="check" title="Leave out data classes, records, enums, interfaces and the like: their complexity and lack of cohesion come from generated or plain accessor methods">
          <input v-model="logicOnly" type="checkbox" /> Logic classes only
        </label>
        <label class="check" :title="linear ? 'Least squares line through the points shown' : 'A trend line needs two linear axes'">
          <input v-model="showTrend" type="checkbox" :disabled="!linear" /> Trend line
        </label>
        </div>
      </section>
      <section>
        <h4>Export</h4>
        <div class="buttons">
          <button type="button" title="Save the scatter plot as a bitmap image" @click="exportImage('png')">PNG</button>
          <button type="button" title="Save the scatter plot as a vector image" @click="exportImage('svg')">SVG</button>
        </div>
      </section>
      <section v-for="a in LAST_AXES" :key="a.id">
        <h4>{{ a.title }}</h4>
        <select v-model="choice[a.id]" :aria-label="a.title" @change="changed(a.id)">
          <option v-if="a.id === 'colour'" :value="NONE">None</option>
          <optgroup v-for="g in model.groups" :key="g" :label="g">
            <option v-for="q in model.metrics.filter((r) => r.group === g)" :key="q.key" :value="q.key">{{ labelOf(q.key) }}</option>
          </optgroup>
        </select>
        <label v-if="a.id === 'x' || a.id === 'y'" class="check"><input v-model="logs[a.id]" type="checkbox" /> Log scale</label>
      </section>
    </div>
    <p v-if="note" class="muted note">{{ note }}</p>
    <p class="marked">
      <template v-if="markedPoint">
        <b>{{ relativeName(markedPoint.name, root) }}</b>: {{ labelOf(choice.x) }} <b>{{ formatValue(markedPoint.x) }}</b>, {{ labelOf(choice.y) }} <b>{{ formatValue(markedPoint.y) }}</b>, {{ labelOf(choice.size) }} <b>{{ formatValue(markedPoint.size) }}</b><template v-if="hasColour">, {{ labelOf(choice.colour) }} <b>{{ formatValue(markedPoint.colour) }}</b></template>
        <button type="button" @click="marked = undefined">Unmark</button>
      </template>
      <span v-else class="muted">Click a {{ singular }} to mark it. Filter the {{ singular }} table to see fewer points.</span>
    </p>
    <EChart ref="chart" :option="option" height="calc(100vh - 340px)" @point="onPoint" />
  </div>
</template>

<style scoped>
.controls { display: grid; grid-template-columns: repeat(4, 1fr); gap: var(--space-2); margin-bottom: var(--space-2); }
.controls section:first-child { grid-column: span 2; }
.controls section { display: flex; flex-direction: column; gap: var(--space-1); padding: var(--space-2) var(--space-3); background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius); }
@media (max-width: 1000px) { .controls { grid-template-columns: repeat(2, 1fr); } }
h4 { margin: 0; color: var(--text-muted); font-size: var(--fs-2); font-weight: 600; }
select { width: 100%; font: inherit; background: var(--surface); color: var(--text); border: 1px solid var(--border-strong); border-radius: var(--radius); padding: var(--space-1) var(--space-2); }
.buttons { display: flex; gap: var(--space-2); }
.checks { display: flex; flex-wrap: wrap; gap: var(--space-1) var(--space-3); }
.check { display: inline-flex; gap: var(--space-1); align-items: center; }
.note { margin: 0 0 var(--space-1); }
.marked { margin: 0 0 var(--space-2); min-height: 1.8em; display: flex; align-items: center; gap: var(--space-2); }
</style>
