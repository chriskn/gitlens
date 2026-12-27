<script setup lang="ts">
import { computed, ref } from 'vue';
import Layout from '../components/Layout.vue';
import Tabs from '../components/Tabs.vue';
import { guard, loadFile } from '../data/loader';
import { count, duration, plural } from '../format';
import { fixHelp, type HelpBlock } from '../help';
import { legendFiles } from '../labels';
import { NAV_PAGES } from '../navPages';
import { link, parseParams } from '../links';
import { hasIssueTypes, loadRun, setting } from '../run';

const loaded = guard(() => ({ legend: loadFile('metrics_legend'), run: loadRun() }));
const files = legendFiles();
const TITLES: Record<string, string> = {
  'coupling-packages': 'Coupling of packages', 'coupling-classes': 'Coupling of classes', 'churn-size': 'Churn size', 'repeat-offenders': 'Repeat offenders', 'bugfix-storms': 'Fix storms', 'history-risk': 'History risk',
  'truck-factor': 'Truck factor', 'author-graph': 'Pairs of authors', 'cross-owner': 'Changes on files of others', 'late-night': 'Late night and weekend', 'work-items': 'Work items', metrics_legend: 'Legend'
};
const title = (file: string) => TITLES[file] ?? file.charAt(0).toUpperCase() + file.slice(1);
// the order of the pages: where a table is shown
const ORDER = ['classes', 'packages', 'churn-size', 'repeat-offenders', 'bugfix-storms', 'history-risk', 'coupling-packages', 'coupling-classes', 'ownership', 'truck-factor', 'authors', 'author-graph', 'cross-owner', 'late-night', 'commits', 'work-items', 'summary', 'metrics_legend'];
const PAGE_OF: Record<string, string> = { classes: 'metrics', packages: 'metrics', 'churn-size': 'risks', 'repeat-offenders': 'risks', 'bugfix-storms': 'risks', 'history-risk': 'risks', 'coupling-packages': 'coupling', 'coupling-classes': 'coupling', ownership: 'ownership', 'truck-factor': 'ownership', authors: 'authors', 'author-graph': 'authors', 'cross-owner': 'authors', 'late-night': 'authors', commits: 'commits', 'work-items': 'work-items' };

const tab = ref(parseParams(window.location.search).tab === 'limits' ? 'limits' : 'columns');
const words = ref('');
const chosen = ref('');
const groups = computed(() => {
  const needle = words.value.trim().toLowerCase();
  return ORDER.map((file) => files.find((f) => f.file === file)).filter((f) => f !== undefined)
    .filter((f) => !chosen.value || f.file === chosen.value)
    .map((f) => ({ file: f.file, columns: f.columns.filter((c) => !needle || `${c.label} ${c.column} ${c.description}`.toLowerCase().includes(needle)) }))
    .filter((g) => g.columns.length > 0);
});
const total = files.reduce((n, f) => n + f.columns.length, 0);
const found = computed(() => groups.value.reduce((n, g) => n + g.columns.length, 0));

