<script setup lang="ts">
import Icon from './Icon.vue';
import Logo from './Logo.vue';
import { ref } from 'vue';
import { link, type Page } from '../links';
import { NAV_PAGES } from '../navPages';
import ErrorBox from './ErrorBox.vue';
import HelpBlocks from './HelpBlocks.vue';
import type { HelpBlock } from '../help';

const props = defineProps<{ page: Page; title: string; error?: string; wide?: boolean; help?: HelpBlock[] }>();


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
        <strong v-if="!minimized" class="brand"><Logo :size="24" />JarLens</strong>
        <button type="button" class="toggle" :title="minimized ? 'Show the navigation' : 'Hide the navigation'" :aria-label="minimized ? 'Show the navigation' : 'Hide the navigation'" :aria-expanded="!minimized" @click="toggleNav">
          <Icon :name="minimized ? 'navOpen' : 'navClose'" />
        </button>
      </div>
      <template v-if="!minimized">
        <a
          v-for="entry in NAV_PAGES"
          :key="entry.page"
          :href="link(entry.page)"
          :class="{ current: entry.page === page }"
          :aria-current="entry.page === page ? 'page' : undefined"
        >{{ entry.label }}</a>
        <footer v-if="version" class="foot">JarLens {{ version }}</footer>
      </template>
    </nav>
    <main class="main">
      <header class="page-head">
        <h1>{{ title }}</h1>
        <button v-if="help || $slots.help" type="button" class="help-button btn-help" :aria-expanded="helpOpen" @click="helpOpen = !helpOpen">
          <Icon name="help" />{{ helpOpen ? 'Hide the explanation' : 'How to read this page' }}
        </button>
        <slot name="head" />
      </header>
      <section v-if="(help || $slots.help) && helpOpen" class="help" aria-label="How to read this page">
        <slot name="help" />
        <HelpBlocks v-if="help" :blocks="help" />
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
.nav { flex: 0 0 208px; display: flex; flex-direction: column; padding: 0 var(--space-2) var(--space-3); background: var(--nav-bg); color: var(--nav-text); position: sticky; top: 0; align-self: flex-start; height: 100vh; overflow-y: auto; }
.min .nav { flex-basis: 48px; padding-inline: var(--space-1); align-items: center; }
/* the head of the navigation is as high as the head of the page, a fine line closes both on one level */
.top { display: flex; align-items: center; justify-content: space-between; gap: var(--space-2); height: var(--head-h); box-sizing: border-box; margin: 0 calc(-1 * var(--space-2)) var(--space-2); padding: 0 var(--space-2) 0 19px; border-bottom: 1px solid var(--nav-line); }
.min .top { align-self: stretch; margin-inline: calc(-1 * var(--space-1)); padding: 0; justify-content: center; }
.brand { display: flex; align-items: center; gap: var(--space-2); font-size: var(--fs-3); color: var(--nav-text-strong); }
.toggle { height: 28px; width: 28px; padding: 0; background: transparent; border-color: var(--nav-border); color: var(--nav-text); }
.toggle:hover:not(:disabled) { background: var(--nav-hover); border-color: var(--nav-border); color: var(--nav-text-strong); }
.nav a { text-decoration: none; color: var(--nav-text); padding: 6px var(--space-2); border-left: 3px solid transparent; }
.nav a:hover { background: var(--nav-hover); color: var(--nav-text-strong); }
.nav a.current { color: var(--nav-text-strong); border-left-color: var(--nav-current-line); background: var(--nav-current); font-weight: 600; }
.foot { margin-top: auto; padding: var(--space-3) var(--space-2) 0; font-size: var(--fs-1); color: var(--nav-muted); }
.main { flex: 1; min-width: 0; }
.page-head { display: flex; align-items: center; gap: var(--space-3); height: var(--head-h); box-sizing: border-box; background: var(--surface); border-bottom: 1px solid var(--border-strong); padding: 0 var(--space-5); }
.page-head h1 { margin: 0; }
.help-button { margin-left: auto; }
.help { background: var(--accent-bg); border-left: 3px solid var(--accent); border-bottom: 1px solid var(--border-strong); padding: var(--space-3) var(--space-5); }
.help :deep(p), .help :deep(ul) { max-width: 90ch; }
.help :deep(h2) { font-size: var(--fs-3); margin: var(--space-3) 0 var(--space-1); }
.content { padding: var(--space-4) var(--space-5) var(--space-5); }
.content.reading { max-width: 1560px; }
@media (max-width: 700px) { .nav { flex-basis: 128px; } .content, .page-head { padding-left: var(--space-3); padding-right: var(--space-3); } }
</style>
