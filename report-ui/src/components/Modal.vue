<script setup lang="ts">
import Icon from './Icon.vue';
import HelpBlocks from './HelpBlocks.vue';
import type { HelpBlock } from '../help';
import { onBeforeUnmount, onMounted, ref } from 'vue';

// [help] is an explanation behind a button next to Close.
// [full] fills the whole window instead of a dialog with a margin.
defineProps<{ title: string; help?: HelpBlock[]; helpLabel?: string; full?: boolean }>();
const helpOpen = ref(false);
const emit = defineEmits<{ close: [] }>();

function onKey(event: KeyboardEvent) {
  if (event.key === 'Escape') emit('close');
}
onMounted(() => document.addEventListener('keydown', onKey));
onBeforeUnmount(() => document.removeEventListener('keydown', onKey));
</script>

<template>
  <div class="backdrop" :class="{ full }" @click.self="emit('close')">
    <div class="dialog" role="dialog" aria-modal="true" :aria-label="title">
      <header>
        <h2>{{ title }}</h2>
        <div class="actions">
          <slot name="tools" />
          <button v-if="help" type="button" class="btn-help" :aria-expanded="helpOpen" @click="helpOpen = !helpOpen"><Icon name="help" />{{ helpOpen ? 'Hide the explanation' : (helpLabel ?? 'How to read this') }}</button>
          <button type="button" class="btn-icon" title="Close" aria-label="Close" @click="emit('close')"><Icon name="close" /></button>
        </div>
      </header>
      <section v-if="help && helpOpen" class="help" :aria-label="helpLabel ?? 'How to read this'">
        <HelpBlocks :blocks="help" />
      </section>
      <div class="body"><slot /></div>
    </div>
  </div>
</template>

<style scoped>
.backdrop { position: fixed; inset: 0; z-index: 100; background: rgba(0, 0, 0, 0.45); display: flex; align-items: center; justify-content: center; padding: var(--space-2); }
.dialog { background: var(--surface); border: 1px solid var(--border-strong); border-radius: var(--radius); width: min(1800px, 100%); height: min(960px, 100%); display: flex; flex-direction: column; }
.backdrop.full { padding: 0; }
.backdrop.full .dialog { width: 100%; height: 100%; border: 0; border-radius: 0; }
header { display: flex; align-items: center; justify-content: space-between; padding: var(--space-2) var(--space-3); border-bottom: 1px solid var(--border); }
h2 { margin: 0; }
.actions { display: flex; gap: var(--space-2); align-items: center; }
.help { background: var(--accent-bg); border-left: 3px solid var(--accent); border-bottom: 1px solid var(--border-strong); padding: var(--space-2) var(--space-3); }
.help :deep(p) { margin: 0 0 var(--space-1); max-width: 100ch; }
.help :deep(h2) { font-size: var(--fs-3); margin: var(--space-2) 0 var(--space-1); }
.help :deep(h2:first-child) { margin-top: 0; }
.help :deep(p:last-child) { margin-bottom: 0; }
.body { padding: var(--space-3); overflow: auto; flex: 1; }
</style>
