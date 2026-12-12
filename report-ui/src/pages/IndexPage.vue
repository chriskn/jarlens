<script setup lang="ts">
import BarList, { type BarItem } from '../components/BarList.vue';
import EChart from '../components/EChart.vue';
import Layout from '../components/Layout.vue';
import RankedTable, { type RankedColumn } from '../components/RankedTable.vue';
import { guard, loadFile } from '../data/loader';
import { gradeLevel } from '../levels';
import { percentileRows, tangleLevel } from '../summary';
import { link } from '../links';
import { formatTime } from '../time';

type Count = number | { raw: number; afterFilter: number };
type List = Record<string, unknown>[];
interface Distribution { n: number; lowN: boolean; p50: { value: number }; p75: { value: number }; p90: { value: number }; max: number; limit: number | null; shareAbove: number | null }
interface Summary {
  provenance: {
    jar: string; jarlensVersion: string; analysisDate: string; rootPackage: string; mergeNested: boolean; excludedPackages: string[]; excludedClassPatterns: string[];
    frameworkAnnotationsFile: string | null; thresholdsFile: string | null; top: number; excludedClasses: number; skippedClasses: number; warnings: string[];
  };
  thresholds: Record<string, string>;
  size: Record<string, number>;
  health: Record<string, number>;
  judgmentInputs: Record<string, Count>;
  violations: { total: number };
  violationsByType: Record<string, number>;
  violationsBySeverity: Record<string, number>;
  classesByKind: Record<string, number>;
  classes: Record<string, number>;
  topMethods: List; largestClasses: List; reviewCandidates: List; cycleHubs: List; zoneOfPain: List; riskHotspots: List; mostDependent: List;
  reviewCandidateCounts: Record<string, number>;
  distributions: { confidence: number; minN: number; class: Record<string, Distribution>; method: Record<string, Distribution> };
  listDefinitions: Record<string, { order: string; filter: string }>;
}
interface Scoring { overall: { score: number; grade: string }; components: { id: string; title: string; score: number; grade: string }[] }

const loaded = guard(() => ({ summary: loadFile('summary') as unknown as Summary, scoring: loadFile('scoring') as unknown as Scoring }));
const data = loaded.value;
const s = data?.summary;

const SEVERITY_LEVEL: Record<string, string> = { CRITICAL: 'critical', HIGH: 'high', MEDIUM: 'medium', LOW: 'low' };
const TYPE_LABEL: Record<string, string> = {
  GOD_CLASS: 'God class', HIGH_COMPLEXITY_METHOD: 'Complex method', LOW_COHESION_CLASS: 'Low cohesion class', CIRCULAR_DEPENDENCY: 'Circular dependency',
  UNSTABLE_PACKAGE: 'Unstable package', HIGH_COUPLING_CLASS: 'Highly coupled class', HIGH_COUPLING_PACKAGE: 'Highly coupled package'
};
const COUNT_LABEL: Record<string, string> = { dominantMethod: 'dominant method', broad: 'broad', both: 'both', droppedByHotspotFilter: 'dropped by the hotspot filter' };

