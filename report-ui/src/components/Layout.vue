<script setup lang="ts">
import { link, type Page } from '../links';
import ErrorBox from './ErrorBox.vue';

defineProps<{ page: Page; title: string; error?: string }>();

// The sidebar groups the pages: what the tool found, the metrics, the structure of the dependencies.
const SECTIONS: { title?: string; pages: { page: Page; label: string }[] }[] = [
  { pages: [{ page: 'index', label: 'Summary' }, { page: 'scoring', label: 'Scoring' }] },
  { title: 'Findings', pages: [{ page: 'violations', label: 'Violations' }, { page: 'review', label: 'Review candidates' }] },
  { pages: [{ page: 'metrics', label: 'Metrics' }] },
  { title: 'Structure', pages: [{ page: 'tangles', label: 'Tangles' }, { page: 'graph', label: 'Graph' }] },
  { pages: [{ page: 'legend', label: 'Legend' }] }
];
</script>

<template>
  <div class="shell">
    <nav class="nav" aria-label="Report pages">
      <strong class="brand">JarLens</strong>
      <div v-for="(section, i) in SECTIONS" :key="i" class="section">
        <div v-if="section.title" class="section-title">{{ section.title }}</div>
        <a
          v-for="entry in section.pages"
          :key="entry.page"
          :href="link(entry.page)"
          :class="{ current: entry.page === page, sub: section.title }"
          :aria-current="entry.page === page ? 'page' : undefined"
        >{{ entry.label }}</a>
      </div>
    </nav>
    <main class="main">
      <header class="page-head"><h1>{{ title }}</h1></header>
      <div class="content">
        <ErrorBox v-if="error" :message="error" />
        <slot v-else />
      </div>
    </main>
  </div>
</template>

<style scoped>
.shell { display: flex; min-height: 100vh; }
.nav { flex: 0 0 208px; display: flex; flex-direction: column; padding: var(--space-3) var(--space-2); background: var(--surface); border-right: 1px solid var(--border-strong); position: sticky; top: 0; align-self: flex-start; height: 100vh; overflow-y: auto; }
.brand { padding: 0 var(--space-2) var(--space-2); font-size: var(--fs-3); }
.section { display: flex; flex-direction: column; }
.section-title { padding: var(--space-3) var(--space-2) var(--space-1); font-size: var(--fs-1); font-weight: 600; text-transform: uppercase; letter-spacing: 0.04em; color: var(--text-muted); }
.nav a { text-decoration: none; color: var(--text-muted); padding: 6px var(--space-2); border-left: 2px solid transparent; }
.nav a.sub { padding-left: var(--space-3); }
.nav a:hover { color: var(--text); background: var(--ag-hover); }
.nav a.current { color: var(--accent); font-weight: 600; border-left-color: var(--accent); background: var(--accent-bg); }
.main { flex: 1; min-width: 0; }
.page-head { background: var(--surface); border-bottom: 1px solid var(--border-strong); padding: var(--space-3) var(--space-5); }
.page-head h1 { margin: 0; }
.content { padding: var(--space-4) var(--space-5) var(--space-5); max-width: 1560px; }
@media (max-width: 700px) { .nav { flex-basis: 128px; } .content, .page-head { padding-left: var(--space-3); padding-right: var(--space-3); } }
</style>
