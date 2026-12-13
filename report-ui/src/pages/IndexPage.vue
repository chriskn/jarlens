<script setup lang="ts">
import type { HelpBlock } from '../help';
import { count, plural } from '../format';
import { labelOf } from '../labels';
import { TYPE_LABEL } from '../violationsModel';
import BarList, { type BarItem } from '../components/BarList.vue';
import DistributionHistograms from '../components/DistributionHistograms.vue';
import EChart from '../components/EChart.vue';
import Layout from '../components/Layout.vue';
import HotspotBars from '../components/HotspotBars.vue';
import HotspotFigures from '../components/HotspotFigures.vue';
import { guard, loadFile } from '../data/loader';
import { gradeLevel, severityName } from '../levels';
import { percentileRows, tangleLevel } from '../summary';
import { link } from '../links';
import { overviewOf, wholeJar } from '../hotspotOverview';
import { rootPackage } from '../cells';
import { formatTime } from '../time';

type Count = number | { raw: number; afterFilter: number };
type List = Record<string, unknown>[];
interface ReviewCandidateRow { rank: number; class: string; impact: number; wmc: number; ca: number; lcom4: number; topMethod: { name: string; cyclomaticComplexity: number } | null }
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
  worstSeverityByType: Record<string, string>;
  violationsBySeverity: Record<string, number>;
  classesByKind: Record<string, number>;
  classes: Record<string, number>;
  topMethods: List; dominantMethod: ReviewCandidateRow[]; broadClasses: ReviewCandidateRow[]; cycleHubs: List; zoneOfPain: List; complexAndWidelyUsed: List; mostDependent: List;
  distributions: { confidence: number; minN: number; bins: { from: number; to: number | null }[]; class: Record<string, Distribution>; method: Record<string, Distribution> };
  listDefinitions: Record<string, { order: string; filter: string }>;
}
interface ScoredInput { id: string; matched: number; bands: { rule: string; points: number }[] }
interface Scoring {
  overall: { score: number; grade: string };
  gradeBands: { label: string }[];
  components: { id: string; title: string; score: number; grade: string; inputs: ScoredInput[] }[];
}

const loaded = guard(() => ({ summary: loadFile('summary') as unknown as Summary, scoring: loadFile('scoring') as unknown as Scoring }));
const data = loaded.value;
const s = data?.summary;

const SEVERITY_LEVEL: Record<string, string> = { CRITICAL: 'critical', HIGH: 'high', MEDIUM: 'medium', LOW: 'low' };

