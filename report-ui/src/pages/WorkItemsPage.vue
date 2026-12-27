<script setup lang="ts">
import { computed, nextTick, ref } from 'vue';
import ClassMap, { type Mode } from '../components/ClassMap.vue';
import DataGrid from '../components/DataGrid.vue';
import EChart from '../components/EChart.vue';
import EmptyState from '../components/EmptyState.vue';
import Icon from '../components/Icon.vue';
import Layout from '../components/Layout.vue';
import MissingInsights from '../components/MissingInsights.vue';
import ShareBar from '../components/ShareBar.vue';
import { relativeName, rootPackage } from '../cells';
import { axis, css, legendStyle, stepColours, type Step } from '../chart';
import { guard, type Row } from '../data/loader';
import { loadTable } from '../data/tables';
import { count, percent, plural } from '../format';
import { arranged, columnsFor } from '../grid';
import { SORT_HELP, fixHelp, type HelpBlock } from '../help';
import { escapeHtml } from '../html';
import { parseParams } from '../links';
import { periodOf, periodsBetween } from '../periods';
import { hasIssueTypes, setting, commitUrl, itemUrl, loadRun, missingInsights, num, simple, text } from '../run';
import { askedClasses, positions, Trace } from '../trace';

const loaded = guard(() => ({ run: loadRun(), classes: loadTable('classes'), commits: loadTable('commits'), items: loadTable('work-items'), trace: new Trace() }));
const d = loaded.value;
const run = d?.run;
const missing = missingInsights(run, 'features', 'commit_messages');
const s = run?.summary;
const root = rootPackage();
const items: Row[] = d?.items.rows ?? [];
const itemsOf = d?.trace.itemsByCommit() ?? new Map<number, number[]>();
// the work items and the number of classes of a commit come from the trace
const commits: Row[] = (d?.commits.rows ?? []).map((r, i) => ({ ...r, workItems: (itemsOf.get(i) ?? []).map((k) => text(items[k], 'issueKey')).join(' '), classes: d!.trace.classesOfCommit(i).length }));
const classes = d?.classes.rows ?? [];
const params = parseParams(window.location.search);
const hasTickets = items.some((r) => r.issueKeyKind === 'ticket');

// ---- how good the mapping is ----------------------------------------------------------------------------------------
const share = (n: number) => percent(commits.length ? (100 * n) / commits.length : 0);
/** The commits that have at least [n] work items of a kind. */
const withKind = (kind: string, n: number) => [...itemsOf.values()].filter((list) => list.filter((k) => items[k].issueKeyKind === kind).length >= n).length;
const untyped = items.filter((r) => r.issueKeyKind === 'ticket' && !r.issueType).map((r) => text(r, 'issueKey'));
const QUALITY: [string, string, string][] = s ? [
  ...(hasTickets ? [['Commits with several tickets', count(withKind('ticket', 2)), 'They count for each of their tickets.'] as [string, string, string]] : []),
  ['Commits that got an item only from their merge', count(s.commitsKeyedByMerge), 'Their own message names none.'],
  ...(withKind('unknown', 1) > 0 ? [['Commits with a number of unknown kind', count(withKind('unknown', 1)), 'It is no pull request of the read period and matches no ticket system.'] as [string, string, string]] : []),
  ...(hasIssueTypes(run) ? [
    ['Tickets of the file that Git names', `${count(s.issueTypesInFile! - s.issueTypesNotInHistory!)} of ${count(s.issueTypesInFile!)}`, 'The file holds the whole project, Git only the read period. A ticket can also be done without its key in a message.'] as [string, string, string],
    ['Tickets in Git that the file does not have', count(untyped.length), untyped.slice(0, 6).join(', ') || 'Every ticket has a type.'] as [string, string, string]
  ] : [])
] : [];
const onlyOther = s ? s.commitsWithAnyKey - s.commitsWithTicket : 0;
const withoutKey = commits.length - (s?.commitsWithAnyKey ?? 0);
const PARTS = s ? (hasTickets
  ? [{ label: 'Names a ticket', value: s.commitsWithTicket, colour: '--level-ok' }, { label: 'Only a pull request or another number', value: onlyOther, colour: '--level-low' }, { label: 'No key', value: withoutKey, colour: '--none' }]
  : [{ label: 'Names a pull request or another number', value: onlyOther, colour: '--level-low' }, { label: 'No key', value: withoutKey, colour: '--none' }]) : [];

