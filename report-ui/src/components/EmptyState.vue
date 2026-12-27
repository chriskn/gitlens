<script setup lang="ts">
defineProps<{ title: string }>();
</script>

<template>
  <section class="empty">
    <h2>{{ title }}</h2>
    <div><slot /></div>
  </section>
</template>

<style scoped>
.empty { background: var(--surface); border: 1px dashed var(--border-strong); border-radius: var(--radius); padding: var(--space-4) var(--space-5); margin-bottom: var(--space-3); }
h2 { margin: 0 0 var(--space-2); padding: 0; border: 0; }
.empty :deep(p) { max-width: 80ch; }
</style>
