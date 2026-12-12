<script setup lang="ts">
import { reactive, ref } from 'vue';
import { link, type Page } from '../links';
import ErrorBox from './ErrorBox.vue';

const props = defineProps<{ page: Page; title: string; error?: string; wide?: boolean; help?: string[] }>();

// The sidebar groups the pages: the verdict, the metrics, what the tool found, the structure of the dependencies.
const SECTIONS: { title?: string; pages: { page: Page; label: string }[] }[] = [
  { pages: [{ page: 'index', label: 'Summary' }, { page: 'scoring', label: 'Scoring' }, { page: 'metrics', label: 'Metrics' }] },
  { title: 'Findings', pages: [{ page: 'hotspots', label: 'Hotspots' }, { page: 'violations', label: 'Violations' }] },
  { title: 'Structure', pages: [{ page: 'graph', label: 'Graph' }, { page: 'tangles', label: 'Tangles' }] },
  { pages: [{ page: 'legend', label: 'Legend' }] }
];

// Every group is open when the page loads; the title closes it.
const open = reactive(SECTIONS.map(() => true));

// The width of the navigation is a choice of the reader, kept in this browser.
const KEY = 'jarlens.nav';
function stored(): boolean {
  try {
    return window.localStorage.getItem(KEY) === 'min';
  } catch {
    return false;
  }
}
const minimized = ref(stored());
function toggleNav() {
  minimized.value = !minimized.value;
  try {
    window.localStorage.setItem(KEY, minimized.value ? 'min' : 'max');
  } catch {
    // no storage: the choice holds for this page only
  }
}

// "How to read this page": the explanation of the page behind a button in its header
const helpOpen = ref(false);

const summary = (window as unknown as { JARLENS?: { summary?: { provenance?: { jarlensVersion?: string } } } }).JARLENS?.summary;
const version = summary?.provenance?.jarlensVersion;
</script>

<template>
  <div :class="['shell', { min: minimized }]">
    <nav class="nav" aria-label="Report pages">
      <div class="top">
        <strong v-if="!minimized" class="brand">JarLens</strong>
        <button type="button" class="toggle" :title="minimized ? 'Show the navigation' : 'Hide the navigation'" :aria-expanded="!minimized" @click="toggleNav">
          {{ minimized ? '»' : '«' }}
        </button>
      </div>
      <template v-if="!minimized">
        <div v-for="(section, i) in SECTIONS" :key="i" class="section">
          <button v-if="section.title" type="button" class="section-title" :aria-expanded="open[i]" @click="open[i] = !open[i]">
            <span class="caret">{{ open[i] ? '▾' : '▸' }}</span>{{ section.title }}
          </button>
          <template v-if="!section.title || open[i]">
            <a
              v-for="entry in section.pages"
              :key="entry.page"
              :href="link(entry.page)"
              :class="{ current: entry.page === page, sub: section.title }"
              :aria-current="entry.page === page ? 'page' : undefined"
            >{{ entry.label }}</a>
          </template>
        </div>
        <footer v-if="version" class="foot">JarLens {{ version }}</footer>
      </template>
    </nav>
    <main class="main">
      <header class="page-head">
        <h1>{{ title }}</h1>
        <button v-if="help || $slots.help" type="button" class="help-button" :aria-expanded="helpOpen" @click="helpOpen = !helpOpen">
          {{ helpOpen ? 'Hide the explanation' : 'How to read this page' }}
        </button>
        <slot name="head" />
      </header>
      <section v-if="(help || $slots.help) && helpOpen" class="help" aria-label="How to read this page">
        <slot name="help" />
        <p v-for="(paragraph, i) in help" :key="i">{{ paragraph }}</p>
        <p class="muted">The columns, limits and rules are explained in <a :href="link('legend')">the Legend</a>.</p>
      </section>
      <div :class="['content', wide ? 'wide' : 'reading']">
        <ErrorBox v-if="error" :message="error" />
        <slot v-else />
      </div>
    </main>
  </div>
</template>

<style scoped>
.shell { display: flex; min-height: 100vh; }
.nav { flex: 0 0 208px; display: flex; flex-direction: column; padding: var(--space-3) var(--space-2); background: var(--surface); border-right: 1px solid var(--border-strong); position: sticky; top: 0; align-self: flex-start; height: 100vh; overflow-y: auto; }
.min .nav { flex-basis: 48px; padding-inline: var(--space-1); align-items: center; }
.top { display: flex; align-items: center; justify-content: space-between; gap: var(--space-2); padding-bottom: var(--space-2); }
.brand { padding-left: var(--space-2); font-size: var(--fs-3); }
.toggle { height: 28px; width: 28px; padding: 0; }
.section { display: flex; flex-direction: column; }
.section-title { all: unset; box-sizing: border-box; cursor: pointer; padding: var(--space-3) var(--space-2) var(--space-1); font-size: var(--fs-1); font-weight: 600; text-transform: uppercase; letter-spacing: 0.04em; color: var(--text); }
.section-title:hover { background: var(--ag-hover); }
.section-title:focus-visible { outline: 2px solid var(--accent); }
.caret { display: inline-block; width: 1.2em; }
.nav a { text-decoration: none; color: var(--text); padding: 6px var(--space-2); border-left: 2px solid transparent; }
.nav a.sub { padding-left: var(--space-4); }
.nav a:hover { background: var(--ag-hover); }
.nav a.current { color: var(--accent); border-left-color: var(--accent); background: var(--accent-bg); }
.foot { margin-top: auto; padding: var(--space-3) var(--space-2) 0; font-size: var(--fs-1); color: var(--text-muted); }
.main { flex: 1; min-width: 0; }
.page-head { display: flex; align-items: center; gap: var(--space-3); background: var(--surface); border-bottom: 1px solid var(--border-strong); padding: var(--space-3) var(--space-5); }
.page-head h1 { margin: 0; }
.help-button { margin-left: auto; }
.help { background: var(--accent-bg); border-bottom: 1px solid var(--border-strong); padding: var(--space-3) var(--space-5); }
.help p, .help ul { max-width: 90ch; }
.help h2 { font-size: var(--fs-3); margin: var(--space-3) 0 var(--space-1); }
.content { padding: var(--space-4) var(--space-5) var(--space-5); }
.content.reading { max-width: 1560px; }
@media (max-width: 700px) { .nav { flex-basis: 128px; } .content, .page-head { padding-left: var(--space-3); padding-right: var(--space-3); } }
</style>
