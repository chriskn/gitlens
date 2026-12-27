<script setup lang="ts">
import { computed, ref } from 'vue';
import DataGrid from '../components/DataGrid.vue';
import EmptyState from '../components/EmptyState.vue';
import Layout from '../components/Layout.vue';
import NetGraph, { type NetEdge, type NetNode } from '../components/NetGraph.vue';
import MissingInsights from '../components/MissingInsights.vue';
import Tabs from '../components/Tabs.vue';
import { guard, type Row } from '../data/loader';
import { loadTable } from '../data/tables';
import { count, plural } from '../format';
import { columnsFor } from '../grid';
import { SORT_HELP, type HelpBlock } from '../help';
import { link, parseParams } from '../links';
import { loadRun, missingInsights, num, text } from '../run';
import { vFill } from '../rangeFill';

const loaded = guard(() => ({ run: loadRun(), authors: loadTable('authors'), pairs: loadTable('author-graph'), cross: loadTable('cross-owner'), late: loadTable('late-night') }));
const d = loaded.value;
const missing = missingInsights(d?.run, 'authors', 'author_graphs');
const noPairs = missing.includes('author_graphs');
const authors = d?.authors.rows ?? [];
const pairs = d?.pairs.rows ?? [];
const known = new Map(authors.map((a) => [text(a, 'author'), a]));
const bots = new Set(authors.filter((a) => a.automatedAuthor).map((a) => text(a, 'author')));
const withBots = ref(false);

// ---- the network: the pairs with the most shared files, few enough to read ------------------------------------------
const MAX_PEOPLE = 30;
const usable = computed(() => pairs.filter((r) => withBots.value || !(bots.has(text(r, 'authorA')) || bots.has(text(r, 'authorB')))));
const highest = computed(() => Math.max(1, ...usable.value.map((r) => num(r, 'sharedFiles'))));
const peopleFrom = (min: number) => new Set(usable.value.filter((r) => num(r, 'sharedFiles') >= min).flatMap((r) => [text(r, 'authorA'), text(r, 'authorB')]));
/** The smallest number of shared files that leaves at most [MAX_PEOPLE] people. */
const lowest = computed(() => {
  const values = [...new Set(usable.value.map((r) => num(r, 'sharedFiles')))].sort((a, b) => a - b);
  return values.find((v) => peopleFrom(v).size <= MAX_PEOPLE) ?? highest.value;
});
const asked = ref<number>();
const min = computed({ get: () => Math.min(highest.value, Math.max(lowest.value, asked.value ?? 0)), set: (v: number) => { asked.value = v; } });
const drawn = computed(() => usable.value.filter((r) => num(r, 'sharedFiles') >= min.value));
const nodes = computed((): NetNode[] => [...peopleFrom(min.value)].map((name) => {
  const a = known.get(name) ?? {};
  return { id: name, label: name, size: num(a, 'classes'), kind: bots.has(name) ? 'muted' : undefined, tip: `${name}: ${plural(num(a, 'classes'), 'class', 'classes')}, ${plural(num(a, 'commits'), 'commit', 'commits')}` };
}));
const edges = computed((): NetEdge[] => drawn.value.map((r) => ({ a: text(r, 'authorA'), b: text(r, 'authorB'), weight: num(r, 'sharedFiles'), tip: `${text(r, 'authorA')} and ${text(r, 'authorB')}: ${plural(num(r, 'sharedFiles'), 'shared file', 'shared files')}, ${plural(num(r, 'coAuthoredCommits'), 'commit', 'commits')} written together` })));