// ---- the type of work over time -------------------------------------------------------------------------------------
// The names of the types are those of the tracker: the bugs of the run first, then the three most frequent others.
const BUGS = new Set(((run && (setting(run, 'insights.issueTypes.bugTypes') as string[] | undefined)) ?? []).map((t) => t.trim().toLowerCase()));
const isBug = (type: string) => BUGS.has(type.toLowerCase());
const used = new Map<string, number>();
for (const r of commits) if (r.issueType && !isBug(text(r, 'issueType'))) used.set(text(r, 'issueType'), (used.get(text(r, 'issueType')) ?? 0) + 1);
const frequent = [...used].sort((a, b) => b[1] - a[1] || (a[0] < b[0] ? -1 : 1)).slice(0, 3).map(([t]) => t);
const TYPES = ['Bug', ...frequent, ...(used.size > frequent.length ? ['Other types'] : []), 'No type'];
const TYPE_COLOURS = ['--level-critical', '--level-ok', '--level-medium-fill', '--level-low', '--level-high'];
const colourOf = (i: number) => (TYPES[i] === 'No type' ? '--none' : TYPE_COLOURS[i]);
function typeOf(r: Row): number {
  const type = text(r, 'issueType');
  if (!type) return TYPES.length - 1;
  return isBug(type) ? 0 : frequent.includes(type) ? 1 + frequent.indexOf(type) : TYPES.indexOf('Other types');
}
const work = (() => {
  if (!hasIssueTypes(run) || commits.length === 0) return undefined;
  const dates = commits.map((r) => text(r, 'commitDate')).sort();
  const quarters = periodsBetween(dates[0], dates[dates.length - 1], 'quarter');
  const sums = TYPES.map(() => quarters.map(() => 0));
  for (const r of commits) sums[typeOf(r)][quarters.indexOf(periodOf(text(r, 'commitDate'), 'quarter'))]++;
  return {
    animation: false, legend: legendStyle(), grid: { left: 56, right: 8, top: 36, bottom: 28 }, tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    xAxis: axis('', { type: 'category', data: quarters, splitLine: { show: false } }), yAxis: axis('Commits', { type: 'value', nameGap: 40 }),
    series: TYPES.map((name, i) => ({ name, type: 'bar', stack: 't', barWidth: 40, color: css(colourOf(i)), itemStyle: { borderColor: css('--surface'), borderWidth: 1 }, data: sums[i] }))
  };
})();

// ---- the list, narrowed by a class ----------------------------------------------------------------------------------
const askedAt = askedClasses(classes, params);
const className = ref(askedAt.size > 0 ? text(classes[[...askedAt][0]], 'class') : '');
// a link names the file, a name typed here stands for every file of that name
const file = ref(params.file);
const classAsked = computed(() => askedClasses(classes, { file: file.value, class: className.value }));
const shown = computed(() => {
  if (classAsked.value.size === 0) return items;
  const found = d!.trace.itemsOf(classAsked.value);
  return items.filter((_, i) => found.has(i));
});
const typedClass = ref(className.value);
const tryClass = () => { if (typedClass.value === '' || positions(classes, 'class', typedClass.value).size > 0) { file.value = undefined; className.value = typedClass.value; } };
const { keys, hide } = arranged((d?.items.keys ?? []).filter((k) => k !== 'issueType' || hasIssueTypes(run)), ['issueKey', 'issueKeyKind', 'issueType', 'commits', 'bugfixCommits', 'classes', 'packages', 'authors', 'firstCommitDate', 'lastCommitDate', 'commitsFromMessage', 'commitsFromMerge']);
const columns = columnsFor(keys, items, { file: 'work-items', hide, sort: 'classes', labels: { issueKey: 'Work Item', issueKeyKind: 'Kind' } });
const grid = ref<InstanceType<typeof DataGrid>>();

