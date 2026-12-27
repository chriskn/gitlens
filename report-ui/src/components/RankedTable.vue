<script setup lang="ts">
import type { Row } from '../data/loader';
import { formatCell } from '../cells';

export interface RankedColumn { key: string; label: string; numeric?: boolean; show?: (row: Row) => string; href?: (row: Row) => string; title?: (row: Row) => string }
defineProps<{ title: string; question: string; columns: RankedColumn[]; rows: Row[]; more?: { href: string; label: string }; empty?: string }>();
const shown = (c: RankedColumn, r: Row) => (c.show ? c.show(r) : typeof r[c.key] === 'number' ? (r[c.key] as number).toLocaleString('en', { maximumFractionDigits: 2 }) : formatCell(r[c.key]));
</script>

<template>
  <section class="panel">
    <h3>{{ title }}</h3>
    <p class="muted small">{{ question }}</p>
    <table>
      <thead><tr><th v-for="c in columns" :key="c.key" :class="{ num: c.numeric }">{{ c.label }}</th></tr></thead>
      <tbody>
        <tr v-for="(r, i) in rows" :key="i">
          <td v-for="c in columns" :key="c.key" :class="{ num: c.numeric }" :title="c.title?.(r)">
            <a v-if="c.href" :href="c.href(r)">{{ shown(c, r) }}</a><template v-else>{{ shown(c, r) }}</template>
          </td>
        </tr>
        <tr v-if="rows.length === 0"><td :colspan="columns.length" class="muted">{{ empty ?? 'Nothing in this list.' }}</td></tr>
      </tbody>
    </table>
    <p v-if="more && rows.length > 0" class="more"><a :href="more.href">{{ more.label }}</a></p>
  </section>
</template>

<style scoped>
table { border-collapse: collapse; width: 100%; table-layout: auto; }
th, td { padding: var(--space-1) var(--space-2); border-bottom: 1px solid var(--border); text-align: left; }
td:not(.num) { overflow-wrap: anywhere; }
th { font-size: var(--fs-1); font-weight: 600; color: var(--text-muted); vertical-align: bottom; }
.num { text-align: right; white-space: nowrap; }
tr > :first-child { padding-left: 0; }
tr > :last-child { padding-right: 0; }
.more { margin: var(--space-2) 0 0; font-size: var(--fs-1); }
</style>