const bySeverity: BarItem[] = Object.entries(s?.violationsBySeverity ?? {}).map(([name, value]) => ({
  label: name, value, level: SEVERITY_LEVEL[name], href: link('violations', { severity: name })
}));
const byType: BarItem[] = Object.entries(s?.violationsByType ?? {}).sort((a, b) => b[1] - a[1]).map(([name, value]) => ({
  label: TYPE_LABEL[name] ?? name, value, href: link('violations', { type: name })
}));
const byKind = Object.entries(s?.classesByKind ?? {}).sort((a, b) => b[1] - a[1]).map(([name, value]) => ({ name, value }));
const css = (name: string) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();
// the kinds of classes as shares of one whole; muted tones, the label carries the meaning
const KIND_TONES = ['#6b8296', '#8da3b5', '#a9bac8', '#4f6578', '#c5d1db', '#3f5163', '#dfe6ec', '#2d3b49'];
const kindChart = {
  tooltip: { trigger: 'item', formatter: '{b}: {c} ({d} %)' },
  legend: { orient: 'vertical', right: 0, top: 'middle', textStyle: { color: css('--text') } },
  series: [{
    type: 'pie', radius: ['48%', '78%'], center: ['34%', '50%'], avoidLabelOverlap: true, label: { show: false },
    itemStyle: { borderColor: css('--surface'), borderWidth: 2 },
    data: byKind.map((k, i) => ({ ...k, itemStyle: { color: KIND_TONES[i % KIND_TONES.length] } }))
  }]
};
const TILES = s ? [
  { value: s.size.packages, label: 'packages', href: link('metrics') + '#packages' },
  { value: s.size.classes, label: 'classes', href: link('metrics') + '#classes' },
  { value: s.size.methods, label: 'methods', href: link('metrics') + '#methods' },
  { value: s.size.instructions, label: 'instructions' },
  { value: s.classes.generatedMethods, label: 'generated methods', note: 'created by the compiler, not written (lambdas, accessors, bridges)' },
  { value: s.classes.frameworkInstantiated, label: 'classes created by a framework', note: 'services, SPI factories, beans or classes with a DI, JAX-RS, JPA or serialisation annotation; not unused' }
] : [];
const META: [string, string][] = s ? [
  ['JAR', s.provenance.jar],
  ['Analysed', formatTime(s.provenance.analysisDate)],
  ['JarLens version', s.provenance.jarlensVersion],
  ['Root package', s.provenance.rootPackage || '(none)'],
  ['Nested classes merged', s.provenance.mergeNested ? 'yes' : 'no'],
  ['Excluded packages', s.provenance.excludedPackages.join(', ') || 'none'],
  ['Excluded classes', s.provenance.excludedClassPatterns.join(', ') || 'none'],
  ['Thresholds file', s.provenance.thresholdsFile ?? 'defaults'],
  ['Classes excluded', String(s.provenance.excludedClasses)],
  ['Classes skipped', String(s.provenance.skippedClasses)]
] : [];
const tangles: BarItem[] = s ? [
  { label: 'Packages in tangles', percent: s.judgmentInputs.packageComponentPercent as number, kind: 'package' as const },
  { label: 'Classes in tangles', percent: s.judgmentInputs.classTanglePercent as number, kind: 'class' as const }
].map((t) => ({ label: t.label, value: Math.round(t.percent * 10) / 10, level: tangleLevel(t.kind, t.percent) })) : [];

// The raw count of a judgment input, and what is left after the suppression rules.
const counted = Object.entries(s?.judgmentInputs ?? {}).filter(([, v]) => typeof v === 'object') as [string, { raw: number; afterFilter: number }][];
const COUNTED_LABEL: Record<string, string> = {
  unstablePackages: 'Unstable packages', godClasses: 'God classes', highCouplingClasses: 'Highly coupled classes',
  complexMethods: 'Complex methods', lowCohesionClasses: 'Low cohesion classes'
};
const dist = s ? [
  ...Object.entries(s.distributions.class).map(([k, d]) => ({ name: `class ${k}`, d })),
  ...Object.entries(s.distributions.method).map(([k, d]) => ({ name: `method ${k}`, d }))
] : [];