// ---- one work item --------------------------------------------------------------------------------------------------
// at the start the widest item that is small enough to read
const start = params.item ? items.findIndex((r) => r.issueKey === params.item) : -1;
const unknown = params.item !== undefined && start < 0;
const readable = [...items.keys()].filter((i) => num(items[i], 'classes') <= 60 && (!hasTickets || items[i].issueKeyKind === 'ticket')).sort((a, b) => num(items[b], 'classes') - num(items[a], 'classes'))[0];
const position = ref(start >= 0 ? start : params.class || params.file || unknown ? undefined : readable);
const item = computed(() => (position.value === undefined ? undefined : items[position.value]));
const itemClasses = computed((): Row[] => (position.value === undefined ? [] : [...d!.trace.classesOf(position.value)].map(([i, n]) => ({ ...classes[i], itemCommits: n }))));
const itemCommits = computed((): Row[] => (position.value === undefined ? [] : d!.trace.commitsOf(position.value).map((c) => ({ ...commits[c.commit], origin: c.origin }))));
const MODES: Mode[] = [{ id: 'c', label: 'Commits of the work item', steps: [{ max: 1, label: '1' }, { max: 3, label: '2 to 3' }, { max: 9, label: '4 to 9' }, { label: '10 or more' }], value: (r) => num(r, 'itemCommits') }];
const commitColumns = columnsFor(['commitSha', 'commitDate', 'author', 'fixSource', 'origin', 'filesChanged', 'linesChanged', 'classes', 'workItems', 'commitRiskScore'], commits.map((r) => ({ ...r, origin: 'message' })), { file: 'commits', sort: '+commitDate', labels: { commitSha: 'Commit', origin: 'Named By', workItems: 'Work Items', classes: 'Classes' }, href: { commitSha: (r) => commitUrl(run!, text(r, 'commitSha')) } });
const itemClassColumns = columnsFor(['class', 'itemCommits', 'commits', 'linesOfCode', 'authors'], classes.map((r) => ({ ...r, itemCommits: 1 })), { file: 'classes', sort: 'itemCommits', labels: { itemCommits: 'Commits of the Work Item' } });
const url = computed(() => (item.value ? itemUrl(run!, text(item.value, 'issueKey'), d!.trace.linkOf(position.value!)) : undefined));
// The table hands out copies of its rows, so the work item is found by its key.
const positionOf = (key: string) => { const i = items.findIndex((r) => r.issueKey === key); return i < 0 ? undefined : i; };
const onRow = (row: object | null) => { if (row) position.value = positionOf(text(row as Row, 'issueKey')); };
const openItem = (key: string) => {
  position.value = positionOf(key);
  void nextTick(() => { grid.value?.selectWhere('issueKey', key); document.getElementById('item')?.scrollIntoView({ block: 'start' }); });
};
const openClass = (row: Row) => {
  className.value = typedClass.value = text(row, 'class');
  file.value = text(row, 'filePath');
  void nextTick(() => document.getElementById('items')?.scrollIntoView({ block: 'start' }));
};
const mark = () => { if (item.value) grid.value?.selectWhere('issueKey', text(item.value, 'issueKey')); if (start >= 0) document.getElementById('item')?.scrollIntoView({ block: 'start' }); };

