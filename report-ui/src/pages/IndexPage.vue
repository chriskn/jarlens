<script setup lang="ts">
import BarList, { type BarItem } from '../components/BarList.vue';
import DistributionHistograms from '../components/DistributionHistograms.vue';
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
interface Distribution { n: number; lowN: boolean; p50: { value: number }; p75: { value: number }; p90: { value: number }; max: number; limit: number | null; shareAbove: number | null; histogram?: number[] }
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
  distributions: { confidence: number; minN: number; bins: { from: number; to: number | null }[]; class: Record<string, Distribution>; method: Record<string, Distribution> };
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

const byType: BarItem[] = Object.entries(s?.violationsByType ?? {}).sort((a, b) => b[1] - a[1]).map(([name, value]) => ({
  label: TYPE_LABEL[name] ?? name, value, href: link('violations', { type: name })
}));
const byKind = Object.entries(s?.classesByKind ?? {}).sort((a, b) => b[1] - a[1]).map(([name, value]) => ({ name, value }));
const css = (name: string) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();
// the kinds of classes as shares of one whole; muted tones, the label carries the meaning
const KIND_TONES = ['#6b8296', '#8da3b5', '#a9bac8', '#4f6578', '#c5d1db', '#3f5163', '#dfe6ec', '#2d3b49'];
const kindChart = {
  tooltip: { trigger: 'item', formatter: '{b}: {c} ({d} %)' },
  legend: { orient: 'vertical', right: 0, top: 'middle', textStyle: { color: css('--text') }, formatter: (name: string) => `${name}  ${s?.classesByKind[name] ?? ''}` },
  series: [{
    type: 'pie', radius: ['48%', '78%'], center: ['34%', '50%'], avoidLabelOverlap: true, label: { show: false },
    itemStyle: { borderColor: css('--surface'), borderWidth: 2 },
    data: byKind.map((k, i) => ({ ...k, itemStyle: { color: KIND_TONES[i % KIND_TONES.length] } }))
  }]
};
const SEVERITY_COLOR: Record<string, string> = {
  CRITICAL: css('--level-critical'), HIGH: css('--level-high'), MEDIUM: css('--level-medium'), LOW: css('--level-low')
};
const severityChart = {
  tooltip: { trigger: 'item', formatter: '{b}: {c} ({d} %)' },
  legend: { orient: 'vertical', right: 0, top: 'middle', textStyle: { color: css('--text') }, formatter: (name: string) => `${name}  ${s?.violationsBySeverity[name] ?? ''}` },
  series: [{
    type: 'pie', radius: ['48%', '78%'], center: ['34%', '50%'], label: { show: false },
    itemStyle: { borderColor: css('--surface'), borderWidth: 2 },
    data: Object.entries(s?.violationsBySeverity ?? {}).map(([name, value]) => ({ name, value, itemStyle: { color: SEVERITY_COLOR[name] } }))
  }]
};
const openSeverity = (name: string) => { if (name in SEVERITY_LEVEL) window.location.href = link('violations', { severity: name }); };
const TILES = s ? [
  { value: s.size.packages, label: 'packages', href: link('metrics') + '#packages' },
  { value: s.size.classes, label: 'classes', href: link('metrics') + '#classes' },
  { value: s.size.methods, label: 'methods', href: link('metrics') + '#methods' },
  { value: s.size.instructions, label: 'instructions' },
  { value: s.classes.generatedMethods, label: 'generated methods', note: 'created by the compiler, not written (lambdas, accessors, bridges)' },
  { value: s.classes.frameworkInstantiated, label: 'classes created by a framework', note: 'services, SPI factories, beans or classes with a DI, JAX-RS, JPA or serialisation annotation; not unused' }
] : [];
// two columns: what was analysed, and what was left out and which rules applied
const META_LEFT: [string, string][] = s ? [
  ['JAR', s.provenance.jar],
  ['Analysed', formatTime(s.provenance.analysisDate)],
  ['JarLens version', s.provenance.jarlensVersion],
  ['Root package', s.provenance.rootPackage || '(none)'],
  ['Nested classes merged', s.provenance.mergeNested ? 'yes' : 'no']
] : [];
const META_RIGHT: [string, string][] = s ? [
  ['Excluded packages', s.provenance.excludedPackages.join(', ') || 'none'],
  ['Excluded classes', s.provenance.excludedClassPatterns.join(', ') || 'none'],
  ['Thresholds', s.provenance.thresholdsFile ? `from the file ${s.provenance.thresholdsFile}` : `defaults of JarLens ${s.provenance.jarlensVersion}`],
  ['Classes excluded', String(s.provenance.excludedClasses)],
  ['Classes skipped', String(s.provenance.skippedClasses)]
] : [];
const tangleBar = (label: string, percent: number, kind: 'package' | 'class'): BarItem[] =>
  [{ label, value: Math.round(percent * 10) / 10, level: tangleLevel(kind, percent) }];
