<script setup lang="ts">
// The side panel of the graph: what to explore, what to mark, how many nodes one picture may hold. It only edits the
// options object; the page turns them into sets (graphFilters.ts) and the picture applies them.
import { ref } from 'vue';
import { LAYOUTS, layoutAllowed, layoutReason } from '../graph';
import { setTuning } from '../graphBudget';
import { FOCUS_DEPTHS } from '../graphFilters';
import type { SearchKind, SearchScope } from '../graphSearch';

/** One hit of the search: the full name, the short name, whether it is a package or a class, and where it lies. */
export interface SearchResult {
  name: string;
  label: string;
  kind: SearchKind;
  where: string;
}

export interface GraphOptions {
  search: string;
  searchScope: SearchScope;
  searchMode: 'dim' | 'hide' | 'focus';
  topPercent: number;
  focusDepth: number;
  hideIsolated: boolean;
  highlightCycles: boolean;
  highlightTop5: boolean;
  hideInternal: boolean;
}

const props = defineProps<{
  options: GraphOptions; budget: number; searchError: boolean; results: SearchResult[]; resultTotal: number; resultsNote: string; focusPossible: boolean; visibleNodes: number; presetAvailable: boolean; laying: boolean
}>();
const emit = defineEmits<{ budget: [value: number]; apply: [name: string, spacing: number]; unfoldAll: []; foldAll: []; hide: []; reveal: [name: string] }>();

const searchBox = ref<HTMLElement>();
// the hits stand under the search field only while the focus is in it (or in a hit)
const searching = ref(false);
function leaveSearch(event: FocusEvent) {
  if (!searchBox.value?.contains(event.relatedTarget as Node | null)) searching.value = false;
}
const layoutName = ref('preset');
const spacing = ref(1);
const allowed = (name: string) => (name !== 'preset' || props.presetAvailable) && layoutAllowed(name, props.visibleNodes);
const reason = (name: string) => (name === 'preset' && !props.presetAvailable ? 'no places in this report' : layoutReason(name, props.visibleNodes));
const apply = () => emit('apply', layoutName.value, spacing.value);
// the spacing acts when the slider is released, and only on a layout of the browser
const spacingChanged = () => {
  if (layoutName.value !== 'preset' && allowed(layoutName.value)) apply();
};
const top = ref(props.options.topPercent);
// the slider and the budget field act when they are released: they may redraw the picture
const commitTop = () => {
  props.options.topPercent = top.value;
};
function commitBudget(event: Event) {
  const value = Number((event.target as HTMLInputElement).value);
  if (Number.isFinite(value) && value >= 1) {
    setTuning('budget', value);
    emit('budget', Math.floor(value));
  }
}
</script>

