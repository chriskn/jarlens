<script setup lang="ts">
import DataGrid from '../components/DataGrid.vue';
import Layout from '../components/Layout.vue';
import { guard, loadFile, loadRows } from '../data/loader';
import { columnsFor } from '../grid';
import { link } from '../links';

interface ReviewCandidate {
  rank: number; class: string; package: string; kind: string; type: string; reasons: string[];
  topMethod: { name: string; cyclomaticComplexity: number; firstLine: number; maxLocals: number } | null;
  ca: number; cbo: number; lcom4: number; frameworkInstantiated: string[]; impact: number; wmc: number;
}
interface Summary {
  thresholds: Record<string, string>;
  reviewCandidates: ReviewCandidate[];
  reviewCandidateCounts: Record<string, number>;
  listDefinitions: { reviewCandidates: { order: string; filter: string } };
}

const COUNT_LABELS: Record<string, string> = {
  dominantMethod: 'dominant method', broad: 'broad', both: 'both', droppedByHotspotFilter: 'dropped by the hotspot filter'
};

// The violations of a class (total and per severity) are columns of classes.js: the candidates join to them by the class name.
const SEVERITY_KEYS = ['violationsCritical', 'violationsHigh', 'violationsMedium', 'violationsLow'] as const;
const loaded = guard(() => ({
  summary: loadFile('summary') as unknown as Summary,
  classes: new Map(loadRows('classes', 'classes').map((c) => [String(c.class), c]))
}));
const summary = loaded.value?.summary;
const classes = loaded.value?.classes;

// One flat row per candidate: the top method becomes columns, the lists become text.
const rows = (summary?.reviewCandidates ?? []).map((c) => {
  const place = classes?.get(c.class);
  return {
    package: c.package, class: c.class, topMethod: c.topMethod?.name ?? '',
    violations: Number(place?.violations ?? 0), ...Object.fromEntries(SEVERITY_KEYS.map((k) => [k, Number(place?.[k] ?? 0)])),
    type: c.type, impact: c.impact, reasons: c.reasons.join('; '),
    rank: c.rank, kind: c.kind, topMethodCc: c.topMethod?.cyclomaticComplexity ?? null, topMethodLine: c.topMethod?.firstLine ?? null,
    wmc: c.wmc, ca: c.ca, cbo: c.cbo, lcom4: c.lcom4, frameworkInstantiated: c.frameworkInstantiated.join('; ')
  };
});
const KEYS = ['package', 'class', 'topMethod', 'violations', ...SEVERITY_KEYS, 'type', 'impact', 'reasons', 'rank', 'kind', 'topMethodCc', 'topMethodLine', 'wmc', 'ca', 'cbo', 'lcom4', 'frameworkInstantiated'];
const violationLink = (r: Record<string, unknown>) => link('violations', { class: String(r.class) });
const columns = columnsFor(KEYS, rows, {
  file: 'classes',
  legendKeys: { ca: 'afferentCoupling' },
  describe: {
    topMethod: 'The most complex method of the class',
    type: 'Why the class is a candidate: a dominant method, a broad class, or both',
    impact: 'Complexity of the top method, weighted by the number of classes that use the class: the order of the dominant candidates',
    reasons: 'The values that made the class a candidate',
    rank: 'Place in the list of the candidates',
    topMethodCc: 'Cyclomatic complexity of the top method',
    topMethodLine: 'First line of the top method'
  },
  links: { class: { page: 'metrics', param: 'class' }, package: { page: 'metrics', param: 'pkg' } },
  hide: ['rank', 'kind', 'topMethodCc', 'topMethodLine', 'wmc', 'ca', 'cbo', 'lcom4', 'frameworkInstantiated', 'violationsMedium', 'violationsLow'],
  counts: Object.fromEntries(['violations', ...SEVERITY_KEYS].map((k) => [k, violationLink]))
});

// The explanation uses the limits of this run, not fixed numbers.
const t = (id: string) => summary?.thresholds[id] ?? '?';
const help = summary ? [
  'Review candidates are classes a person should read before anything else. The list is a pointer, not a verdict: nothing here is a violation by itself.',
  `A class is a candidate for one of two reasons. Dominant method: its most complex method has a cyclomatic complexity of ${t('reviewCandidates.maxMethodCc')} and is a hotspot. ` +
    `Broad: its weighted methods per class (WMC) are ${t('reviewCandidates.wmc')} and it has ${t('reviewCandidates.methodCount')} methods. A class can be both.`,
  `The hotspot filter decides what a hotspot is: the method needs a cyclomatic complexity of ${t('reviewCandidates.hotspotMethodCc')} and ${t('reviewCandidates.hotspotMaxLocals')} local variable slots. ` +
    'A long, flat switch has a high complexity but few local variables, so it is not a hotspot and its class is left out ("dropped by the hotspot filter" in the counts).',
  `Order: ${summary.listDefinitions.reviewCandidates.order}. Filter: ${summary.listDefinitions.reviewCandidates.filter}.`
] : [];
</script>

<template>
  <Layout page="review" title="Review candidates" :error="loaded.error" wide :help="help">
    <template v-if="summary">
      <p>
        Classes worth a look by a person:
        <span v-for="(count, name) in summary.reviewCandidateCounts" :key="name" class="chip count">{{ COUNT_LABELS[name] ?? name }} {{ count }}</span>
      </p>
      <DataGrid :rows="rows" :columns="columns" :groups="[['Findings', ['violations', ...SEVERITY_KEYS]]]" height="520px" empty="No review candidates found" />
    </template>
  </Layout>
</template>

<style scoped>
.chip { margin-right: var(--space-2); }
.count { background: var(--ag-header-bg); }
</style>
