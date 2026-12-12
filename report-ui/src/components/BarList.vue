<script setup lang="ts">
import { computed } from 'vue';

export interface BarItem { label: string; value: number; href?: string; level?: string; note?: string; /** The severity level that colours the label; none (low) keeps the text colour. */ labelLevel?: string }

const props = defineProps<{ items: BarItem[]; max?: number; unit?: string }>();
const top = computed(() => props.max ?? Math.max(...props.items.map((i) => i.value), 1));
const width = (value: number) => `${Math.min(100, (100 * value) / top.value)}%`;
</script>

<template>
  <ul class="bars">
    <li v-for="item in items" :key="item.label">
      <component :is="item.href ? 'a' : 'span'" :href="item.href" :class="['label', item.labelLevel && item.labelLevel !== 'low' ? 'lt-' + item.labelLevel : '']">{{ item.label }}</component>
      <span class="track" aria-hidden="true"><span :class="['fill', item.level ? 'lvf-' + item.level : '']" :style="{ width: width(item.value) }" /></span>
      <span class="value">{{ item.value }}{{ unit ?? '' }}</span>
      <span v-if="item.note" class="note muted">{{ item.note }}</span>
    </li>
  </ul>
</template>

<style scoped>
.bars { list-style: none; margin: 0; padding: 0; display: grid; gap: var(--space-1); }
li { display: grid; grid-template-columns: minmax(96px, 192px) 1fr 48px; align-items: center; gap: var(--space-2); }
.label { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--text); text-decoration: none; }
a.label { color: var(--accent); }
a.label.lt-critical { color: var(--level-critical); }
a.label.lt-high { color: var(--level-high); }
a.label.lt-medium { color: var(--level-medium); }
.track { height: 8px; background: var(--data-track); border-radius: 2px; overflow: hidden; }
.fill { display: block; height: 100%; background: var(--data); border-radius: 2px; }
.value { text-align: right; font-variant-numeric: tabular-nums; }
.note { grid-column: 2 / 4; font-size: var(--fs-1); }
</style>