const col = (key: string, label: string, extra: Partial<RankedColumn> = {}): RankedColumn => ({ key, label, ...extra });
const COLUMNS = {
  topMethods: [col('class', 'Class', { link: { page: 'metrics', param: 'class' } }), col('name', 'Method'), col('cyclomaticComplexity', 'Complexity', { numeric: true }), col('instructions', 'Instructions', { numeric: true })],
  largestClasses: [col('class', 'Class', { link: { page: 'metrics', param: 'class' } }), col('kind', 'Kind'), col('wmc', 'Complexity', { numeric: true }), col('cbo', 'Coupling', { numeric: true }), col('lcom4', 'Lack of cohesion', { numeric: true })],
  cycleHubs: [col('package', 'Package', { link: { page: 'metrics', param: 'pkg' } }), col('cycles', 'Cycles', { numeric: true }), col('ca', 'Depended on by', { numeric: true }), col('ce', 'Depends on', { numeric: true })],
  zoneOfPain: [col('package', 'Package', { link: { page: 'metrics', param: 'pkg' } }), col('distance', 'Distance', { numeric: true }), col('ca', 'Depended on by', { numeric: true }), col('instability', 'Instability', { numeric: true }), col('abstractness', 'Abstractness', { numeric: true })],
  riskHotspots: [col('class', 'Class', { link: { page: 'metrics', param: 'class' } }), col('priority', 'Priority', { numeric: true }), col('wmc', 'Complexity', { numeric: true }), col('ca', 'Depended on by', { numeric: true }), col('inTangle', 'In tangle')],
  mostDependent: [col('package', 'Package', { link: { page: 'metrics', param: 'pkg' } }), col('ce', 'Depends on', { numeric: true }), col('ca', 'Depended on by', { numeric: true }), col('cycles', 'Cycles', { numeric: true })]
};
const HELP = [
  'The summary reads from the top down: what was analysed, the four health scores and how they add up (Scoring explains each point), the size of the JAR, what was found, and where to start reading.',
  'The tiles and numbers link to the page that has the detail: the size tiles to the tables of Metrics, the violations to the Violations table, the health scores to Scoring.',
  'Where to start lists the places most worth a look, each by its own measure; the definition under each list says how it is ordered and filtered, with the limits of this run. The distributions show how the values of this JAR are spread, to judge a single value against the rest.'
];
const firstRanks = (list: List, n: number) => list.slice(0, n);
</script>

