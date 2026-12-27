<script setup lang="ts">
import { computed, nextTick, ref, shallowRef } from 'vue';
import ClassMap, { type Mode } from '../components/ClassMap.vue';
import DataGrid from '../components/DataGrid.vue';
import Icon from '../components/Icon.vue';
import Layout from '../components/Layout.vue';
import Modal from '../components/Modal.vue';
import { relativeName, rootPackage } from '../cells';
import { guard, type Row } from '../data/loader';
import { loadTable } from '../data/tables';
import { count, percent } from '../format';
import { arranged, columnsFor } from '../grid';
import { SORT_HELP, fixHelp, type HelpBlock } from '../help';
import { link, parseParams } from '../links';
import { hasIssueTypes, loadRun, num, simple, text } from '../run';
import { askedClasses } from '../trace';

const loaded = guard(() => ({ run: loadRun(), packages: loadTable('packages'), classes: loadTable('classes') }));
const d = loaded.value;
const params = parseParams(window.location.search);
const root = rootPackage();

const [at] = askedClasses(d?.classes.rows ?? [], params);
const start = d?.classes.rows[at];
const pkg = ref<string | undefined>(start ? text(start, 'package') : params.pkg);
const chosen = ref<Row | undefined>(start);
const packageGrid = ref<InstanceType<typeof DataGrid>>();
const classGrid = ref<InstanceType<typeof DataGrid>>();
const classRows = computed(() => (d?.classes.rows ?? []).filter((r) => pkg.value === undefined || r.package === pkg.value));

const pk = arranged(d?.packages.keys ?? [], ['package', 'classes', 'linesOfCode', 'commits', 'linesChurned', 'bugfixCommits', 'authors', 'majorityAuthorCount', 'coChangedPackages']);
const packageColumns = columnsFor(pk.keys, d?.packages.rows ?? [], { file: 'packages', hide: pk.hide, sort: 'commits' });
const ck = arranged(d?.classes.keys ?? [], ['class', 'linesOfCode', 'commits', 'linesChurned', 'bugfixCommits', 'bugfixCommitRatio', 'authors', 'daysSinceLastChange', 'mainAuthorByCommits']);
const classColumns = columnsFor(ck.keys, d?.classes.rows ?? [], { file: 'classes', hide: ck.hide, sort: 'commits' });

function pickPackage(row: object | null) {
  pkg.value = row ? text(row as Row, 'package') : undefined;
  if (chosen.value && pkg.value !== undefined && chosen.value.package !== pkg.value) chosen.value = undefined;
}
function clearPackage() {
  packageGrid.value?.clearSelection();
  pkg.value = undefined;
}
const pickClass = (row: object | null) => { chosen.value = (row as Row | null) ?? undefined; };
const ready = () => void nextTick(() => {
  packageGrid.value?.selectWhere('package', pkg.value);
  classGrid.value?.selectWhere('filePath', chosen.value ? text(chosen.value, 'filePath') : undefined);
});

// The treemap has two levels and shows what the tables show: a filter there narrows it.
type MapLevel = 'packages' | 'classes';
const map = ref<MapLevel>();
const mapRows = shallowRef<Row[]>([]);
async function openMap(level: MapLevel) {
  await nextTick(); // the class table follows the chosen package first
  const packages = (packageGrid.value?.visibleRows() ?? []) as Row[];
  if (level === 'packages') {
    mapRows.value = packages;
  } else {
    const names = new Set(packages.map((r) => text(r, 'package')));
    mapRows.value = ((classGrid.value?.visibleRows() ?? []) as Row[]).filter((r) => names.has(text(r, 'package')));
  }
  map.value = level;
}
function pickOnMap(row: Row) {
  if (map.value === 'packages') pickPackage(row); else chosen.value = row;
  ready();
}
const mapTitle = computed(() => (map.value === 'packages' ? 'Treemap of the packages' : `Treemap of the classes: ${pkg.value === undefined ? 'all packages' : relativeName(pkg.value, root) || '(default)'}`));
const mapSelected = computed(() => (map.value === 'packages' ? pkg.value : chosen.value ? text(chosen.value, 'filePath') : undefined));
const MODES: Mode[] = [
  { id: 'commits', label: 'Commits', steps: [{ max: 2, label: '1 to 2' }, { max: 9, label: '3 to 9' }, { max: 24, label: '10 to 24' }, { label: '25 or more' }], value: (r) => num(r, 'commits') || null, none: 'not changed' },
  { id: 'fixes', label: 'Share of fixes in %', steps: [{ max: 24.999, label: 'below 25' }, { max: 49.999, label: '25 to 50' }, { max: 74.999, label: '50 to 75' }, { label: '75 or more' }], value: (r) => (r.commits ? 100 * num(r, 'bugfixCommitRatio') : null), none: 'not changed' },
  { id: 'authors', label: 'Authors', steps: [{ max: 1, label: '1' }, { max: 3, label: '2 to 3' }, { max: 6, label: '4 to 6' }, { label: '7 or more' }], value: (r) => num(r, 'authors') || null, none: 'not changed' },
  { id: 'age', label: 'Days since last change', steps: [{ max: 30, label: 'up to 30' }, { max: 90, label: '31 to 90' }, { max: 365, label: '91 to 365' }, { label: 'more than 365' }], value: (r) => (r.commits ? num(r, 'daysSinceLastChange') : null), none: 'not changed' }
];
// A package collects the commits of its classes, so its steps for commits and authors are wider.
const PACKAGE_MODES: Mode[] = [
  { id: 'commits', label: 'Commits', steps: [{ max: 4, label: '1 to 4' }, { max: 19, label: '5 to 19' }, { max: 49, label: '20 to 49' }, { label: '50 or more' }], value: (r) => num(r, 'commits') || null, none: 'not changed' },
  MODES[1],
  { id: 'authors', label: 'Authors', steps: [{ max: 1, label: '1' }, { max: 4, label: '2 to 4' }, { max: 9, label: '5 to 9' }, { label: '10 or more' }], value: (r) => num(r, 'authors') || null, none: 'not changed' },
  MODES[3]
];
const FACTS = computed((): [string, string][] => {
  const r = chosen.value;
  return r ? [
    ['Package', relativeName(text(r, 'package'), root)], ['File', text(r, 'filePath')], ['Lines of Code', count(num(r, 'linesOfCode'))], ['Commits', count(num(r, 'commits'))],
    ['Lines churned', `${count(num(r, 'linesChurned'))} (${count(num(r, 'linesAdded'))} added, ${count(num(r, 'linesDeleted'))} deleted)`],
    ['Fixes', `${count(num(r, 'bugfixCommits'))} (${percent(100 * num(r, 'bugfixCommitRatio'))} of the commits)`],
    ['Authors', r.authors ? `${count(num(r, 'authors'))}, most commits by ${text(r, 'mainAuthorByCommits')} (${percent(100 * num(r, 'mainAuthorCommitRatio'))})` : 'none in the read period']
  ] : [];
});
const HELP: HelpBlock[] = [
  { heading: 'What this page shows', text: 'Two tables, from the coarse to the fine: packages and classes. Click a package to see only its classes, and a class to see its facts and where it goes from there.' },
  fixHelp(hasIssueTypes(d?.run)),
  { heading: 'Rows without a commit', text: 'The tables list every class of the analysed commit. A class without a commit in the read period has the value 0 or an empty cell.' },
  { heading: 'Treemap', text: 'Treemap opens a map of the rows the table shows, so a filter narrows it. Level changes between packages and classes. The area is Lines of Code, for a package the sum of its classes. You choose the colour. Click a rectangle to select it in the table.' },
  { heading: 'Colours of the treemap', text: 'Green is the low end of a value and red the high end. The steps are fixed and the same in every project, but they are own choices and no limits: many commits or authors are not bad in themselves.' },
  { heading: 'Columns', text: 'Columns has the values that are hidden at the start. A column header explains its value.' },
  SORT_HELP
];
</script>