const packageTangles = s ? tangleBar('Packages in tangles', s.judgmentInputs.packageComponentPercent as number, 'package') : [];
const classTangles = s ? tangleBar('Classes in tangles', s.judgmentInputs.classTanglePercent as number, 'class') : [];
// the same three figures for packages and for classes, side by side
const TANGLE_ROWS: [string, string, string, string][] = s ? [
  ['Tangles', String(s.judgmentInputs.packageComponents), 'Tangles', String(s.judgmentInputs.classComponents)],
  ['Largest tangle', `${s.judgmentInputs.largestComponent} packages`, 'Largest tangle', `${s.judgmentInputs.largestClassComponent} classes`],
  ['Tangles that are a package with its sub-packages', String(s.judgmentInputs.parentChildOnly), 'Tangles of an outer class with its nested classes', String(s.judgmentInputs.nestedOnlyClassComponents)]
] : [];

// The raw count of a judgment input, and what is left after the suppression rules.
const counted = Object.entries(s?.judgmentInputs ?? {}).filter(([, v]) => typeof v === 'object') as [string, { raw: number; afterFilter: number }][];
const COUNTED_LABEL: Record<string, string> = {
  unstablePackages: 'Unstable packages', godClasses: 'God classes', highCouplingClasses: 'Highly coupled classes',
  complexMethods: 'Complex methods', lowCohesionClasses: 'Low cohesion classes'
};
// the 2x2 grid: the coupling metrics in the first row, complexity in the second
const dist = s ? [
  { name: 'class ce', d: s.distributions.class.ce },
  { name: 'class cbo', d: s.distributions.class.cbo },
  { name: 'class wmc', d: s.distributions.class.wmc },
  { name: 'method cc', d: s.distributions.method.cc }
] : [];

const col = (key: string, label: string, extra: Partial<RankedColumn> = {}): RankedColumn => ({ key, label, ...extra });
const COLUMNS = {
  topMethods: [col('class', 'Class', { link: { page: 'metrics', param: 'class' } }), col('name', 'Method'), col('cyclomaticComplexity', 'Complexity', { numeric: true }), col('instructions', 'Instructions', { numeric: true })],
  largestClasses: [col('class', 'Class', { link: { page: 'metrics', param: 'class' } }), col('kind', 'Kind'), col('wmc', 'Complexity', { numeric: true }), col('cbo', 'Coupling', { numeric: true }), col('lcom4', 'Lack of cohesion', { numeric: true })],
  cycleHubs: [col('package', 'Package', { link: { page: 'metrics', param: 'pkg' } }), col('cycles', 'Cycles', { numeric: true }), col('ca', 'Ca', { numeric: true }), col('ce', 'Ce', { numeric: true })],
  zoneOfPain: [col('package', 'Package', { link: { page: 'metrics', param: 'pkg' } }), col('distance', 'Distance', { numeric: true }), col('ca', 'Ca', { numeric: true }), col('instability', 'Instability', { numeric: true }), col('abstractness', 'Abstractness', { numeric: true })],
  riskHotspots: [col('class', 'Class', { link: { page: 'metrics', param: 'class' } }), col('priority', 'Priority', { numeric: true }), col('wmc', 'Complexity', { numeric: true }), col('ca', 'Ca', { numeric: true }), col('inTangle', 'In tangle')],
  mostDependent: [col('package', 'Package', { link: { page: 'metrics', param: 'pkg' } }), col('ce', 'Ce', { numeric: true }), col('ca', 'Ca', { numeric: true }), col('cycles', 'Cycles', { numeric: true })]
};
const HELP = [
  'The summary reads from the top down: what was analysed, the four health scores and how they add up (Scoring explains each point), the size of the JAR, what was found, how the values of this JAR are spread, and where to start reading.',
  'The distributions show how the values of this JAR are spread, to judge a single value against the rest.',
  'The tiles and numbers link to the page that has the detail: the size tiles to the tables of Metrics, the violations to the Violations table, the health scores to Scoring.',
  'Where to start lists the places most worth a look, each by its own measure; the definition under each list says how it is ordered and filtered, with the limits of this run.'
];
const firstRanks = (list: List, n: number) => list.slice(0, n);
</script>

