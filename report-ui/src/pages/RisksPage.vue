<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import DataGrid from '../components/DataGrid.vue';
import EChart from '../components/EChart.vue';
import EmptyState from '../components/EmptyState.vue';
import Layout from '../components/Layout.vue';
import MissingInsights from '../components/MissingInsights.vue';
import Tabs from '../components/Tabs.vue';
import { axis, css, legendStyle, stepColours, stepOf, type Step } from '../chart';
import { guard, type Row } from '../data/loader';
import { loadTable } from '../data/tables';
import { count, percent, plural } from '../format';
import { arranged, columnsFor } from '../grid';
import { SORT_HELP, fixHelp, type HelpBlock } from '../help';
import { escapeHtml } from '../html';
import { link, parseParams } from '../links';
import { hasIssueTypes, loadRun, num, simple, text } from '../run';

const loaded = guard(() => ({
  run: loadRun(), classes: loadTable('classes'), churn: loadTable('churn-size'), offenders: loadTable('repeat-offenders'), storms: loadTable('bugfix-storms'), history: loadTable('history-risk')
}));
const d = loaded.value;
const href = { class: (r: Row) => link('metrics', { file: text(r, 'filePath') }) };
const ranked = d?.churn.available ?? false;
const table = (file: string, t: { keys: string[]; rows: Row[]; available: boolean } | undefined, first: string[], sort: string) => {
  const { keys, hide } = arranged(t?.keys ?? [], first);
  return { rows: t?.rows ?? [], available: t?.available ?? false, columns: columnsFor(keys, t?.rows ?? [], { file, hide, sort, href }) };
};
const TABLES = {
  churn: table('churn-size', d?.churn, ['class', 'churnSizeRank', 'churnSizeScore', 'commits', 'linesOfCode', 'daysSinceLastChange', 'stableClass'], '+churnSizeRank'),
  offenders: table('repeat-offenders', d?.offenders, ['class', 'repeatOffenderRank', 'bugfixCommits', 'commits', 'bugfixCommitRatio'], '+repeatOffenderRank'),
  storms: table('bugfix-storms', d?.storms, ['class', 'bugfixStorms', 'bugfixCommits', 'firstStormStart', 'lastStormEnd'], 'bugfixStorms'),
  history: table('history-risk', d?.history, ['class', 'historyRiskScore', 'historyRiskClass', 'relativeChurn', 'blameMinorContributors', 'doaAuthorCount', 'fractalValue', 'doaMainAuthorInactive'], 'historyRiskScore')
};
type TabId = keyof typeof TABLES;
const size = (t: { available: boolean; rows: Row[] }) => (t.available ? t.rows.length : undefined);
const TABS = [
  { id: 'churn', label: 'Churn size', count: size(TABLES.churn) }, { id: 'offenders', label: 'Repeat offenders', count: size(TABLES.offenders) },
  { id: 'storms', label: 'Fix storms', count: size(TABLES.storms) }, { id: 'history', label: 'History risk', count: size(TABLES.history) }
];
const INSIGHT_OF: Record<TabId, string> = { churn: 'churn_size', offenders: 'repeat_offenders', storms: 'bugfix_storms', history: 'history_risk_score' };
const ABOUT: Record<TabId, string> = {
  churn: 'Large classes that change often and changed recently. Complexity is not part of it.',
  offenders: 'Classes that were fixed again and again.',
  storms: 'Classes with several fixes within a short time.',
  history: 'Deprecated: a study on eight repositories found that this score does not predict later fixes. Use Churn size instead. The score runs from 0 to 10, 10 is the highest risk.'
};
const wanted = parseParams(window.location.search).tab;
const tab = ref<string>(wanted && wanted in TABLES ? wanted : 'churn');
const current = computed(() => TABLES[tab.value as TabId]);

const STEPS: Step[] = [{ max: 24.999, label: 'below 25% fixes' }, { max: 49.999, label: '25 to 50%' }, { max: 74.999, label: '50 to 75%' }, { label: '75% or more' }];
interface Dot { cls: string; file: string; commits: number; loc: number; fixes: number; rank: number }
// both tables hold the same classes in the same order
const dots: Dot[] = (d?.classes.rows ?? []).map((c, i) => ({ cls: text(c, 'class'), file: text(c, 'filePath'), commits: num(c, 'commits'), loc: num(c, 'linesOfCode'), fixes: 100 * num(c, 'bugfixCommitRatio'), rank: ranked ? num(d!.churn.rows[i], 'churnSizeRank') : 0 }));
const drawn = dots.filter((p) => p.commits > 0 && p.loc > 0);
const marked = ref<string>();
const chosen = computed(() => drawn.find((p) => p.file === marked.value));
const grid = ref<InstanceType<typeof DataGrid>>();

/** The names stand from 88% of the width of the chart on; a longer one ends in an ellipsis. */
const chart = ref<HTMLElement>();
const nameWidth = ref(120);
const measure = () => { if (chart.value) nameWidth.value = Math.max(60, Math.floor(0.12 * chart.value.clientWidth) - 16); };
onMounted(() => { measure(); window.addEventListener('resize', measure); });
onBeforeUnmount(() => window.removeEventListener('resize', measure));

