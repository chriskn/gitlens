<script setup lang="ts">
import { computed, ref, shallowRef } from 'vue';
import ClassMap, { type Mode } from '../components/ClassMap.vue';
import DataGrid from '../components/DataGrid.vue';
import EChart from '../components/EChart.vue';
import EmptyState from '../components/EmptyState.vue';
import FoldPanel from '../components/FoldPanel.vue';
import Icon from '../components/Icon.vue';
import Kpis from '../components/Kpis.vue';
import Layout from '../components/Layout.vue';
import Modal from '../components/Modal.vue';
import Tabs from '../components/Tabs.vue';
import { rootPackage, shortPackage } from '../cells';
import { axis, css } from '../chart';
import { guard, type Row } from '../data/loader';
import { loadTable } from '../data/tables';
import { count, duration, percent, plural } from '../format';
import { arranged, columnsFor } from '../grid';
import { SORT_HELP, type HelpBlock } from '../help';
import { escapeHtml } from '../html';
import { parseParams } from '../links';
import { simulate, splitAuthors, type Owned } from '../offboard';
import { loadRun, num, setting, text } from '../run';

const loaded = guard(() => ({ run: loadRun(), classes: loadTable('classes'), ownership: loadTable('ownership'), truck: loadTable('truck-factor'), authors: loadTable('authors') }));
const d = loaded.value;
const root = rootPackage();
const available = d?.ownership.available ?? false;
const rows = d?.ownership.rows ?? [];
const owned = rows.filter((r) => r.doaMainAuthor);
const names = new Set([...rows.map((r) => text(r, 'doaMainAuthor')), ...(d?.authors.rows ?? []).map((r) => text(r, 'author'))]);
const authorsOf = (r: Row) => splitAuthors(text(r, 'doaAuthors'), names);
const files: Owned[] = owned.map((r) => ({ path: text(r, 'filePath'), authors: authorsOf(r) }));
const byPath = new Map(rows.map((r) => [text(r, 'filePath'), r]));
const coverage = d ? Number(setting(d.run, 'insights.truckFactor.coverage')) : 0.5;

// ---- leaving --------------------------------------------------------------------------------------------------------
const holds = new Map<string, { files: number; alone: number }>();
for (const f of files) for (const a of f.authors) {
  const h = holds.get(a) ?? { files: 0, alone: 0 };
  h.files++;
  if (f.authors.length === 1) h.alone++;
  holds.set(a, h);
}
const people = [...holds].sort((a, b) => b[1].files - a[1].files || (a[0] < b[0] ? -1 : 1));
const asked = parseParams(window.location.search).author?.split(',').filter((a) => holds.has(a));
const leaving = ref<string[]>(asked?.length ? asked : people.slice(0, 1).map(([a]) => a));
const find = ref('');
const MAX_PEOPLE = 12;
const listed = computed(() => {
  const hit = people.filter(([a]) => a.toLowerCase().includes(find.value.trim().toLowerCase()));
  const top = hit.slice(0, MAX_PEOPLE);
  return [...top, ...people.filter(([a]) => leaving.value.includes(a) && !top.some(([b]) => a === b))];
});
const result = computed(() => simulate(files, new Set(leaving.value), coverage));
const NO_PACKAGE = 'files without a package';
/** The first two levels of the package below the root package. */
const area = (r: Row | undefined) => (r && text(r, 'package') ? shortPackage(text(r, 'package'), root, 2) : NO_PACKAGE);
const MAX_AREAS = 14;
const areas = computed(() => {
  const m = new Map<string, { lost: number; all: number }>();
  const lost = new Set(result.value.orphaned.map((f) => f.path));
  for (const f of files) {
    const key = area(byPath.get(f.path));
    const a = m.get(key) ?? { lost: 0, all: 0 };
    a.all++;
    if (lost.has(f.path)) a.lost++;
    m.set(key, a);
  }
  return [...m].filter(([, a]) => a.lost > 0).sort((a, b) => b[1].lost - a[1].lost);
});
const bars = computed(() => {
  const shown = areas.value.slice(0, MAX_AREAS);
  return {
    animation: false, grid: { left: 210, right: 110, top: 4, bottom: 44 },
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' }, formatter: (p: { dataIndex: number }[]) => { const [n, a] = shown[p[0].dataIndex]; return `<b>${escapeHtml(n)}</b><br>${count(a.lost)} of ${plural(a.all, 'file', 'files')} left without an author`; } },
    xAxis: axis('Files left without an author', { type: 'value', minInterval: 1 }), yAxis: axis('', { type: 'category', inverse: true, data: shown.map(([n]) => n), splitLine: { show: false }, axisLabel: { color: css('--text'), width: 195, overflow: 'truncate' } }),
    series: [{ type: 'bar', barWidth: 16, color: css('--data'), itemStyle: { borderRadius: [0, 4, 4, 0] }, label: { show: true, position: 'right', color: css('--text'), formatter: (q: { dataIndex: number }) => `${count(shown[q.dataIndex][1].lost)} of ${count(shown[q.dataIndex][1].all)}` }, data: shown.map(([, a]) => a.lost) }]
  };
});
const barHeight = computed(() => `${Math.min(areas.value.length, MAX_AREAS) * 26 + 60}px`);
const orphanKeys = ['class', 'filePath', 'doaAuthors', 'blameLines'];
const orphanRows = computed(() => result.value.orphaned.map((f) => byPath.get(f.path)!));
const orphansOpen = ref(false);
const orphanColumns = columnsFor(orphanKeys, owned, { file: 'ownership', sort: 'blameLines' });

