<script setup lang="ts">
import { computed, ref } from 'vue';
import DataGrid from '../components/DataGrid.vue';
import EChart from '../components/EChart.vue';
import EmptyState from '../components/EmptyState.vue';
import Layout from '../components/Layout.vue';
import NetGraph, { type NetEdge, type NetNode } from '../components/NetGraph.vue';
import Tabs from '../components/Tabs.vue';
import { relativeName, rootPackage } from '../cells';
import { axis, css, stepColours, type Step } from '../chart';
import { guard, type Row } from '../data/loader';
import { loadTable } from '../data/tables';
import { count, plural } from '../format';
import { columnsFor } from '../grid';
import { SORT_HELP, type HelpBlock } from '../help';
import { escapeHtml } from '../html';
import { parseParams } from '../links';
import { loadRun, num, setting, simple, text } from '../run';

const loaded = guard(() => ({ run: loadRun(), packages: loadTable('coupling-packages'), classes: loadTable('coupling-classes') }));
const d = loaded.value;
const root = rootPackage();
const packageRows = d?.packages.rows ?? [];
const classRows = d?.classes.rows ?? [];
const params = parseParams(window.location.search);
const tab = ref(params.class || packageRows.length === 0 ? 'classes' : 'packages');

// ---- packages: a matrix ---------------------------------------------------------------------------------------------
const MAX_PACKAGES = 40;
const best = new Map<string, number>();
for (const r of packageRows) for (const k of ['source', 'target']) best.set(text(r, k), Math.max(best.get(text(r, k)) ?? 0, num(r, 'couplingDegree')));
const names = [...best].sort((a, b) => b[1] - a[1] || (a[0] < b[0] ? -1 : 1)).slice(0, MAX_PACKAGES).map(([n]) => n).sort();
const at = new Map(names.map((n, i) => [n, i]));
const cells = packageRows.filter((r) => at.has(text(r, 'source')) && at.has(text(r, 'target')));
const from = d ? Number(setting(d.run, 'changeCoupling.minCouplingDegree')) : 0;
const STEPS: Step[] = [{ max: 0.4499, label: '' }, { max: 0.5999, label: '' }, { max: 0.7999, label: '' }, { label: '' }];
const ENDS = [0, 0.45, 0.6, 0.8];
// a step below the limit of the run is left out, the others keep their colours
const PIECES = STEPS.map((s, i) => ({ s, start: Math.max(from, ENDS[i]), end: ENDS[i + 1], color: stepColours(STEPS)[i], gt: i === 0 ? undefined : STEPS[i - 1].max }))
  .filter((p) => p.end === undefined || p.end > from)
  .map(({ s, start, end, color, gt }) => ({ gt, lte: s.max, color, label: end === undefined ? `${start} or more` : `${start} to ${end}` }));
const matrixHeight = `${names.length * 18 + 90}px`;
const matrix = {
  animation: false,
  tooltip: { formatter: (p: { data: number[] }) => `${escapeHtml(relativeName(names[p.data[1]], root))}<br>${escapeHtml(relativeName(names[p.data[0]], root))}<br>Coupling Degree <b>${p.data[2]}</b>, ${count(p.data[3])} shared commits` },
  visualMap: { type: 'piecewise', orient: 'horizontal', left: 0, top: 0, itemWidth: 12, itemHeight: 12, dimension: 2, textStyle: { color: css('--text') }, pieces: PIECES },
  grid: { left: 300, right: 16, top: 36, bottom: 32 },
  xAxis: axis('', { type: 'category', data: names.map((_, i) => i + 1), axisLabel: { color: css('--text-muted'), fontSize: 11, interval: 0 }, splitLine: { show: true, lineStyle: { color: css('--border') } } }),
  yAxis: axis('', { type: 'category', inverse: true, data: names.map((n, i) => `${relativeName(n, root)}  ${i + 1}`), axisLabel: { color: css('--text'), fontSize: 12, interval: 0, width: 285, overflow: 'truncate' }, splitLine: { show: true, lineStyle: { color: css('--border') } } }),
  series: [{ type: 'heatmap', itemStyle: { borderColor: css('--surface'), borderWidth: 1 }, data: cells.flatMap((r) => { const a = at.get(text(r, 'source'))!; const b = at.get(text(r, 'target'))!; const v = [num(r, 'couplingDegree'), num(r, 'sharedCommits')]; return [[a, b, ...v], [b, a, ...v]]; }) }]
};
const packageColumns = columnsFor(d?.packages.keys.filter((k) => k !== 'couplingType') ?? [], packageRows, { file: 'coupling-packages', sort: 'couplingDegree', hide: ['jaccardIndex'] });

