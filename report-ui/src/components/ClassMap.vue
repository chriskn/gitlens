<script setup lang="ts">
// A map of the classes: one rectangle per class inside its package, area = lines of code, colour = the chosen value.
// With `packages` the rows are packages: one rectangle per package, without a level around it.
import { computed, ref, watch } from 'vue';
import { count, plural } from '../format';
import { escapeHtml } from '../html';
import { relativeName, rootPackage } from '../cells';
import { css, stepColours, stepOf, type Step } from '../chart';
import { num, simple, text } from '../run';
import type { Row } from '../data/loader';
import EChart from './EChart.vue';

/** A colour the reader can choose; `flip` where a high value is the good one. `value` gives null for a class the run knows nothing about: it is grey. */
export interface Mode { id: string; label: string; steps: Step[]; value: (row: Row) => number | null; none?: string; flip?: boolean }

const props = withDefaults(defineProps<{ rows: Row[]; modes: Mode[]; height?: string; selected?: string; packages?: boolean }>(), { height: '520px', selected: undefined, packages: false });
const emit = defineEmits<{ pick: [row: Row] }>();
const mode = ref(props.modes[0].id);
watch(() => props.modes, (modes) => { if (!modes.some((m) => m.id === mode.value)) mode.value = modes[0].id; });
const current = computed(() => props.modes.find((m) => m.id === mode.value) ?? props.modes[0]);
const colours = computed(() => stepColours(current.value.steps, current.value.flip));
const idOf = (r: Row) => text(r, props.packages ? 'package' : 'filePath');
const drawn = computed(() => props.rows.filter((r) => num(r, 'linesOfCode') > 0));
const hasNone = computed(() => drawn.value.some((r) => current.value.value(r) === null));
const root = rootPackage();

// Hundreds of packages leave nothing to read, so sub-packages are drawn inside their parent until the groups are few.
const MAX_GROUPS = 60;
const nameOf = (r: Row, depth: number) => relativeName(text(r, 'package') || '(default)', root).split('.').slice(0, depth).join('.');
const depth = computed(() => {
  for (let n = 12; n > 1; n--) if (new Set(drawn.value.map((r) => nameOf(r, n))).size <= MAX_GROUPS) return n;
  return 1;
});
const folded = computed(() => !props.packages && new Set(drawn.value.map((r) => text(r, 'package'))).size > new Set(drawn.value.map((r) => nameOf(r, depth.value))).size);
const option = computed(() => {
  const m = current.value;
  const packages = new Map<string, object[]>();
  for (const r of drawn.value) {
    const value = m.value(r);
    const step = value === null ? -1 : stepOf(value, m.steps);
    const pkg = nameOf(r, depth.value);
    const list = packages.get(pkg) ?? [];
    list.push({
      name: props.packages ? relativeName(text(r, 'package') || '(default)', root) : simple(text(r, 'class')), value: num(r, 'linesOfCode'), path: idOf(r), shown: value, pkg: relativeName(text(r, 'package'), root),
      itemStyle: { color: step < 0 ? css('--none') : colours.value[step], ...(props.selected === idOf(r) ? { borderColor: css('--accent'), borderWidth: 3 } : {}) },
      label: { color: step < 0 ? css('--text') : '#ffffff' }
    });
    packages.set(pkg, list);
  }
  return {
    animation: false,
    tooltip: {
      formatter: (p: { name: string; value: number; data?: { path?: string; pkg?: string; shown?: number | null } }) =>
        p.data?.path !== undefined
          ? `<b>${escapeHtml(p.name)}</b>${props.packages ? '' : `<br>${escapeHtml(p.data.pkg ?? '')}`}<br>${count(p.value)} lines of code<br>${m.label}: ${p.data.shown === null || p.data.shown === undefined ? (m.none ?? 'none') : p.data.shown.toLocaleString('en', { maximumFractionDigits: 1 })}`
          : p.name ? `<b>${escapeHtml(p.name)}</b><br>${count(p.value)} lines of code` : ''
    },
    series: [{
      // the series has a default of its own and moves the tiles otherwise
      type: 'treemap', animation: false, roam: false, nodeClick: false, breadcrumb: { show: false }, top: 0, bottom: 0, left: 0, right: 0,
      label: { fontSize: 11, overflow: 'truncate' }, upperLabel: { show: true, height: 18, color: css('--text'), fontSize: 11 },
      levels: props.packages ? [{ itemStyle: { borderWidth: 0, gapWidth: 1 }, upperLabel: { show: false } }] : [{ itemStyle: { borderWidth: 0, gapWidth: 3 }, upperLabel: { show: false } }, { itemStyle: { borderColor: css('--border'), borderWidth: 2, gapWidth: 1 } }, { itemStyle: { borderColor: css('--surface'), gapWidth: 1 } }],
      data: props.packages ? [...packages.values()].flat() : [...packages].map(([name, children]) => ({ name, children, itemStyle: { color: css('--surface') } }))
    }]
  };
});
function onPoint(data: unknown) {
  const path = (data as { path?: string } | undefined)?.path;
  const row = path === undefined ? undefined : props.rows.find((r) => idOf(r) === path);
  if (row) emit('pick', row);
}
</script>

<template>
  <div>
    <div class="head">
      <slot name="start" />
      <div v-if="modes.length > 1" class="modes" role="group" aria-label="Colour">
        <button v-for="m in modes" :key="m.id" type="button" :class="['type', { on: m.id === mode }]" :aria-pressed="m.id === mode" @click="mode = m.id">{{ m.label }}</button>
      </div>
      <ul class="keys">
        <li class="muted">{{ current.label }}:</li>
        <li v-for="(s, i) in current.steps" :key="s.label"><i :style="{ background: colours[i] }" />{{ s.label }}</li>
        <li v-if="hasNone"><i style="background: var(--none)" />{{ current.none ?? 'none' }}</li>
      </ul>
      <span class="muted small">{{ plural(drawn.length, packages ? 'package' : 'class', packages ? 'packages' : 'classes') }}, area = lines of code<template v-if="folded">, sub-packages inside their parent</template><template v-if="drawn.length < rows.length">, {{ count(rows.length - drawn.length) }} without lines of code left out</template></span>
    </div>
    <EChart :option="option" :height="height" :label="`Map of the ${packages ? 'packages' : 'classes'}, colour: ${current.label}`" @point="onPoint" />
  </div>
</template>

<style scoped>
.head { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-2) var(--space-4); margin-bottom: var(--space-2); }
.modes { display: flex; flex-wrap: wrap; gap: var(--space-2); }
.keys { list-style: none; display: flex; flex-wrap: wrap; gap: var(--space-3); margin: 0; padding: 0; }
.head > .small { margin-left: auto; }
i { display: inline-block; width: 12px; height: 12px; border-radius: 2px; margin-right: 6px; vertical-align: -1px; }
</style>