// ---- map and tables -------------------------------------------------------------------------------------------------
const merged = (d?.classes.rows ?? []).map((c) => ({ ...c, ...(byPath.get(text(c, 'filePath')) ?? {}), package: c.package, class: c.class }) as Row);
const MODES: Mode[] = [
  { id: 'authors', label: 'Authors who know the class', steps: [{ max: 1, label: '1' }, { max: 2, label: '2' }, { label: '3 or more' }], flip: true, value: (r) => num(r, 'doaAuthorCount') || null, none: 'not changed in the read period' },
  { id: 'inactive', label: 'Main author', steps: [{ max: 0, label: 'active' }, { label: 'inactive' }], value: (r) => (r.doaMainAuthor ? Number(r.doaMainAuthorInactive === true) : null), none: 'not changed in the read period' }
];
const fileGrid = ref<InstanceType<typeof DataGrid>>();
// the classes among the files the table shows, so a filter there narrows the map
const mapRows = shallowRef<Row[]>();
function openMap() {
  const paths = new Set(((fileGrid.value?.visibleRows() ?? []) as Row[]).map((r) => text(r, 'filePath')));
  mapRows.value = merged.filter((r) => paths.has(text(r, 'filePath')));
}
const tab = ref('files');
const ok = arranged(d?.ownership.keys ?? [], ['class', 'doaMainAuthor', 'doaAuthorCount', 'doaMainAuthorInactive', 'singleAuthorFile', 'blameMinorContributors', 'blameLines']);
const ownershipColumns = columnsFor(ok.keys, rows, { file: 'ownership', hide: ok.hide, sort: 'blameLines' });
const truckRows = (d?.truck.rows ?? []).filter((r) => r.scope === 'PACKAGE');
const truckColumns = columnsFor(['scopeName', 'files', 'truckFactor', 'authors'], truckRows, { file: 'truck-factor', sort: 'files', labels: { scopeName: 'Package' } });
const project = d?.truck.rows.find((r) => r.scope === 'PROJECT');
const share = (test: (r: Row) => boolean) => percent(owned.length ? (100 * owned.filter(test).length) / owned.length : 0);
const KPIS = [
  { label: 'Truck Factor', value: project ? count(num(project, 'truckFactor')) : '', note: `of ${plural(num(project ?? {}, 'authors'), 'author', 'authors')} with a file` },
  { label: 'Files with a known author', value: count(owned.length), note: `of ${count(rows.length)}, the others did not change in the read period` },
  { label: 'Only one author ever', value: share((r) => r.singleAuthorFile === true), note: 'of the files with a known author' },
  { label: 'Main author inactive', value: share((r) => r.doaMainAuthorInactive === true), note: `no commit within ${d ? duration(String(setting(d.run, 'insights.mainAuthorInactivePeriod'))) : ''} before the end` }
];
const HELP: HelpBlock[] = [
  { heading: 'What this page shows', text: 'Who knows which files, and what is lost when somebody leaves. An author of a file is a person with a high degree of authorship, not everybody who touched it.' },
  { heading: 'What if somebody leaves', text: 'Choose one or more people. The page counts the files that keep no author and computes the Truck Factor again. Nothing is written into the report.' },
  { heading: 'Truck Factor', text: 'The number of people who must leave until too few files have an author. The share is a setting of the run, half of the files at the start. A low number means that the knowledge sits with few people.' },
  { heading: 'Treemap', text: 'Treemap opens a map of the classes among the files the table shows, so a filter narrows it. The area is Lines of Code. Red is a class that only one author knows, or whose main author is inactive.' },
  { heading: 'What it is not', text: 'Knowledge from reviews, talks and documents leaves no trace in Git. The page describes the risk of a file, it does not measure a person.' },
  SORT_HELP
];
</script>