const byType: BarItem[] = Object.entries(s?.violationsByType ?? {}).sort((a, b) => b[1] - a[1]).map(([name, value]) => ({
  label: TYPE_LABEL[name] ?? name, value, href: link('violations', { type: name })
}));
const byKind = Object.entries(s?.classesByKind ?? {}).sort((a, b) => b[1] - a[1]).map(([name, value]) => ({ name, value }));
const css = (name: string) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();
// the kinds of classes as shares of one whole; muted tones, the label carries the meaning
const KIND_TONES = ['#6b8296', '#8da3b5', '#a9bac8', '#4f6578', '#c5d1db', '#3f5163', '#dfe6ec', '#2d3b49'];
const kindChart = {
  tooltip: { trigger: 'item', formatter: '{b}: {c} ({d}%)' },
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
  tooltip: { trigger: 'item', formatter: '{b}: {c} ({d}%)' },
  series: [{
    type: 'pie', radius: ['48%', '78%'], center: ['50%', '50%'], label: { show: false },
    itemStyle: { borderColor: css('--surface'), borderWidth: 2 },
    data: Object.entries(s?.violationsBySeverity ?? {}).map(([name, value]) => ({ name: severityName(name), key: name, value, itemStyle: { color: SEVERITY_COLOR[name] } }))
  }]
};
const openSeverity = (name: string) => { if (name in SEVERITY_LEVEL) window.location.href = link('violations', { severity: name }); };
const TILES = s ? [
  { value: s.size.packages, label: 'Packages', href: link('metrics') + '#packages' },
  { value: s.size.classes, label: 'Classes', href: link('metrics') + '#classes' },
  { value: s.size.methods, label: 'Methods', href: link('metrics') + '#methods' },
  { value: s.size.instructions, label: 'Instructions' },
  { value: s.classes.generatedMethods, label: 'Generated methods', note: 'Written by the compiler: bridge and other synthetic methods, data class and record members (componentN, copy, equals, hashCode, toString), enum values and valueOf. Lambda bodies are code of the class and not counted.' },
  { value: s.classes.frameworkInstantiated, label: 'Classes created by a framework', note: 'Services, SPI factories, beans and classes with a DI, JAX-RS, JPA or serialisation annotation. A framework uses them, so Ca = 0 does not mean unused.' }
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
  ['Excluded class patterns', s.provenance.excludedClassPatterns.join(', ') || 'none'],
  ['Thresholds', s.provenance.thresholdsFile ? `from the file ${s.provenance.thresholdsFile}` : `defaults of JarLens ${s.provenance.jarlensVersion}`],
  ['Classes excluded by the patterns', count(s.provenance.excludedClasses)],
  ['Classes not readable', count(s.provenance.skippedClasses)]
] : [];
// a tangle bar takes the colour of the band its share falls in for the health points of the run (scoring.js)
const tangleBar = (label: string, percent: number, inputId: string): BarItem[] => [{
  label,
  value: Math.round(percent * 10) / 10,
  level: tangleLevel(data?.scoring.components.flatMap((c) => c.inputs).find((input) => input.id === inputId))
}];
// the tangles of packages and of classes, added up for the header
const tangleTotal = s ? Number(s.judgmentInputs.packageTangles) + Number(s.judgmentInputs.classTangles) : 0;
const packageTangles = s ? tangleBar('Packages in tangles', s.judgmentInputs.packageTanglePercentWithoutParentChild as number, 'jarPackageTanglePercentWithoutParentChild') : [];
const classTangles = s ? tangleBar('Classes in tangles', s.judgmentInputs.classTanglePercent as number, 'jarClassTanglePercent') : [];
// the same three figures for packages and for classes, side by side
const TANGLE_ROWS: [string, string, string, string][] = s ? [
  ['Tangles', count(Number(s.judgmentInputs.packageTangles)), 'Tangles', count(Number(s.judgmentInputs.classTangles))],
  ['Largest tangle', plural(Number(s.judgmentInputs.largestPackageTangle), 'package', 'packages'), 'Largest tangle', plural(Number(s.judgmentInputs.largestClassTangle), 'class', 'classes')],
  ['Tangles of a package with only its sub-packages', count(Number(s.judgmentInputs.packageParentChildOnlyTangles)), 'Tangles of a class with only its nested classes', count(Number(s.judgmentInputs.nestedOnlyClassTangles))]
] : [];

// the 2x2 grid: the coupling metrics in the first row, complexity in the second
const dist = s ? [
  { name: `Classes: ${labelOf('ce')}`, noun: 'classes', d: s.distributions.class.ce },
  { name: `Classes: ${labelOf('cbo')}`, noun: 'classes', d: s.distributions.class.cbo },
  { name: `Classes: ${labelOf('wmc')}`, noun: 'classes', d: s.distributions.class.wmc },
  { name: `Methods: ${labelOf('cyclomaticComplexity')}`, noun: 'methods', d: s.distributions.method.cc }
] : [];