// ---- items by package -----------------------------------------------------------------------------------------------
const MAX_ITEMS = 20;
const MAX_PACKAGES = 15;
const matrix = (() => {
  if (!d || items.length === 0) return undefined;
  const top = [...items.keys()].filter((i) => (!hasTickets || items[i].issueKeyKind === 'ticket') && num(items[i], 'classes') > 0).sort((a, b) => num(items[b], 'classes') - num(items[a], 'classes')).slice(0, MAX_ITEMS);
  const per = top.map((i) => { const m = new Map<string, number>(); for (const c of d.trace.classesOf(i).keys()) { const p = text(classes[c], 'package'); m.set(p, (m.get(p) ?? 0) + 1); } return m; });
  const sum = new Map<string, number>();
  for (const m of per) for (const [p, n] of m) sum.set(p, (sum.get(p) ?? 0) + n);
  const packages = [...sum].sort((a, b) => b[1] - a[1]).slice(0, MAX_PACKAGES).map(([p]) => p).sort();
  const steps: Step[] = [{ max: 2, label: '1 to 2 classes' }, { max: 9, label: '3 to 9' }, { max: 29, label: '10 to 29' }, { label: '30 or more' }];
  return {
    items: top.length, packages: packages.length, height: `${packages.length * 22 + 120}px`,
    option: {
      animation: false,
      tooltip: { formatter: (p: { data: { value: number[] } }) => `<b>${escapeHtml(text(items[top[p.data.value[0]]], 'issueKey'))}</b><br>${escapeHtml(relativeName(packages[p.data.value[1]], root))}<br>${plural(p.data.value[2], 'class', 'classes')} changed` },
      visualMap: { type: 'piecewise', orient: 'horizontal', left: 0, top: 0, itemWidth: 12, itemHeight: 12, textStyle: { color: css('--text') }, pieces: steps.map((s, i) => ({ gt: i === 0 ? undefined : steps[i - 1].max, lte: s.max, label: s.label, color: stepColours(steps)[i] })) },
      grid: { left: 300, right: 16, top: 36, bottom: 76 },
      xAxis: axis('', { type: 'category', data: top.map((i) => items[i].issueKey), axisLabel: { color: css('--text'), rotate: 45, interval: 0 }, splitLine: { show: true, lineStyle: { color: css('--border') } } }),
      yAxis: axis('', { type: 'category', inverse: true, data: packages.map((p) => relativeName(p, root)), axisLabel: { color: css('--text'), width: 285, overflow: 'truncate', interval: 0 }, splitLine: { show: true, lineStyle: { color: css('--border') } } }),
      series: [{ type: 'heatmap', itemStyle: { borderColor: css('--surface'), borderWidth: 1 }, data: per.flatMap((m, x) => packages.flatMap((p, y) => (m.has(p) ? [{ value: [x, y, m.get(p)!], name: text(items[top[x]], 'issueKey') }] : []))) }]
    }
  };
})();
const HELP: HelpBlock[] = [
  { heading: 'What this page shows', text: 'A work item is a pull request or a ticket that commits name. The page follows it to its commits and classes, and from a class back to its work items.' },
  { heading: 'How good is the mapping', text: 'Every figure here rests on keys in messages. Read the first block before you use the numbers: a commit without a key is missing on this page.' },
  { heading: 'Following a work item', text: 'Click a row of the table to see its commits and its classes below. The button opens it at its tracker. Click a class on the map to see all work items that changed it.' },
  fixHelp(hasIssueTypes(run)),
  { heading: 'Fixes of a work item', text: 'Fixes counts the commits of a work item that are fixes, and Fix Source in its list of commits says why. A pull request has no type of its own, its commits take it from their ticket.' },
  { heading: 'Type of a ticket', text: 'The type comes from a file exported from the tracker and is the opinion of the reporter.' },
  SORT_HELP
];
</script>

