<script setup lang="ts">
// A panel whose title folds it: chevron, a click or Enter or Space on the title. The reader of the page owns the state.
withDefaults(defineProps<{ title: string; open: boolean; what?: string }>(), { what: 'list' });
const emit = defineEmits<{ toggle: [] }>();
</script>

<template>
  <section :class="['panel', { folded: !open }]">
    <h3 class="head" role="button" tabindex="0" :aria-expanded="open" :title="`${open ? 'Hide' : 'Show'} the ${what}`"
      @click="emit('toggle')" @keydown.enter.prevent="emit('toggle')" @keydown.space.prevent="emit('toggle')">
      <span :class="['chevron', { open }]" aria-hidden="true">&rsaquo;</span>
      <span>{{ title }}</span>
      <slot name="title" />
    </h3>
    <div v-show="open"><slot /></div>
  </section>
</template>

<style scoped>
.head { display: flex; align-items: center; gap: var(--space-2); margin: 0 0 var(--space-2); cursor: pointer; user-select: none; }
.head:focus-visible { outline: 2px solid var(--accent); outline-offset: -2px; }
.chevron { display: inline-block; width: 1em; text-align: center; font-size: 1.3em; line-height: 1; transition: transform 0.12s; }
.chevron.open { transform: rotate(90deg); }
.panel.folded { padding-bottom: 0; }
.panel.folded > .head:first-child { margin-bottom: 0; border-bottom: 0; border-radius: var(--radius); }
</style>
