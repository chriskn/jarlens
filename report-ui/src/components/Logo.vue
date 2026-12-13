<script setup lang="ts">
import { LOGO_GRADIENT, LOGO_PATH, LOGO_VIEW_BOX } from '../logoShape';

withDefaults(defineProps<{ size?: number }>(), { size: 24 });

// one logo per page, so one gradient id
const GRADIENT_ID = 'jarlens-logo-gradient';
</script>

<template>
  <svg class="logo" :width="size" :height="size" :viewBox="LOGO_VIEW_BOX" aria-hidden="true" focusable="false">
    <defs>
      <linearGradient :id="GRADIENT_ID" gradientUnits="userSpaceOnUse" :x1="LOGO_GRADIENT.x1" :y1="LOGO_GRADIENT.y1" :x2="LOGO_GRADIENT.x2" :y2="LOGO_GRADIENT.y2">
        <stop v-for="[offset, color] in LOGO_GRADIENT.stops" :key="offset" :offset="offset" :stop-color="color" />
      </linearGradient>
    </defs>
    <path :fill="`url(#${GRADIENT_ID})`" fill-rule="evenodd" :d="LOGO_PATH" />
  </svg>
</template>

<style scoped>
.logo { flex: none; display: block; }
</style>