// ---- tables ---------------------------------------------------------------------------------------------------------
const params = parseParams(window.location.search);
const tab = ref(params.tab ?? 'authors');
const grid = ref<InstanceType<typeof DataGrid>>();
const commits = { author: (r: Row) => link('commits', { author: text(r, 'author') }) };
const TABLES: Record<string, { rows: Row[]; columns: ReturnType<typeof columnsFor>; about: string }> = d ? {
  authors: { rows: authors, columns: columnsFor(d.authors.keys, authors, { file: 'authors', sort: 'commits', href: commits }), about: 'One row per person of the read period. Commits says nothing about the work behind them.' },
  pairs: { rows: pairs, columns: columnsFor(d.pairs.keys, pairs, { file: 'author-graph', sort: 'sharedFiles' }), about: 'Two people who changed the same files, and how often they wrote a commit together.' },
  cross: { rows: d.cross.rows, columns: columnsFor(d.cross.keys, d.cross.rows, { file: 'cross-owner', sort: 'commitsOnOwnedFiles' }), about: 'Commits on files whose main author is somebody else.' },
  late: { rows: d.late.rows, columns: columnsFor(d.late.keys, d.late.rows, { file: 'late-night', sort: 'lateNightCommits' }), about: 'Commits at night and at the weekend in the local time of the author. The clock of a computer can be wrong, and working hours differ. Do not use it to judge a person.' }
} : {};
if (!(tab.value in TABLES)) tab.value = 'authors';
const TABS = [
  { id: 'authors', label: 'Authors', count: d?.authors.available ? authors.length : undefined }, { id: 'pairs', label: 'Pairs', count: noPairs ? undefined : pairs.length },
  { id: 'cross', label: 'Files of others', count: noPairs ? undefined : d?.cross.rows.length }, { id: 'late', label: 'Late night and weekend', count: noPairs ? undefined : d?.late.rows.length }
];
function pick(name: string) {
  tab.value = 'authors';
  requestAnimationFrame(() => grid.value?.selectWhere('author', name));
}
const HELP: HelpBlock[] = [
  { heading: 'What this page shows', text: 'Who works on what, and who works on the same files. It can show who may need to talk to each other, it does not measure anybody.' },
  { heading: 'Network', text: 'A circle is a person, a line joins two people who changed the same files. A larger circle changed more classes, a thicker line has more shared files. Click a circle to find the person in the table.' },
  { heading: 'Shared files', text: 'The slider sets how many files two people must share to be drawn. It starts where the picture stays readable.' },
  { heading: 'Names', text: 'People are pseudonyms unless the run was told to show names. Bots are recognised by name and address and are left out of the network at the start.' },
  SORT_HELP
];
</script>

<template>
  <Layout page="authors" title="Authors" :error="loaded.error" wide :help="HELP">
    <template v-if="d">
      <MissingInsights v-if="missing.length > 0" title="A part of this page did not run" :names="missing" />
      <EmptyState v-if="usable.length === 0 && !noPairs" title="Nobody shares a file"><p>No two people changed the same file in the read period, so there is no network to draw.</p></EmptyState>
      <section v-else-if="!noPairs" class="panel">
        <h3>People who work on the same files</h3>
        <div class="controls">
          <label v-if="lowest < highest">At least <b>{{ plural(min, 'shared file', 'shared files') }}</b> <input v-model.number="min" v-fill type="range" :min="lowest" :max="highest" /></label>
          <label v-if="bots.size > 0"><input v-model="withBots" type="checkbox" /> Show bots</label>
          <span class="muted">{{ plural(nodes.length, 'person', 'people') }} and {{ plural(edges.length, 'pair', 'pairs') }} of {{ count(authors.length) }} and {{ count(pairs.length) }}</span>
        </div>
        <NetGraph :nodes="nodes" :edges="edges" height="520px" label="People who changed the same files" @pick="pick" />
      </section>
      <h2>Commits and collaboration per person</h2>
      <Tabs v-model="tab" :tabs="TABS" />
      <p class="muted">{{ TABLES[tab].about }}</p>
      <DataGrid :key="tab" ref="grid" :rows="TABLES[tab].rows" :columns="TABLES[tab].columns" selectable empty="No rows" />
    </template>
  </Layout>
</template>

<style scoped>
.controls { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-4); }
.controls label { display: inline-flex; align-items: center; gap: var(--space-2); }
input[type='range'] { width: 220px; }
</style>
