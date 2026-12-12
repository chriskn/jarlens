<script setup lang="ts">
defineProps<{ figures: { packages: number; classes: number; methods: number; inSeveral: number } }>();
</script>

<template>
  <p class="figures">
    <span><strong>{{ figures.packages }}</strong> packages</span>
    <span><strong>{{ figures.classes }}</strong> classes</span>
    <span><strong>{{ figures.methods }}</strong> methods</span>
    <span><strong>{{ figures.inSeveral }}</strong> in more than one list</span>
  </p>
</template>

<style scoped>
.figures { display: flex; flex-wrap: wrap; gap: var(--space-1) var(--space-5, 32px); margin: 0 0 var(--space-2); }
.figures strong { font-size: 1.25em; }
</style>