/** The names of some points, below or above each other where they would overlap: each on a line of its own, joined to its point. */
function names(points: Dot[]): object[] {
  const height = 340; // of the plot area in px, for the distance of two names
  const decades = Math.log10(Math.max(...drawn.map((p) => p.loc), 10));
  const y = (p: Dot) => height * (1 - Math.log10(p.loc) / Math.ceil(decades));
  const placed: { p: Dot; at: number }[] = [];
  for (const p of [...points].sort((a, b) => y(a) - y(b))) {
    const last = placed[placed.length - 1];
    placed.push({ p, at: last ? Math.max(y(p), last.at + 17) : y(p) });
  }
  return [{
    type: 'scatter', symbolSize: 1, silent: true, z: 9, itemStyle: { color: 'transparent' }, labelLine: { show: true, length2: 6, lineStyle: { color: css('--border-strong') } },
    labelLayout: (q: { dataIndex: number }) => ({ x: '88%', dy: placed[q.dataIndex].at - y(placed[q.dataIndex].p), moveOverlap: 'shiftY' }),
    data: placed.map(({ p }) => ({ value: [p.commits, p.loc], label: { show: true, position: 'right', color: css('--text'), fontSize: 12, width: nameWidth.value, overflow: 'truncate', formatter: simple(p.cls) } }))
  }];
}
const option = computed(() => {
  const named = new Set(ranked ? [...drawn].sort((a, b) => a.rank - b.rank).slice(0, 6).map((p) => p.file) : []);
  if (marked.value) named.add(marked.value);
  return {
    animation: false,
    legend: legendStyle(),
    grid: { left: 64, right: 190, top: 36, bottom: 48 },
    tooltip: { formatter: (p: { data: { dot: Dot } }) => `<b>${escapeHtml(simple(p.data.dot.cls))}</b><br>${plural(p.data.dot.commits, 'commit', 'commits')}<br>${count(p.data.dot.loc)} lines of code<br>${percent(p.data.dot.fixes)} fixes` },
    xAxis: axis('Commits (log)', { type: 'log', min: 1 }), yAxis: axis('Lines of Code (log)', { type: 'log', nameGap: 48 }),
    series: STEPS.map((s, i) => ({
      name: s.label, type: 'scatter', symbolSize: 10, color: stepColours(STEPS)[i], itemStyle: { borderColor: css('--surface'), borderWidth: 1 }, z: 2 + i,
      data: drawn.filter((p) => stepOf(p.fixes, STEPS) === i).map((p) => ({
        value: [p.commits, p.loc], dot: p, name: p.cls,
        ...(p.file === marked.value ? { symbolSize: 18, itemStyle: { borderColor: css('--accent'), borderWidth: 3 } } : {})
      }))
    } as object)).concat(names(drawn.filter((p) => named.has(p.file))))
  };
});
// the point and the row of the table mark each other
const show = () => void nextTick(() => grid.value?.selectWhere('filePath', marked.value));
function onPoint(data: unknown) {
  const file = (data as { dot?: Dot } | undefined)?.dot?.file;
  if (file) { marked.value = marked.value === file ? undefined : file; show(); }
}
const onRow = (row: object | null) => { marked.value = row ? text(row as Row, 'filePath') : undefined; };
watch(tab, show);
const HELP: HelpBlock[] = [
  { heading: 'What this page shows', text: 'Where a look is most likely worth the time. The chart shows every class by its commits and its size, the tables rank them by one question each.' },
  { heading: 'Reading the chart', text: 'Classes at the top right are large and change often. The colour is the share of fixes, from green for a low share to red for a high one. Both axes are logarithmic, so a step is ten times the one before.' },
  fixHelp(hasIssueTypes(d?.run)),
  { heading: 'Chart and table together', text: 'Click a point to mark the class in the open table, or a row to mark its point. The link in the table leads to the class on Metrics.' },
  { heading: 'What it does not say', text: 'The history does not know how complex a class is or whether a change was good. A high place is a reason to look, not a verdict.' },
  SORT_HELP
];
</script>

<template>
  <Layout page="risks" title="Risks" :error="loaded.error" wide :help="HELP">
    <template v-if="d">
      <section class="panel chart">
        <h3>Commits and size of the classes</h3>
        <div ref="chart"><EChart :option="option" height="440px" label="Classes by commits and lines of code" @point="onPoint" /></div>
        <p v-if="chosen" class="mark"><b>{{ simple(chosen.cls) }}</b> {{ plural(chosen.commits, 'commit', 'commits') }}, {{ count(chosen.loc) }} lines of code, {{ percent(chosen.fixes) }} fixes<template v-if="ranked">, Churn Size Rank {{ count(chosen.rank) }}</template> <a :href="link('metrics', { file: chosen.file })">Open on Metrics</a></p>
        <p v-else class="mark muted">{{ count(drawn.length) }} of {{ plural(dots.length, 'class', 'classes') }}<template v-if="drawn.length < dots.length">, the others have no commit in the read period</template>.<template v-if="ranked"> The names are the highest Churn Size Ranks.</template></p>
      </section>
      <Tabs v-model="tab" :tabs="TABS" />
      <EmptyState v-if="!current.available && tab === 'history'" title="No history risk in this run">
        <p>The History Risk Score needs to know who wrote the lines of today. Run the analysis with blame to get it. The other tables of this page do not need it.</p>
      </EmptyState>
      <MissingInsights v-else-if="!current.available" title="This list did not run" :names="[INSIGHT_OF[tab as TabId]]" />
      <template v-else>
        <p class="muted">{{ ABOUT[tab as TabId] }}</p>
        <DataGrid :key="tab" ref="grid" :rows="current.rows" :columns="current.columns" selectable empty="No class in this list" @select="onRow" @ready="show" />
      </template>
    </template>
  </Layout>
</template>

<style scoped>
.chart { margin-bottom: var(--space-4); }
.mark { margin: var(--space-2) 0 0; min-height: 1.5em; }
.mark a { margin-left: var(--space-2); }
</style>