const HELP: HelpBlock[] = [
  {
    heading: 'What the page shows',
    text: 'The summary reads from the top down: what was analysed, the health scores, the size, the tangles, the hotspots, the violations and the distributions of the key metrics. The tiles and numbers link to the page with the detail.'
  },
  {
    heading: 'Health',
    text: 'The four health scores each run from 0 to 100, and the overall score is their average. Scoring explains each point.'
  },
  {
    heading: 'Tangles',
    text: 'A tangle is a group of packages or classes that depend on each other in a cycle. The bars show the share of the code that sits in a tangle.'
  },
  {
    heading: 'Hotspots',
    text: 'Hotspots are the places most worth a look. Each list answers one question and ranks within this JAR, and it is a pointer, not a verdict. The definition under each list says how it is ordered and filtered, and the Hotspots page has the whole lists.'
  },
  {
    heading: 'Distributions',
    text: 'The distributions show how the values of this JAR are spread, so that a single value can be judged against the rest.'
  }
];
const { figures, subsystems } = overviewOf(s as unknown as Record<string, unknown> | undefined, rootPackage());
const jarBar = wholeJar(subsystems);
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
          <span :class="['chip', 'lv-' + gradeLevel(data.scoring.overall.grade, data.scoring.gradeBands)]">{{ data.scoring.overall.grade }}</span>
          <div class="kpi-label">overall health</div>
        </a>
        <a v-for="c in data.scoring.components" :key="c.id" class="card component" :href="link('scoring') + '#' + c.id">
          <div class="head"><strong>{{ c.title }}</strong><span :class="['chip', 'lv-' + gradeLevel(c.grade, data.scoring.gradeBands)]">{{ c.grade }}</span></div>
          <div class="kpi">{{ c.score }}<span class="muted unit"> / 100</span></div>
          <span class="track"><span :class="['fill', 'lvf-' + gradeLevel(c.grade, data.scoring.gradeBands)]" :style="{ width: c.score + '%' }" /></span>
        </a>
      </div>

      <!-- Size and kinds -->
      <h2>Size</h2>
      <div class="cols equal">
        <div class="stats">
          <component :is="t.href ? 'a' : 'div'" v-for="t in TILES" :key="t.label" :href="t.href" :class="['panel', 'stat', { linked: t.href }]" :title="t.note">
            <h3>{{ t.label }}</h3>
            <div class="kpi">{{ count(t.value) }}</div>
          </component>
        </div>
        <section class="panel"><h3>Classes by kind</h3><EChart :option="kindChart" height="260px" /></section>
      </div>

      <!-- Tangles -->
      <h2><a :href="link('tangles')">Tangles: {{ tangleTotal }}</a></h2>
      <section class="panel">
        <p class="muted small">Share of the code that sits in a tangle. A tangle of a package with only its sub-packages, or of a class with only its nested classes, is not counted.</p>
        <div class="tangles">
          <h4>Packages</h4><h4>Classes</h4>
          <BarList :items="packageTangles" :max="100" unit="%" />
          <BarList :items="classTangles" :max="100" unit="%" />
          <template v-for="[pl, pv, cl, cv] in TANGLE_ROWS" :key="pl">
            <div class="fig"><span>{{ pl }}</span><span>{{ pv }}</span></div>
            <div class="fig"><span>{{ cl }}</span><span>{{ cv }}</span></div>
          </template>
        </div>
      </section>

      <!-- Hotspots -->
      <h2 id="hotspots"><a :href="link('hotspots')">Hotspots: {{ jarBar[0]?.total ?? 0 }}</a></h2>
      <section class="panel">
        <HotspotFigures :figures="figures" />
        <h3>Where the hotspots lie</h3>
        <p class="muted small">The entries of all lists in the whole JAR.</p>
        <HotspotBars :subsystems="jarBar" />
      </section>

      <!-- Violations -->
      <h2><a :href="link('violations')">Violations: {{ s.violations.total }}</a></h2>
      <div class="cols equal">
        <section class="panel">
          <h3>Violations by type</h3>
          <BarList :items="byType" />
        </section>
        <section class="panel">
          <h3>Violations by severity</h3>
          <div class="severity">
            <EChart class="pie" :option="severityChart" height="220px" @pick="openSeverity" />
            <ul class="severity-legend">
              <li v-for="(count, name) in s.violationsBySeverity" :key="name">
                <a :href="link('violations', { severity: String(name) })"><span class="swatch" :style="{ background: SEVERITY_COLOR[name] }" />{{ severityName(String(name)) }}  {{ count }}</a>
              </li>
            </ul>
          </div>
        </section>
      </div>

      <!-- Is it normal -->
      <h2>Distribution of key metrics</h2>
      <section class="panel">
        <p class="muted small">Percentiles over the logic classes and methods</p>
        <DistributionHistograms :items="dist" :bins="s.distributions.bins" />
        <details class="numbers-table">
          <summary class="muted">Table of the percentiles</summary>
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
@media (max-width: 800px) { .stats { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
h3.sub { margin-top: var(--space-4); }
.overview { margin-top: var(--space-3); grid-template-columns: minmax(0, 4fr) minmax(0, 5fr); }
@media (max-width: 900px) { .overview { grid-template-columns: minmax(0, 1fr); } }
.overview h4 { margin: var(--space-3) 0 var(--space-1); font-size: var(--fs-2); }
.small { margin-top: 0; }
.plain { border-collapse: collapse; width: 100%; }
.plain td, .plain th { padding: var(--space-1) var(--space-2); border-bottom: 1px solid var(--border); text-align: left; }
.plain th { color: var(--text-muted); font-size: var(--fs-1); font-weight: 600; }
.plain tr > :first-child { padding-left: 0; }
.plain tr > :last-child { padding-right: 0; }
.num { text-align: right !important; font-variant-numeric: tabular-nums; }
.numbers-table { margin-top: var(--space-3); }
.severity { display: flex; align-items: center; gap: var(--space-3); }
.severity .pie { flex: 1 1 auto; min-width: 0; }
.severity-legend { list-style: none; margin: 0; padding: 0; display: grid; gap: var(--space-1); }
.severity-legend a { text-decoration: none; color: var(--text); white-space: nowrap; }
.severity-legend a:hover { color: var(--accent); }
.swatch { display: inline-block; width: 10px; height: 10px; border-radius: 2px; margin-right: var(--space-1); }
</style>