<template>
  <Layout page="index" title="Summary" :error="loaded.error" :help="HELP">
    <template v-if="data && s">
      <!-- What was analysed -->
      <section class="provenance">
        <dl>
          <div v-for="[what, value] in META" :key="what"><dt>{{ what }}:</dt><dd :class="{ mono: what === 'JAR' || what === 'Root package' }">{{ value }}</dd></div>
        </dl>
        <p v-for="warning in s.provenance.warnings" :key="warning" class="warn">{{ warning }}</p>
      </section>

      <!-- The verdict -->
      <h2>Health</h2>
      <div class="verdict">
        <a class="card overall" :href="link('scoring')" title="How the score is made">
          <div class="kpi">{{ data.scoring.overall.score }}</div>
          <span :class="['chip', 'lv-' + gradeLevel(data.scoring.overall.grade)]">{{ data.scoring.overall.grade }}</span>
          <div class="kpi-label">overall health</div>
        </a>
        <a v-for="c in data.scoring.components" :key="c.id" class="card component" :href="link('scoring') + '#' + c.id">
          <div class="head"><strong>{{ c.title }}</strong><span :class="['chip', 'lv-' + gradeLevel(c.grade)]">{{ c.grade }}</span></div>
          <div class="kpi">{{ c.score }}<span class="muted unit"> / 100</span></div>
          <span class="track"><span :class="['fill', 'lvf-' + gradeLevel(c.grade)]" :style="{ width: c.score + '%' }" /></span>
        </a>
      </div>

      <!-- Size and kinds -->
      <h2>Size</h2>
      <div class="cols equal">
        <div class="stats">
          <component :is="t.href ? 'a' : 'div'" v-for="t in TILES" :key="t.label" :href="t.href" :class="['card', 'stat', { linked: t.href }]" :title="t.note">
            <div class="kpi">{{ t.value.toLocaleString('en') }}</div><div class="kpi-label">{{ t.label }}</div>
          </component>
        </div>
        <section class="panel"><h3>Classes by kind</h3><EChart :option="kindChart" height="260px" /></section>
      </div>

      <!-- Findings -->
      <h2>Findings</h2>
      <div class="cols equal">
        <section class="panel">
          <h3><a :href="link('violations')">{{ s.violations.total }} violations</a> by severity</h3>
          <BarList :items="bySeverity" />
          <h3 class="sub">by type</h3>
          <BarList :items="byType" />
        </section>
        <section class="panel">
          <h3>Raw and counted</h3>
          <p class="muted small">A violation that is expected for the kind of class stays in the list but is not counted in the score.</p>
          <table class="plain">
            <thead><tr><th>Finding</th><th class="num">Raw</th><th class="num">Counted</th></tr></thead>
            <tbody>
              <tr v-for="[key, v] in counted" :key="key"><td>{{ COUNTED_LABEL[key] ?? key }}</td><td class="num">{{ v.raw }}</td><td class="num">{{ v.afterFilter }}</td></tr>
            </tbody>
          </table>
          <h3 class="sub">Review candidates</h3>
          <p>
            <a :href="link('review')">{{ s.reviewCandidates.length }} classes shown</a>:
            <span v-for="(count, name) in s.reviewCandidateCounts" :key="name" class="chip neutral">{{ COUNT_LABEL[name] ?? name }} {{ count }}</span>
          </p>
        </section>
      </div>

      <!-- Structure -->
      <h2>Structure</h2>
      <section class="panel">
        <h3><a :href="link('tangles')">Tangles</a></h3>
        <p class="muted small">Share of the code that sits in a cycle. A package that only holds its own sub-packages, or a class that only holds its own nested classes, is not counted as a cycle.</p>
        <div class="cols">
          <BarList :items="tangles" :max="100" unit=" %" />
          <table class="plain">
            <tbody>
              <tr><td>Package tangles</td><td class="num">{{ s.judgmentInputs.packageComponents }}</td></tr>
              <tr><td>Largest package tangle</td><td class="num">{{ s.judgmentInputs.largestComponent }} packages</td></tr>
              <tr><td>Package tangles that are a package with its sub-packages</td><td class="num">{{ s.judgmentInputs.parentChildOnly }}</td></tr>
              <tr><td>Packages in a cycle</td><td class="num">{{ s.judgmentInputs.packagesInCycles }}</td></tr>
              <tr><td>Class tangles</td><td class="num">{{ s.judgmentInputs.classComponents }}</td></tr>
              <tr><td>Largest class tangle</td><td class="num">{{ s.judgmentInputs.largestClassComponent }} classes</td></tr>
              <tr><td>Class tangles of an outer class with its nested classes</td><td class="num">{{ s.judgmentInputs.nestedOnlyClassComponents }}</td></tr>
            </tbody>
          </table>
        </div>
      </section>

      <!-- Where to start -->
      <h2>Where to start</h2>
      <div class="lists">
        <RankedTable title="Risk hotspots" :columns="COLUMNS.riskHotspots" :rows="firstRanks(s.riskHotspots, 5)" :definition="s.listDefinitions.riskHotspots" />
        <RankedTable title="Most complex methods" :columns="COLUMNS.topMethods" :rows="firstRanks(s.topMethods, 5)" :definition="s.listDefinitions.topMethods" />
        <RankedTable title="Largest classes" :columns="COLUMNS.largestClasses" :rows="firstRanks(s.largestClasses, 5)" :definition="s.listDefinitions.largestClasses" />
        <RankedTable title="Packages in most cycles" :columns="COLUMNS.cycleHubs" :rows="firstRanks(s.cycleHubs, 5)" :definition="s.listDefinitions.cycleHubs" />
        <RankedTable title="Zone of pain" :columns="COLUMNS.zoneOfPain" :rows="firstRanks(s.zoneOfPain, 5)" :definition="s.listDefinitions.zoneOfPain" />
        <RankedTable title="Packages with most dependencies" :columns="COLUMNS.mostDependent" :rows="firstRanks(s.mostDependent, 5)" :definition="s.listDefinitions.mostDependent" />
      </div>
      <p class="muted small">Each list shows its first five entries; <a :href="link('metrics')">Metrics</a> has every row, <a :href="link('review')">Review candidates</a> the classes to read first.</p>

      <!-- Is it normal -->
      <h2>Distribution of key metrics</h2>
      <section class="panel">
        <p class="muted small">
          Percentiles over the classes (the logic kinds) and methods, to judge a value against the rest of this JAR. {{ Math.round(s.distributions.confidence * 100) }} %
          intervals; with fewer than {{ s.distributions.minN }} entities the numbers are weak.
        </p>
        <p class="muted small">The median (p50) of the method complexity is not reported: most methods are trivial, so it says nothing about the complex ones.</p>
        <table class="plain">
          <thead><tr><th>Metric</th><th class="num">n</th><th class="num">p50</th><th class="num">p75</th><th class="num">p90</th><th class="num">Max</th><th class="num">Limit</th><th class="num">Above limit</th></tr></thead>
          <tbody>
            <tr v-for="row in percentileRows(dist)" :key="row.name">
              <td>{{ row.name }} <span v-if="row.lowN" class="chip neutral">low n</span></td>
              <td class="num">{{ row.n }}</td><td class="num">{{ row.p50 }}</td><td class="num">{{ row.p75 }}</td><td class="num">{{ row.p90 }}</td>
              <td class="num">{{ row.max }}</td><td class="num">{{ row.limit }}</td><td class="num">{{ row.shareAbove }}</td>
            </tr>
          </tbody>
        </table>
      </section>

      <!-- Thresholds -->
      <h2>Thresholds in effect</h2>
      <p>
        <span v-for="(value, key) in s.thresholds" :key="key" class="chip neutral"><code>{{ key }}</code> {{ value }}</span>
      </p>
      <p class="muted small">The defaults, or those of <code>--thresholds</code>. <a :href="link('legend')">The Legend</a> explains the columns and rules; <a :href="link('scoring')">Scoring</a> the points.</p>
    </template>
  </Layout>
