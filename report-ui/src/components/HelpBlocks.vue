<script setup lang="ts">
import type { HelpBlock } from '../help';

defineProps<{ blocks: HelpBlock[] }>();
</script>

<template>
  <template v-for="block in blocks" :key="block.heading">
    <h2>{{ block.heading }}</h2>
    <p>{{ block.text }}</p>
  </template>
</template>