<template>
  <Layout page="metrics" title="Metrics" :error="loaded.error" wide :help="HELP">
    <template v-if="d">
      <h2>Packages ({{ count(d.packages.rows.length) }})</h2>
      <DataGrid ref="packageGrid" :page-size="10" :rows="d.packages.rows" :columns="packageColumns" selectable empty="No packages" @select="pickPackage" @filter-reset="clearPackage" @ready="ready">
        <template #toolbar><button type="button" class="btn-tool" title="Treemap of the packages the table shows" @click="openMap('packages')"><Icon name="treemap" />Treemap</button></template>
      </DataGrid>
      <h2>Classes {{ pkg === undefined ? '' : `in ${relativeName(pkg, root) || '(default)'}` }} ({{ count(classRows.length) }})
        <button v-if="pkg !== undefined" type="button" class="btn-quiet" @click="clearPackage"><Icon name="close" />Show all packages</button></h2>
      <DataGrid ref="classGrid" :page-size="10" :rows="classRows" :columns="classColumns" selectable empty="No classes" @select="pickClass" @ready="ready">
        <template #toolbar><button type="button" class="btn-tool" title="Treemap of the classes the table shows" @click="openMap('classes')"><Icon name="treemap" />Treemap</button></template>
      </DataGrid>
      <section v-if="chosen" class="panel facts">
        <h3>{{ simple(text(chosen, 'class')) }}</h3>
        <dl><div v-for="[k, v] in FACTS" :key="k"><dt>{{ k }}</dt><dd>{{ v }}</dd></div></dl>
        <p class="go"><a class="btn-tool" :href="link('commits', { file: text(chosen, 'filePath') })">Commits of this class</a><a class="btn-tool" :href="link('work-items', { file: text(chosen, 'filePath') })">Work items of this class</a><a class="btn-tool" :href="link('coupling', { class: text(chosen, 'class') })">What changes with it</a></p>
      </section>
      <Modal v-if="map" full :title="mapTitle" @close="map = undefined">
        <ClassMap :packages="map === 'packages'" :rows="mapRows" :modes="map === 'packages' ? PACKAGE_MODES : MODES" height="calc(100vh - 160px)" :selected="mapSelected" @pick="pickOnMap">
          <template #start><label>Level <select :value="map" aria-label="Level" @change="openMap(($event.target as HTMLSelectElement).value as MapLevel)"><option value="packages">Packages</option><option value="classes">Classes by package</option></select></label></template>
        </ClassMap>
      </Modal>
    </template>
  </Layout>
</template>

<style scoped>
.facts { margin-top: var(--space-3); }
dl { margin: 0; display: grid; gap: 2px; }
dl > div { display: flex; gap: var(--space-2); }
dt { flex: 0 0 10em; color: var(--text-muted); } dd { margin: 0; overflow-wrap: anywhere; }
.go { display: flex; gap: var(--space-2); margin: var(--space-3) 0 0; }
h2 button { margin-left: var(--space-2); }
</style>
