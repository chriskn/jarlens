<script setup lang="ts">
import BarList, { type BarItem } from '../components/BarList.vue';
import Layout from '../components/Layout.vue';
import RankedTable, { type RankedColumn } from '../components/RankedTable.vue';
import { guard, loadFile } from '../data/loader';
import { gradeLevel, percentileRows, tangleLevel } from '../summary';
import { link } from '../links';

type Count = number | { raw: number; afterFilter: number };
type List = Record<string, unknown>[];
interface Distribution { n: number; lowN: boolean; p50: { value: number }; p75: { value: number }; p90: { value: number }; max: number; limit: number | null; shareAbove: number | null }
interface Summary {
  provenance: {
    jar: string; jarlensVersion: string; analysisDate: string; mergeNested: boolean; excludedPackages: string[]; excludedClassPatterns: string[];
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
const byKind: BarItem[] = Object.entries(s?.classesByKind ?? {}).sort((a, b) => b[1] - a[1]).map(([label, value]) => ({ label, value }));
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
const headline = s
  ? `Health ${data!.scoring.overall.score} of 100 (${data!.scoring.overall.grade}). ${s.violations.total} violations, ${s.violationsBySeverity.CRITICAL ?? 0} critical and ${s.violationsBySeverity.HIGH ?? 0} high; ` +
    `${s.judgmentInputs.packageComponents} package tangle${s.judgmentInputs.packageComponents === 1 ? '' : 's'} and ${s.judgmentInputs.classComponents} class tangle${s.judgmentInputs.classComponents === 1 ? '' : 's'}.`
  : '';
const firstRanks = (list: List, n: number) => list.slice(0, n);
</script>

<template>
  <Layout page="index" title="Summary" :error="loaded.error">
    <template v-if="data && s">
      <!-- The key statement -->
      <p class="lead">{{ headline }}</p>

      <!-- What was analysed -->
      <section class="provenance">
        <div>
          <code class="jar">{{ s.provenance.jar }}</code>
          <span class="muted"> analysed {{ s.provenance.analysisDate }} with JarLens {{ s.provenance.jarlensVersion }}</span>
        </div>
        <div class="muted opts">
          <span v-if="s.provenance.mergeNested">nested classes merged · </span>
          <span v-if="s.provenance.excludedPackages.length">excluded packages: {{ s.provenance.excludedPackages.join(', ') }} · </span>
          <span v-if="s.provenance.excludedClassPatterns.length">excluded classes: {{ s.provenance.excludedClassPatterns.join(', ') }} · </span>
          <span v-if="s.provenance.thresholdsFile">thresholds: <code>{{ s.provenance.thresholdsFile }}</code> · </span>
          {{ s.provenance.excludedClasses }} classes excluded, {{ s.provenance.skippedClasses }} skipped
        </div>
        <p v-for="warning in s.provenance.warnings" :key="warning" class="warn">{{ warning }}</p>
      </section>

      <!-- The verdict -->
      <h2>Health</h2>
      <div class="verdict">
        <a class="card overall" :href="link('scoring')" title="How the score is made">
          <div class="kpi">{{ data.scoring.overall.score }}</div>
          <span :class="['chip', 'grade-' + gradeLevel(data.scoring.overall.grade)]">{{ data.scoring.overall.grade }}</span>
          <div class="kpi-label">overall health</div>
        </a>
        <a v-for="c in data.scoring.components" :key="c.id" class="card component" :href="link('scoring') + '#' + c.id">
          <div class="head"><strong>{{ c.title }}</strong><span :class="['chip', 'grade-' + gradeLevel(c.grade)]">{{ c.grade }}</span></div>
          <div class="kpi">{{ c.score }}<span class="muted unit"> / 100</span></div>
          <span class="track"><span :class="['fill', 'lvl-' + gradeLevel(c.grade)]" :style="{ width: c.score + '%' }" /></span>
        </a>
      </div>

      <!-- Size and kinds -->
      <h2>Size</h2>
      <div class="cols">
        <div class="stats">
          <div v-for="(value, name) in s.size" :key="name" class="card stat"><div class="kpi">{{ value.toLocaleString('en') }}</div><div class="kpi-label">{{ name }}</div></div>
          <div class="card stat"><div class="kpi">{{ s.classes.generatedMethods }}</div><div class="kpi-label">generated methods</div></div>
          <div class="card stat"><div class="kpi">{{ s.classes.frameworkInstantiated }}</div><div class="kpi-label">framework instantiated</div></div>
        </div>
        <section class="panel"><h3>Classes by kind</h3><BarList :items="byKind" /></section>
      </div>

      <!-- Findings -->
      <h2>Findings</h2>
      <div class="cols">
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
      <div class="cols">
        <section class="panel">
          <h3><a :href="link('tangles')">Tangles</a></h3>
          <p class="muted small">Share of the code that sits in a cycle. Packages count without a package and its sub-packages, classes without an outer class and its nested classes.</p>
          <BarList :items="tangles" :max="100" unit=" %" />
        </section>
        <section class="panel">
          <h3>Tangle facts</h3>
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
        </section>
      </div>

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
.provenance { display: grid; gap: var(--space-1); padding: var(--space-3); background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius); }
.jar { font-size: var(--fs-3); }
.opts { font-size: var(--fs-1); }
.warn { color: var(--level-medium); margin: var(--space-1) 0 0; font-size: var(--fs-1); }
.verdict { display: grid; grid-template-columns: minmax(160px, 200px) repeat(auto-fit, minmax(176px, 1fr)); gap: var(--space-3); }
a.card { text-decoration: none; color: inherit; }
a.card:hover { border-color: var(--accent); background: var(--accent-bg); }
.overall { display: flex; flex-direction: column; align-items: center; justify-content: center; gap: var(--space-1); }
.head { display: flex; justify-content: space-between; align-items: center; gap: var(--space-2); }
.unit { font-size: var(--fs-2); font-weight: 400; }
.track { display: block; height: 8px; margin-top: var(--space-2); background: var(--data-track); border-radius: 2px; overflow: hidden; }
.fill { display: block; height: 100%; }
.lvl-ok { background: var(--level-ok); }
.lvl-low { background: var(--level-low); }
.lvl-medium { background: var(--level-medium); }
.lvl-critical { background: var(--level-critical); }
.chip.neutral { background: var(--bg-subtle); color: var(--text); font-weight: 400; margin: 0 var(--space-1) var(--space-1) 0; }
.grade-ok { background: var(--level-ok-bg); color: var(--level-ok); }
.grade-low { background: var(--level-low-bg); color: var(--level-low); }
.grade-medium { background: var(--level-medium-bg); color: var(--level-medium); }
.grade-critical { background: var(--level-critical-bg); color: var(--level-critical); }
.cols { display: grid; grid-template-columns: repeat(auto-fit, minmax(360px, 1fr)); gap: var(--space-3); align-items: start; }
.stats { display: grid; grid-template-columns: repeat(auto-fit, minmax(136px, 1fr)); gap: var(--space-3); }
.lists { display: grid; grid-template-columns: repeat(auto-fit, minmax(480px, 1fr)); gap: var(--space-3); align-items: start; }
h3.sub { margin-top: var(--space-4); }
.small { margin-top: 0; }
.plain { border-collapse: collapse; width: 100%; }
.plain td, .plain th { padding: var(--space-1) var(--space-2); border-bottom: 1px solid var(--border); text-align: left; }
.plain th { color: var(--text-muted); font-size: var(--fs-1); font-weight: 600; }
.plain tr > :first-child { padding-left: 0; }
.plain tr > :last-child { padding-right: 0; }
.num { text-align: right !important; font-variant-numeric: tabular-nums; }
</style>