// ---- classes: a graph around one class ------------------------------------------------------------------------------
const partners = new Map<string, Row[]>();
for (const r of classRows) for (const k of ['source', 'target']) partners.set(text(r, k), [...(partners.get(text(r, k)) ?? []), r]);
const all = [...partners.keys()].sort();
const first = [...partners].filter(([n]) => !n.includes('/')).sort((a, b) => b[1].length - a[1].length || (a[0] < b[0] ? -1 : 1))[0]?.[0];
const centre = ref<string | undefined>(params.class ?? first);
const typed = ref(centre.value ?? '');
const choose = (name: string) => { centre.value = name; typed.value = name; };
const tryTyped = () => { if (partners.has(typed.value)) centre.value = typed.value; };
const MAX_PARTNERS = 25;
const direct = computed(() => [...(partners.get(centre.value ?? '') ?? [])].sort((a, b) => num(b, 'couplingDegree') - num(a, 'couplingDegree') || num(b, 'sharedCommits') - num(a, 'sharedCommits')));
const other = (r: Row) => (r.source === centre.value ? text(r, 'target') : text(r, 'source'));
const near = computed(() => direct.value.slice(0, MAX_PARTNERS));
const nodes = computed((): NetNode[] => {
  if (!centre.value || near.value.length === 0) return [];
  const commits = (r: Row, name: string) => (r.source === name ? num(r, 'commitsOfSource') : num(r, 'commitsOfTarget'));
  const node = (name: string, n: number, kind?: 'centre'): NetNode => ({ id: name, label: simple(name), size: n, kind, tip: `${name}: ${plural(n, 'commit', 'commits')}` });
  return [node(centre.value, commits(near.value[0], centre.value), 'centre'), ...near.value.map((r) => node(other(r), commits(r, other(r))))];
});
const edges = computed((): NetEdge[] => {
  const shown = new Set(nodes.value.map((n) => n.id));
  return classRows.filter((r) => shown.has(text(r, 'source')) && shown.has(text(r, 'target')))
    .map((r) => ({ a: text(r, 'source'), b: text(r, 'target'), weight: num(r, 'couplingDegree'), tip: `${simple(text(r, 'source'))} and ${simple(text(r, 'target'))}: Coupling Degree ${num(r, 'couplingDegree')}, ${count(num(r, 'sharedCommits'))} shared commits` }));
});
const classColumns = columnsFor(d?.classes.keys ?? [], classRows, { file: 'coupling-classes', sort: 'couplingDegree', hide: ['jaccardIndex'] });
const onRow = (row: object | null) => { if (row) choose(text(row as Row, 'source')); };
const minimum = d ? `${String(setting(d.run, 'changeCoupling.minSharedCommits'))} shared commits and a Coupling Degree of ${from}` : '';
const HELP: HelpBlock[] = [
  { heading: 'What this page shows', text: 'Packages and classes that were changed in the same commits. A pair in two distant places can be a dependency that no import shows.' },
  { heading: 'Matrix', text: 'Each row and column is a package, and a filled cell is a pair that changes together. The colour runs from green for a low Coupling Degree to red for a high one. The matrix is symmetric, because the coupling has no direction.' },
  { heading: 'Graph', text: 'The orange circle is the chosen class, the others are the classes that change with it. A larger circle has more commits, a thicker line a higher Coupling Degree. Click a circle to move the graph to that class.' },
  { heading: 'What is missing', text: 'Pairs below the limits of the run are not listed, and commits with many files are left out. A squashed pull request is one commit, so classes in it count as changed together.' },
  SORT_HELP
];
</script>

<template>
  <Layout page="coupling" title="Coupling" :error="loaded.error" wide :help="HELP">
    <template v-if="d">
      <Tabs v-model="tab" :tabs="[{ id: 'packages', label: 'Packages', count: packageRows.length }, { id: 'classes', label: 'Classes and files', count: classRows.length }]" />
      <template v-if="tab === 'packages'">
        <EmptyState v-if="packageRows.length === 0" title="No package changes together with another"><p>No pair of packages reaches {{ minimum }}.</p></EmptyState>
        <template v-else>
          <section class="panel">
            <h3>Packages that change together</h3>
            <p v-if="best.size > names.length" class="muted small">The {{ names.length }} packages with the highest Coupling Degree of {{ count(best.size) }}, in the order of their names. The table has all pairs.</p>
            <EChart :option="matrix" :height="matrixHeight" label="Coupling Degree of the packages" />
          </section>
          <h2>All pairs of packages</h2>
          <DataGrid :rows="packageRows" :columns="packageColumns" empty="No pairs" />
        </template>
      </template>
      <template v-else>
        <EmptyState v-if="classRows.length === 0" title="No class changes together with another"><p>No pair of classes reaches {{ minimum }}.</p></EmptyState>
        <template v-else>
          <section class="panel">
            <h3>What changes with one class</h3>
            <p class="choose"><label>Class or file <input v-model="typed" list="coupled" type="search" @change="tryTyped" @input="tryTyped" /></label>
              <datalist id="coupled"><option v-for="n in all" :key="n" :value="n" /></datalist>
              <span class="muted">{{ plural(direct.length, 'partner', 'partners') }}<template v-if="direct.length > MAX_PARTNERS">, the {{ MAX_PARTNERS }} with the highest Coupling Degree are drawn</template></span></p>
            <NetGraph v-if="nodes.length > 0" :nodes="nodes" :edges="edges" :label="`Classes that change with ${centre}`" />
            <p v-else class="muted">{{ centre ? simple(centre) : 'This class' }} has no pair that reaches {{ minimum }}. Choose another class.</p>
          </section>
          <h2>All pairs of classes and files</h2>
          <DataGrid :rows="classRows" :columns="classColumns" selectable empty="No pairs" @select="onRow" />
        </template>
      </template>
    </template>
  </Layout>
</template>

<style scoped>
.choose { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-3); }
.choose input { width: 560px; max-width: 60vw; margin-left: var(--space-2); }
</style>