</template>

<style scoped>
.lead { font-size: var(--fs-3); margin-bottom: var(--space-3); }
.provenance { padding: var(--space-3); background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius); }
.provenance dl { margin: 0; display: grid; gap: 2px; }
.provenance dl > div { display: flex; gap: var(--space-2); }
.provenance dt { flex: 0 0 11em; color: var(--text-muted); }
.provenance dd { margin: 0; overflow-wrap: anywhere; }
.warn { color: var(--level-medium); margin: var(--space-1) 0 0; font-size: var(--fs-1); }
.verdict { display: grid; grid-template-columns: minmax(160px, 200px) repeat(auto-fit, minmax(176px, 1fr)); gap: var(--space-3); }
a.card { text-decoration: none; color: inherit; }
a.card:hover { border-color: var(--accent); background: var(--accent-bg); }
.overall { display: flex; flex-direction: column; align-items: center; justify-content: center; gap: var(--space-1); }
.head { display: flex; justify-content: space-between; align-items: center; gap: var(--space-2); }
.unit { font-size: var(--fs-2); font-weight: 400; }
.track { display: block; height: 8px; margin-top: var(--space-2); background: var(--data-track); border-radius: 2px; overflow: hidden; }
.fill { display: block; height: 100%; }
.chip.neutral { background: var(--bg-subtle); color: var(--text); font-weight: 400; margin: 0 var(--space-1) var(--space-1) 0; }
.cols { display: grid; grid-template-columns: repeat(auto-fit, minmax(360px, 1fr)); gap: var(--space-3); align-items: start; }
.cols.equal { align-items: stretch; }
.stats { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); grid-template-rows: repeat(2, 1fr); gap: var(--space-3); }
.stat { display: flex; flex-direction: column; justify-content: center; text-decoration: none; color: inherit; }
.stat.linked:hover { border-color: var(--accent); background: var(--accent-bg); }
.lists { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--space-3); }
@media (max-width: 800px) { .stats { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
h3.sub { margin-top: var(--space-4); }
.small { margin-top: 0; }
.plain { border-collapse: collapse; width: 100%; }
.plain td, .plain th { padding: var(--space-1) var(--space-2); border-bottom: 1px solid var(--border); text-align: left; }
.plain th { color: var(--text-muted); font-size: var(--fs-1); font-weight: 600; }
.plain tr > :first-child { padding-left: 0; }
.plain tr > :last-child { padding-right: 0; }
.num { text-align: right !important; font-variant-numeric: tabular-nums; }
</style>
