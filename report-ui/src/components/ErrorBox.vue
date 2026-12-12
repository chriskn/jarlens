<script setup lang="ts">
defineProps<{ message: string }>();
</script>

<template>
  <div class="error" role="alert"><strong>The report data cannot be shown.</strong> {{ message }}</div>
</template>

<style scoped>
.error { background: var(--level-critical-bg); color: var(--level-critical); border: 1px solid var(--level-critical); border-radius: var(--radius); padding: var(--space-3); }
</style>
