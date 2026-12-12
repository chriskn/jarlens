<script setup lang="ts">
import { HOTSPOTS } from '../hotspots';
import { HOTSPOT_COLORS, type SubsystemCount } from '../hotspotMap';

const props = defineProps<{ subsystems: SubsystemCount[]; markable?: boolean; marked?: string }>();
const emit = defineEmits<{ pick: [subsystem: string] }>();
const widest = Math.max(1, ...props.subsystems.map((s) => s.total));
// a bar without a name (the whole JAR) starts at the left edge
const named = props.subsystems.some((s) => s.subsystem !== '');
const lists = HOTSPOTS.map((h) => ({ key: h.key, title: h.title, level: h.level.toLowerCase(), color: HOTSPOT_COLORS[h.key] }));
</script>

<template>
  <div>
    <ul class="legend">
      <li v-for="l in lists" :key="l.key"><span class="swatch" :style="{ background: l.color }" />{{ l.title }} <span class="muted">({{ l.level }})</span></li>
    </ul>
    <div :class="['rows', { unnamed: !named }]">
    <div v-for="s in subsystems" :key="s.subsystem" :class="['row', { markable, marked: marked === s.subsystem }]" :title="markable ? 'Mark this subsystem' : undefined" @click="markable && emit('pick', s.subsystem)">
      <span v-if="named" class="name mono" :title="s.subsystem">{{ s.subsystem }}</span>
      <span class="track">
        <span v-for="l in lists" :key="l.key" v-show="s.counts[l.key] > 0" class="seg"
          :style="{ width: (s.counts[l.key] / widest) * 100 + '%', background: l.color }" :title="`${l.title}: ${s.counts[l.key]}`" />
      </span>
      <span class="total">{{ s.total }}</span>
    </div>
    </div>
    <p v-if="subsystems.length === 0" class="muted">No hotspots.</p>
  </div>
</template>

<style scoped>
.legend { display: flex; flex-wrap: wrap; gap: var(--space-1) var(--space-3); list-style: none; margin: 0 0 var(--space-2); padding: 0; font-size: var(--fs-1); }
.swatch { display: inline-block; width: 10px; height: 10px; border-radius: 2px; margin-right: var(--space-1); }
.rows { display: grid; grid-template-columns: max-content minmax(0, 1fr) 3ch; align-items: center; gap: 4px var(--space-2); }
.rows.unnamed { grid-template-columns: minmax(0, 1fr) 3ch; }
.row { display: contents; }
.markable { cursor: pointer; }
.marked .name { font-weight: 700; }
.marked .track { outline: 2px solid var(--text); outline-offset: 1px; }
.name { white-space: nowrap; }
.track { display: flex; height: 16px; background: var(--data-track); border-radius: 2px; overflow: hidden; }
.seg { display: block; height: 100%; }
.total { text-align: right; font-variant-numeric: tabular-nums; }
</style>
