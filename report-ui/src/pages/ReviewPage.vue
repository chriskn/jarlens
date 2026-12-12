<script setup lang="ts">
import DataGrid from '../components/DataGrid.vue';
import Layout from '../components/Layout.vue';
import { guard, loadFile, loadRows } from '../data/loader';
import { columnsFor } from '../grid';
import { link } from '../links';
import { countViolations } from '../violationCounts';

interface ReviewCandidate {
  rank: number; class: string; package: string; kind: string; type: string; reasons: string[];
  topMethod: { name: string; cyclomaticComplexity: number; firstLine: number; maxLocals: number } | null;
  ca: number; cbo: number; lcom4: number; frameworkInstantiated: string[]; impact: number; wmc: number;
}
interface Summary {
  reviewCandidates: ReviewCandidate[];
  reviewCandidateCounts: Record<string, number>;
  listDefinitions: { reviewCandidates: { order: string; filter: string } };
}

const COUNT_LABELS: Record<string, string> = {
  dominantMethod: 'dominant method', broad: 'broad', both: 'both', droppedByHotspotFilter: 'dropped by the hotspot filter'
};

const loaded = guard(() => ({ summary: loadFile('summary') as unknown as Summary, counts: countViolations(loadRows('violations', 'violations')) }));
const summary = loaded.value?.summary;
const counts = loaded.value?.counts;

// One flat row per candidate: the top method becomes three columns, the lists become text.
const rows = (summary?.reviewCandidates ?? []).map((c) => ({
  rank: c.rank, class: c.class, package: c.package, kind: c.kind, type: c.type, violations: counts?.byClass.get(c.class) ?? 0,
  topMethod: c.topMethod?.name ?? '', topMethodCc: c.topMethod?.cyclomaticComplexity ?? null, topMethodLine: c.topMethod?.firstLine ?? null,
  impact: c.impact, wmc: c.wmc, ca: c.ca, cbo: c.cbo, lcom4: c.lcom4,
  reasons: c.reasons.join('; '), frameworkInstantiated: c.frameworkInstantiated.join('; ')
}));
const columns = columnsFor(
  ['rank', 'class', 'violations', 'package', 'kind', 'type', 'topMethod', 'topMethodCc', 'topMethodLine', 'impact', 'wmc', 'ca', 'cbo', 'lcom4', 'reasons', 'frameworkInstantiated'],
  rows,
  { links: { class: { page: 'metrics', param: 'class' }, package: { page: 'metrics', param: 'pkg' } }, hide: ['topMethodLine', 'frameworkInstantiated'], counts: { violations: (r) => link('violations', { class: String(r.class) }) } }
);
</script>

<template>
  <Layout page="review" title="Review candidates" :error="loaded.error">
    <template v-if="summary">
      <p>
        Classes worth a look by a person:
        <span v-for="(count, name) in summary.reviewCandidateCounts" :key="name" class="chip count">{{ COUNT_LABELS[name] ?? name }} {{ count }}</span>
      </p>
      <p class="muted">
        <strong>Order:</strong> {{ summary.listDefinitions.reviewCandidates.order }}<br />
        <strong>Filter:</strong> {{ summary.listDefinitions.reviewCandidates.filter }}
      </p>
      <DataGrid :rows="rows" :columns="columns" height="520px" empty="No review candidates found" />
    </template>
  </Layout>
</template>

<style scoped>
.chip { margin-right: var(--space-2); }
.count { background: var(--ag-header-bg); }
</style>
