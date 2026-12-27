<script setup lang="ts">
import { LOGO_VIEW_BOX, logoMarkup } from '../logoShape';

withDefaults(defineProps<{ size?: number }>(), { size: 36 });

// one logo per page, so one gradient id
const markup = logoMarkup('gitlens-logo-gradient');
</script>

<template>
  <svg class="logo" :width="size" :height="size" :viewBox="LOGO_VIEW_BOX" aria-hidden="true" focusable="false" v-html="markup" />
</template>

<style scoped>
.logo { flex: none; display: block; }
</style>