<template>
  <aside class="controls" aria-label="Graph controls">
    <header>
      <h3>Controls</h3>
      <button type="button" class="toggle" title="Hide the controls and the details" aria-label="Hide the controls and the details" aria-expanded="true" @click="emit('hide')">»</button>
    </header>
    <div class="body">

    <section>
      <h4>Search</h4>
      <div ref="searchBox" class="searchbox" @focusin="searching = true" @focusout="leaveSearch">
        <div class="search">
          <input v-model="options.search" type="text" placeholder="regex for names" aria-label="Search" />
          <button type="button" :disabled="options.search === ''" @click="options.search = ''">Clear</button>
        </div>
        <p v-if="searchError" class="bad">Not a valid regular expression</p>
        <div v-if="searching && options.search.trim() !== '' && !searchError" class="suggest">
          <p class="muted" role="status">{{ resultsNote }}</p>
          <ul v-if="results.length > 0" class="results" aria-label="Search results" @mousedown.prevent>
            <li v-for="r in results" :key="r.name">
              <button type="button" :title="`Show ${r.name} in the picture`" @click="emit('reveal', r.name)">
                <span class="kind">{{ r.kind === 'package' ? 'pkg' : 'cls' }}</span>
                <strong>{{ r.label }}</strong>
                <span class="where">{{ r.where }}</span>
              </button>
            </li>
          </ul>
        </div>
      </div>
      <label class="inline"><input v-model="options.searchMode" type="radio" value="dim" /> Fade the rest</label>
      <label class="inline"><input v-model="options.searchMode" type="radio" value="hide" /> Hide the rest</label>
      <label class="inline" title="The matches and what lies within the focus depth of them stay clear, the rest fades. The depth is at least 1"><input v-model="options.searchMode" type="radio" value="focus" /> Focus the matches</label>
      <label>Search in
        <select v-model="options.searchScope" aria-label="Search in">
          <option value="all">Packages and classes</option>
          <option value="package">Packages</option>
          <option value="class">Classes</option>
        </select>
      </label>
    </section>

    <section>
      <h4>Focus depth</h4>
      <select v-model.number="options.focusDepth" aria-label="Focus depth">
        <option v-for="d in FOCUS_DEPTHS" :key="d" :value="d">{{ d === 0 ? 'Off' : d }}</option>
      </select>
      <p v-if="!focusPossible" class="muted">Applies to the package or class you select next.</p>
    </section>

    <section>
      <h4>Filter</h4>
      <label>Show the top {{ top }} % by Ca + Ce
        <input v-model.number="top" type="range" min="5" max="100" step="5" aria-label="Top percent by coupling" @change="commitTop" />
      </label>
      <label class="inline"><input v-model="options.hideIsolated" type="checkbox" /> Hide isolated</label>
      <label class="inline"><input v-model="options.hideInternal" type="checkbox" /> Hide internal package dependencies</label>
      <div class="pair">
        <button type="button" title="Unfold every package that fits the node budget" @click="emit('unfoldAll')">Unfold all</button>
        <button type="button" @click="emit('foldAll')">Fold all</button>
      </div>
    </section>

    <section>
      <h4>Highlight</h4>
      <label class="inline"><input v-model="options.highlightCycles" type="checkbox" /> Highlight tangles</label>
      <label class="inline"><input v-model="options.highlightTop5" type="checkbox" /> Highlight the 5 most coupled</label>
    </section>

    <section>
      <h4>Layout</h4>
      <label>Algorithm
        <select v-model="layoutName" aria-label="Layout">
          <option v-for="l in LAYOUTS" :key="l.name" :value="l.name" :disabled="!allowed(l.name)" :title="reason(l.name)">
            {{ l.label }}{{ allowed(l.name) ? '' : ' - ' + reason(l.name) }}
          </option>
        </select>
      </label>
      <label>Node spacing {{ Math.round(spacing * 100) }} %
        <input v-model.number="spacing" type="range" min="0.5" max="6" step="0.1" aria-label="Node spacing" @change="spacingChanged" />
      </label>
      <button type="button" :disabled="laying || !allowed(layoutName)" @click="apply">{{ laying ? 'Laying out ...' : 'Apply layout' }}</button>
      <label>Node budget
        <input type="number" min="1" :value="budget" aria-label="Node budget" @change="commitBudget" />
      </label>
      <p class="muted">Layouts that need more than the budget are off. Classes drawn first in a package. The rest is listed.</p>
    </section>
    </div>
  </aside>
</template>

<style scoped>
.controls { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius); overflow: hidden; }
.body { padding: var(--space-3); display: flex; flex-direction: column; gap: var(--space-2); }
header .toggle { height: 28px; width: 28px; padding: 0; }
header { display: flex; justify-content: space-between; align-items: center; padding: var(--space-2) var(--space-3); background: var(--ag-header-bg); }
h3, h4 { margin: 0; }
h4 { color: var(--text-muted); font-size: var(--fs-2); margin-bottom: var(--space-1); }
section { display: flex; flex-direction: column; gap: var(--space-1); padding-top: var(--space-2); border-top: 1px solid var(--border); }
label { display: flex; flex-direction: column; gap: 2px; }
label.inline { flex-direction: row; align-items: center; gap: var(--space-1); }
input[type='text'], input[type='number'], select { font: inherit; background: var(--surface); color: var(--text); border: 1px solid var(--border-strong); border-radius: var(--radius); padding: var(--space-1) var(--space-2); }
.bad { color: var(--level-critical); font-size: 0.85em; margin: 0; }
.muted { margin: 0; font-size: 0.85em; }
.pair { display: flex; gap: var(--space-2); }
.searchbox { position: relative; display: flex; flex-direction: column; gap: var(--space-1); }
.suggest { position: absolute; top: 100%; left: 0; right: 0; z-index: 5; margin-top: 2px; padding: var(--space-1); background: var(--surface); border: 1px solid var(--border-strong); border-radius: var(--radius); box-shadow: 0 4px 12px rgb(0 0 0 / 0.15); }
.search { display: flex; gap: var(--space-2); }
.search input { flex: 1; min-width: 0; }
.results { list-style: none; margin: 0; padding: 0; max-height: 18rem; overflow-y: auto; border: 1px solid var(--border); border-radius: var(--radius); }
.results li + li { border-top: 1px solid var(--border); }
.results button { display: grid; grid-template-columns: 2.2em 1fr; align-items: baseline; gap: 0 var(--space-2); height: auto; width: 100%; text-align: left; border: 0; background: transparent; color: var(--text); padding: var(--space-1) var(--space-2); cursor: pointer; }
.results button:hover, .results button:focus-visible { background: var(--ag-header-bg); }
.kind { font-size: 0.75em; color: var(--text-muted); }
.results strong { overflow-wrap: anywhere; }
.where { grid-column: 2; font-size: 0.85em; color: var(--text-muted); overflow-wrap: anywhere; }
</style>