const LIMITS: [string, string, string][] = [
  ['Active Authors Ratio', 'An author is active after a commit within this time before the end of the read period', 'analysis.activeAuthorPeriod'],
  ['Shared Commits', 'Commits with more files are left out of Change Coupling', 'filters.maxFilesPerCommit'],
  ['Shared Commits', 'A pair is listed from this number', 'changeCoupling.minSharedCommits'],
  ['Coupling Degree', 'A pair is listed from this degree', 'changeCoupling.minCouplingDegree'],
  ['Coupling Degree', 'Each table lists at most this number of pairs', 'changeCoupling.maxPairs'],
  ['Stable Class', 'A class is stable from this mean time between two changes', 'insights.stableMeanPeriod'],
  ['Churn Size Score', 'Half-life of the weight of a change', 'insights.churnSize.halfLife'],
  ['Repeat Offender Rank', 'A class is ranked from this number of commits', 'insights.repeatOffenders.minCommits'],
  ['Fix Storms', 'Number of fixes of a storm', 'insights.bugfixStorm.minFixes'],
  ['Fix Storms', 'Time within which they fall', 'insights.bugfixStorm.window'],
  ['DoA Main Author Inactive', 'Inactive without a commit within this time', 'insights.mainAuthorInactivePeriod'],
  ['Blame Minor Contributors', 'A minor contributor has a smaller share of the lines', 'insights.ownership.majorCutoff'],
  ['Truck Factor', 'Authors are removed until a smaller share of the files has an author', 'insights.truckFactor.coverage'],
  ['History Risk Class', 'REFACTOR above', 'insights.historyRisk.refactorAbove'],
  ['History Risk Class', 'SUPERVISE above', 'insights.historyRisk.superviseAbove'],
  ['Big Bang Commit', 'More files than', 'insights.bigBang.maxFiles'],
  ['Big Bang Commit', 'or more lines than', 'insights.bigBang.maxLines'],
  ['No Issue Key', 'Counts from this share of commits with a key', 'insights.commitRisk.minIssueKeyShare'],
  ['Late Night', 'Hours in the local time of the author', 'insights.lateNightHours'],
  ['Short Subject', 'A subject with fewer characters', 'insights.commitMessages.shortMessageLength'],
  ['Issue Keys', 'Patterns of a key', 'insights.issueKeyPatterns'],
  ['Fixes', 'Patterns of a fix in a message', 'filters.bugfixPatterns'],
  ['Fixes', 'Types of a ticket that is a bug', 'insights.issueTypes.bugTypes'],
  ['Automated Author', 'Patterns of a bot', 'insights.automationPatterns']
];
const value = (path: string) => {
  const v = loaded.value ? setting(loaded.value.run, path) : undefined;
  return Array.isArray(v) ? v.join('   ') : duration(String(v ?? ''));
};
// a limit that is not set limits nothing
const SET_LIMITS = LIMITS.filter(([, , path]) => loaded.value && setting(loaded.value.run, path) != null);
const HELP: HelpBlock[] = [
  { heading: 'What this page is', text: 'The reference for the other pages. A column header in a table shows the same text as a tooltip.' },
  fixHelp(hasIssueTypes(loaded.value?.run)),
  { heading: 'Columns', text: 'Every column of every table with its meaning, grouped by table. A name in brackets is the header of the column in the CSV, JSON and Excel files, where it differs.' },
  { heading: 'Limits of this run', text: 'The limits that decide when a class is stable, a commit a big bang or a pair coupled. They come from the settings of the run.' }
];
</script>

<template>
  <Layout page="legend" title="Legend" :error="loaded.error" :help="HELP">
    <Tabs v-model="tab" :tabs="[{ id: 'columns', label: 'Columns', count: total }, { id: 'limits', label: 'Limits of this run' }]" />
    <section v-if="tab === 'columns'">
      <p class="filters">
        <input v-model="words" type="search" placeholder="Filter by name or meaning" aria-label="Filter the columns" />
        <select v-model="chosen" aria-label="Table"><option value="">All tables</option><option v-for="f in ORDER.filter((o) => files.some((x) => x.file === o))" :key="f" :value="f">{{ title(f) }}</option></select>
        <span class="muted">{{ plural(found, 'column', 'columns') }} of {{ count(total) }}</span>
      </p>
      <section v-for="g in groups" :key="g.file" class="panel table">
        <h3>{{ title(g.file) }}<a v-if="PAGE_OF[g.file]" class="where" :href="link(PAGE_OF[g.file] as 'risks')">{{ NAV_PAGES.find((n) => n.page === PAGE_OF[g.file])?.label }}</a></h3>
        <table>
          <tbody><tr v-for="c in g.columns" :key="c.key"><td>{{ c.label }}<span v-if="c.label !== c.column" class="muted"> ({{ c.column }})</span></td><td class="muted">{{ c.unit === 'none' ? c.type : c.unit }}</td><td>{{ c.description }}</td></tr></tbody>
        </table>
      </section>
      <p v-if="groups.length === 0" class="muted">No column matches.</p>
    </section>
    <section v-else class="panel">
      <table><thead><tr><th>Column</th><th>Limit</th><th>Value</th></tr></thead>
        <tbody><tr v-for="[label, what, path] in SET_LIMITS" :key="path"><td>{{ label }}</td><td>{{ what }}</td><td><code>{{ value(path) }}</code></td></tr></tbody></table>
    </section>
  </Layout>
</template>

<style scoped>
.filters { display: flex; flex-wrap: wrap; gap: var(--space-3); align-items: center; }
input { min-width: 280px; }
.table { margin-bottom: var(--space-3); }
.where { float: right; font-weight: 400; }
table { border-collapse: collapse; width: 100%; }
td, th { padding: var(--space-1) var(--space-3) var(--space-1) 0; border-bottom: 1px solid var(--border); text-align: left; vertical-align: top; }
td:first-child { width: 260px; } td:nth-child(2) { width: 110px; }
.panel:not(.table) td:nth-child(2) { width: auto; }
</style>