<template>
  <Layout page="ownership" title="Ownership" :error="loaded.error" wide :help="HELP">
    <EmptyState v-if="d && !available" title="No ownership data in this run">
      <p>This page shows who knows which files, the Truck Factor and what is lost when somebody leaves. It needs to know who wrote the lines of today, and this run did not ask for that.</p>
      <p>Run the analysis with blame to fill the page. It takes longer, because Git looks at every line. Who committed what is on Authors, also without blame.</p>
    </EmptyState>
    <template v-else-if="d">
      <Kpis :items="KPIS" />
      <h2>What if somebody leaves?</h2>
      <div class="leave">
        <section class="panel">
          <h3>Who leaves</h3>
          <input v-model="find" type="search" placeholder="Find a person" aria-label="Find a person" />
          <ul>
            <li v-for="[name, h] in listed" :key="name"><label><input v-model="leaving" type="checkbox" :value="name" /> <span class="mono">{{ name }}</span></label><span class="muted small">{{ plural(h.files, 'file', 'files') }}, {{ count(h.alone) }} alone</span></li>
          </ul>
          <p class="muted small">{{ people.length > MAX_PEOPLE ? `The ${MAX_PEOPLE} with the most files of ${count(people.length)}. ` : '' }}<button type="button" class="btn-quiet" :disabled="leaving.length === 0" @click="leaving = []"><Icon name="reset" />Clear</button></p>
        </section>
        <section class="panel">
          <h3>What is lost</h3>
          <div class="figures">
            <div><div class="kpi">{{ count(result.orphaned.length) }}</div><div class="kpi-label">of {{ count(result.files) }} files left without an author</div></div>
            <div><div class="kpi">{{ count(result.affected.length) }}</div><div class="kpi-label">files lose at least one author</div></div>
            <div><div class="kpi">{{ result.before }} → {{ result.after }}</div><div class="kpi-label">Truck Factor</div></div>
          </div>
          <p v-if="project && num(project, 'truckFactor') !== result.before" class="muted small">Two people of this run have the same name and count as one here, so the first number is not the Truck Factor of the project ({{ count(num(project, 'truckFactor')) }}).</p>
          <template v-if="areas.length > 0">
            <EChart :option="bars" :height="barHeight" label="Files left without an author by package" />
            <p v-if="areas.length > MAX_AREAS" class="muted small">The {{ MAX_AREAS }} packages with the most files left without an author, of {{ count(areas.length) }}.</p>
          </template>
          <p v-else class="muted">{{ leaving.length === 0 ? 'Choose a person.' : 'Every file keeps an author.' }}</p>
        </section>
      </div>
      <FoldPanel v-if="orphanRows.length > 0" class="orphans" title="Files left without an author" what="table" :open="orphansOpen" @toggle="orphansOpen = !orphansOpen">
        <template #title><span class="muted">({{ count(orphanRows.length) }})</span></template>
        <DataGrid v-if="orphansOpen" :page-size="10" :rows="orphanRows" :columns="orphanColumns" />
      </FoldPanel>

      <h2>Who knows the files and packages</h2>
      <Tabs v-model="tab" :tabs="[{ id: 'files', label: 'Files', count: rows.length }, { id: 'truck', label: 'Truck Factor by package', count: truckRows.length }]" />
      <DataGrid v-if="tab === 'files'" ref="fileGrid" :rows="rows" :columns="ownershipColumns">
        <template #toolbar><button type="button" class="btn-tool" title="Treemap of the classes among the files the table shows" @click="openMap"><Icon name="treemap" />Treemap</button></template>
      </DataGrid>
      <DataGrid v-else :rows="truckRows" :columns="truckColumns" />
      <Modal v-if="mapRows" full title="Treemap: where knowledge is thin" @close="mapRows = undefined"><ClassMap :rows="mapRows" :modes="MODES" height="calc(100vh - 160px)" /></Modal>
    </template>
  </Layout>
</template>

<style scoped>
.leave { display: grid; grid-template-columns: 360px minmax(0, 1fr); gap: var(--space-3); }
@media (max-width: 1000px) { .leave { grid-template-columns: minmax(0, 1fr); } }
input[type='search'] { width: 100%; }
ul { list-style: none; margin: var(--space-2) 0; padding: 0; }
li { display: flex; justify-content: space-between; align-items: center; gap: var(--space-2); padding: 3px 0; border-bottom: 1px solid var(--border); }
.figures { display: flex; flex-wrap: wrap; gap: var(--space-5); margin-bottom: var(--space-3); }
.orphans { margin-top: var(--space-3); }
</style>