<template>
  <Layout page="work-items" title="Work Items" :error="loaded.error" wide :help="HELP">
    <MissingInsights v-if="missing.length > 0" title="No work items in this run" :names="missing" />
    <EmptyState v-else-if="d && items.length === 0" title="No commit names a work item">
      <p>None of the {{ count(commits.length) }} commits has a key that a pattern of this run finds, neither in its message nor in the message of its merge.</p>
      <p>If the repository uses tickets or pull requests, the patterns of the run do not fit. The limits on <a href="legend.html?tab=limits">the Legend</a> show the patterns that were used.</p>
    </EmptyState>
    <template v-else-if="d && s">
      <h2>How good is the mapping?</h2>
      <section class="panel">
        <ShareBar label="Commits by the key they name" :parts="PARTS" />
        <table class="plain"><tbody><tr v-for="[what, value, about] in QUALITY" :key="what"><td>{{ what }}</td><td class="num"><b>{{ value }}</b></td><td class="muted">{{ about }}</td></tr></tbody></table>
      </section>

      <template v-if="work">
        <h2>Do we fix or do we build?</h2>
        <section class="panel">
          <EChart :option="work" height="320px" label="Commits per quarter by the type of their ticket" />
          <p><b>{{ share(s.bugfixCommitsMatched) }} of the commits are fixes:</b> {{ count(s.bugfixCommitsByTicket ?? 0) }} by a ticket that is a bug, {{ count(s.bugfixCommitsMatched - (s.bugfixCommitsByTicket ?? 0)) }} by their message, because no ticket of theirs is in the file.</p>
        </section>
      </template>
      <p v-else class="muted types">The run has no file of issue types, so {{ share(s.bugfixCommitsMatched) }} of the commits count as fixes by their message alone ({{ count(s.bugfixCommitsMatched) }}).</p>

      <h2 id="items">{{ plural(shown.length, 'work item', 'work items') }}<template v-if="classAsked.size > 0"> that changed {{ simple(className) }}</template></h2>
      <p class="muted">Click a row: the block below the table shows which classes and commits belong to that work item.</p>
      <p class="choose"><label>Work items of a class <input v-model="typedClass" list="classes" type="search" placeholder="Name of a class" @change="tryClass" @input="tryClass" /></label>
        <datalist id="classes"><option v-for="c in classes" :key="text(c, 'filePath')" :value="text(c, 'class')" /></datalist>
        <button v-if="className" type="button" class="btn-quiet" @click="className = typedClass = ''; file = undefined"><Icon name="close" />Show all work items</button></p>
      <DataGrid ref="grid" :page-size="10" :rows="shown" :columns="columns" selectable empty="No work item changed this class" @select="onRow" @ready="mark" />

      <p v-if="unknown && !item" class="muted">{{ params.item }} is no work item of this run.</p>
      <section v-if="item" id="item" class="panel item">
        <h3>{{ item.issueKey }}</h3>
        <p class="line">{{ item.issueKeyKind }}<template v-if="item.issueType">, type {{ item.issueType }}</template>, {{ plural(num(item, 'commits'), 'commit', 'commits') }} ({{ plural(num(item, 'bugfixCommits'), 'fix', 'fixes') }}) by {{ plural(num(item, 'authors'), 'author', 'authors') }}, {{ plural(num(item, 'classes'), 'class', 'classes') }} in {{ plural(num(item, 'packages'), 'package', 'packages') }}, {{ item.firstCommitDate }} to {{ item.lastCommitDate }}
          <a v-if="url" class="btn-tool" :href="url" target="_blank" rel="noopener noreferrer">Open {{ item.issueKey }}</a></p>
        <h4>{{ itemClasses.length > 0 ? 'Classes it changed' : 'No classes to show' }}</h4>
        <p v-if="itemClasses.length > 0" class="muted small">Click a class to list all work items that changed it.</p>
        <ClassMap v-if="itemClasses.length > 0" :rows="itemClasses" :modes="MODES" height="320px" @pick="openClass" />
        <p v-else class="muted">It changed no class of today: other files only, or classes that no longer exist.</p>
        <h4>Commits</h4>
        <DataGrid :key="'c' + position" :page-size="5" :rows="itemCommits" :columns="commitColumns" />
        <template v-if="itemClasses.length > 0"><h4>The same classes as a table</h4><DataGrid :key="'k' + position" :page-size="5" :rows="itemClasses" :columns="itemClassColumns" selectable @select="(r) => r && openClass(r as Row)" /></template>
      </section>

      <template v-if="matrix && matrix.items > 0">
        <h2>Where the widest {{ hasTickets ? 'tickets' : 'work items' }} reach</h2>
        <section class="panel">
          <p class="muted small">The {{ matrix.items }} {{ hasTickets ? 'tickets' : 'work items' }} with the most classes and the {{ matrix.packages }} packages they change most. An empty column reaches only other packages.</p>
          <EChart :option="matrix.option" :height="matrix.height" label="Work items by package" @point="(p) => openItem((p as { name: string }).name)" />
        </section>
      </template>
    </template>
  </Layout>
</template>

<style scoped>
.plain { border-collapse: collapse; width: 100%; margin-top: var(--space-3); }
.plain td { padding: var(--space-1) var(--space-3) var(--space-1) 0; border-bottom: 1px solid var(--border); vertical-align: top; }
.plain .num { white-space: nowrap; }
.types { margin-top: var(--space-3); }
.choose { display: flex; align-items: center; gap: var(--space-3); }
.choose input { width: 520px; max-width: 50vw; margin-left: var(--space-2); }
.item { margin-top: var(--space-3); scroll-margin-top: var(--space-3); }
.line .btn-tool { margin-left: var(--space-3); }
h4 { margin: var(--space-3) 0 var(--space-2); font-size: var(--fs-2); }
</style>