<template>
  <Layout page="index" title="Summary" :error="loaded.error" :help="HELP">
    <template v-if="data && s">
      <!-- What was analysed -->
      <section class="provenance">
        <div class="meta">
          <dl v-for="(column, i) in [META_LEFT, META_RIGHT]" :key="i">
            <div v-for="[what, value] in column" :key="what"><dt>{{ what }}:</dt><dd :class="{ mono: what === 'JAR' || what === 'Root package' }">{{ value }}</dd></div>
          </dl>
        </div>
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
          <component :is="t.href ? 'a' : 'div'" v-for="t in TILES" :key="t.label" :href="t.href" :class="['panel', 'stat', { linked: t.href }]" :title="t.note">
            <h3>{{ t.label }}</h3>
            <div class="kpi">{{ t.value.toLocaleString('en') }}</div>
          </component>
        </div>
        <section class="panel"><h3>Classes by kind</h3><EChart :option="kindChart" height="260px" /></section>
      </div>

      <!-- Findings -->
      <h2>Findings</h2>
      <div class="cols equal">
        <section class="panel">
          <h3><a :href="link('violations')">{{ s.violations.total }} violations</a> by severity</h3>
          <EChart :option="severityChart" height="200px" @pick="openSeverity" />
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
        <div class="tangles">
          <h4>Packages</h4><h4>Classes</h4>
          <BarList :items="packageTangles" :max="100" unit=" %" />
          <BarList :items="classTangles" :max="100" unit=" %" />
          <template v-for="[pl, pv, cl, cv] in TANGLE_ROWS" :key="pl">
            <div class="fig"><span>{{ pl }}</span><span>{{ pv }}</span></div>
            <div class="fig"><span>{{ cl }}</span><span>{{ cv }}</span></div>
          </template>
        </div>
      </section>

      <!-- Is it normal -->
      <h2>Distribution of key metrics</h2>
      <section class="panel">
        <p class="muted small">
          Percentiles over the classes (the logic kinds) and methods, to judge a value against the rest of this JAR. {{ Math.round(s.distributions.confidence * 100) }} %
          intervals; with fewer than {{ s.distributions.minN }} entities the numbers are weak.
        </p>
        <p class="muted small">The median (p50) of the method complexity is not reported: most methods are trivial, so it says nothing about the complex ones.</p>
        <DistributionHistograms :items="dist" :bins="s.distributions.bins" />
        <details class="numbers-table">
          <summary class="muted">The numbers</summary>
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
        </details>
      </section>

      <!-- Where to start -->
      <h2>Where to start</h2>
      <div class="lists">
        <RankedTable title="Risk hotspots" note="Classes that are complex and much used: the priority is the complexity (WMC) times (1 + Ca), so a change here reaches many classes. A class in a class tangle counts more; the factor is in How this list is made." :columns="COLUMNS.riskHotspots" :rows="firstRanks(s.riskHotspots, 5)" :definition="s.listDefinitions.riskHotspots" />
        <RankedTable title="Packages in most cycles" :columns="COLUMNS.cycleHubs" :rows="firstRanks(s.cycleHubs, 5)" :definition="s.listDefinitions.cycleHubs" />
        <RankedTable title="Zone of pain" :columns="COLUMNS.zoneOfPain" :rows="firstRanks(s.zoneOfPain, 5)" :definition="s.listDefinitions.zoneOfPain" />
        <RankedTable title="Packages with most dependencies" :columns="COLUMNS.mostDependent" :rows="firstRanks(s.mostDependent, 5)" :definition="s.listDefinitions.mostDependent" />
        <RankedTable title="Largest classes" :columns="COLUMNS.largestClasses" :rows="firstRanks(s.largestClasses, 5)" :definition="s.listDefinitions.largestClasses" />
        <RankedTable title="Most complex methods" :columns="COLUMNS.topMethods" :rows="firstRanks(s.topMethods, 5)" :definition="s.listDefinitions.topMethods" />
      </div>
      <p class="muted small">Each list shows its first five entries; <a :href="link('metrics')">Metrics</a> has every row, <a :href="link('review')">Review candidates</a> the classes to read first.</p>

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
.meta { display: grid; grid-template-columns: repeat(auto-fit, minmax(340px, 1fr)); gap: var(--space-1) var(--space-5, 32px); }
.provenance dl { margin: 0; display: grid; gap: 2px; align-content: start; }
.tangles { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: var(--space-2) var(--space-5, 32px); }
.tangles h4 { margin: 0; font-size: var(--fs-2); }
.fig { display: flex; justify-content: space-between; gap: var(--space-2); }
.fig span:last-child { font-variant-numeric: tabular-nums; white-space: nowrap; }
@media (max-width: 700px) { .tangles { grid-template-columns: minmax(0, 1fr); } }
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
.stat { display: flex; flex-direction: column; text-decoration: none; color: inherit; }
.stat .kpi { margin: auto 0; padding: var(--space-2) 0; }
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
.numbers-table { margin-top: var(--space-3); }
</style>
