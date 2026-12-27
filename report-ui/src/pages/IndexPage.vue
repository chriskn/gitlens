<script setup lang="ts">
import Kpis, { type Kpi } from '../components/Kpis.vue';
import Layout from '../components/Layout.vue';
import RankedTable, { type RankedColumn } from '../components/RankedTable.vue';
import ShareBar from '../components/ShareBar.vue';
import { relativeName, rootPackage } from '../cells';
import { guard, type Row } from '../data/loader';
import { loadTable } from '../data/tables';
import { count, percent, plural } from '../format';
import { fixHelp, type HelpBlock } from '../help';
import { link } from '../links';
import { commitCount, hasIssueTypes, loadChecks, loadRun, num, setting, simple, text, type Check } from '../run';
import { formatTime } from '../time';

const loaded = guard(() => ({
  run: loadRun(), checks: loadChecks(), packages: loadTable('packages'), classes: loadTable('classes'), churn: loadTable('churn-size'), offenders: loadTable('repeat-offenders'),
  coupling: loadTable('coupling-packages'), truck: loadTable('truck-factor'), authors: loadTable('authors'), items: loadTable('work-items')
}));
const d = loaded.value;
const run = d?.run;
const s = run?.summary;
const commits = run ? commitCount(run) : 0;
const root = rootPackage();
const share = (part: number, whole: number) => percent(whole ? (100 * part) / whole : 0);

const truck = d?.truck.rows.find((r) => r.scope === 'PROJECT');
const fixes = s?.bugfixCommitsMatched ?? 0;
const byTicket = s?.bugfixCommitsByTicket ?? 0;
const KPIS: Kpi[] = d && s ? [
  { label: 'Commits', value: count(commits), note: `without ${plural(s.commitsFilteredOut, 'filtered commit', 'filtered commits')}`, href: link('commits') },
  { label: 'Classes', value: count(d.classes.rows.length), note: `in ${plural(d.packages.rows.length, 'package', 'packages')}`, href: link('metrics') },
  { label: 'Authors', value: d.authors.available ? count(d.authors.rows.length) : 'not known', note: !d.authors.available ? 'needs the insight authors' : s.commitsByAutomatedAuthors ? `${count(d.authors.rows.filter((a) => a.automatedAuthor).length)} of them bots` : undefined, href: link('authors') },
  { label: 'Truck Factor', value: truck ? count(num(truck, 'truckFactor')) : 'not known', note: truck ? 'people who have to leave until too few files have an author' : 'needs a run with blame', href: link('ownership') },
  { label: 'Fixes', value: share(fixes, commits), note: hasIssueTypes(run) ? `${count(byTicket)} by ticket, ${count(fixes - byTicket)} by message` : `${count(fixes)} commits, by their message`, href: link('risks', { tab: 'offenders' }) },
  { label: 'Work items', value: d.items.available ? count(d.items.rows.length) : 'not known', note: `${share(s.commitsWithAnyKey, commits)} of the commits have one`, href: link('work-items') }
] : [];

const META: [string, string][] = run && s ? [
  ['Repository', run.repository],
  ['Commit', `${s.gitCommitSha.slice(0, 12)} (${s.branch})`],
  ['Read period', `${s.readPeriodStart ?? 'start of the history'} to ${s.readPeriodEnd}`],
  ['Analysed', formatTime(s.analysisTimestamp)],
  ['Root package', run.rootPackage || '(none)'],
  ['People', s.anonymizationMode === 'off' ? 'names' : 'pseudonyms'],
  ['Merge commits left out', count(s.commitsFilteredOutByReason.merges)],
  ['Commits left out by message', count(s.commitsFilteredOutByReason.ignoredMessages)]
] : [];

// What the way of working means for the numbers. The limits of these sentences are choices of this page.
const main = s?.mainBranchCommits ?? 0;
const way = !s || !main ? '' : s.mainBranchSquashCommits / main >= 0.6 ? 'squash' : s.mainBranchMergeCommits / main >= 0.6 ? 'merge' : s.mainBranchDirectCommits / main >= 0.6 ? 'direct' : 'mixed';
const filesLimit = run ? String(setting(run, 'filters.maxFilesPerCommit')) : '';
const WAY: Record<string, [string, string]> = {
  squash: ['Pull requests are squashed.', 'A commit is mostly a whole pull request, so there are fewer and larger commits. Commits, Churn Size and Change Coupling are comparable inside this repository, not with a repository that keeps every commit.'],
  merge: ['Branches are merged.', 'A commit is a step of the work, and the merge that brought it in often names the pull request.'],
  direct: ['Commits go directly to the main branch.', 'Branches that were rebased before they were merged look the same, Git keeps no trace of them.'],
  mixed: ['Several ways are mixed.', 'Some commits are a whole pull request and others a single step, so the number of commits means two different things. Rank classes by it, do not judge a single value.'],
  '': ['', '']
};
const NOTES: { what: string; value: string; means: string }[] = s ? [
  { what: 'Commits that name a ticket', value: share(s.commitsWithTicket, commits), means: s.commitsWithTicket ? 'A ticket is a key that is more than a number, such as PROJ-12.' : 'No pattern for a ticket system matches. Work Items shows pull requests and other numbers.' },
  { what: 'Commits that name a pull request', value: share(s.commitsWithPullRequest, commits), means: 'A number counts as a pull request when it closes a subject or stands in the title of a merge.' },
  { what: 'Commits without any key', value: share(commits - s.commitsWithAnyKey, commits), means: s.commitsWithAnyKey / (commits || 1) < Number(setting(run!, 'insights.commitRisk.minIssueKeyShare')) ? 'Most of the work cannot be traced to a work item. No Issue Key does not count in the Commit Risk Score.' : 'They are missing on Work Items.' },
  { what: 'Commits of bots', value: share(s.commitsByAutomatedAuthors, commits), means: s.commitsByAutomatedAuthors ? 'Bots are recognised by name and address. They count as authors in every table.' : 'No bot was recognised by name and address.' },
  { what: `Commits with more than ${filesLimit} files`, value: share(s.couplingCommitsExcluded, commits), means: 'They are left out of Change Coupling and count everywhere else.' }
] : [];

const STATE: Record<Check['result'], { label: string; cls: string }> = {
  PASSED: { label: 'Passed', cls: 'lv-ok' }, WARNING: { label: 'Warning', cls: 'lv-medium shape-medium' }, FAILED: { label: 'Failed', cls: 'lv-critical shape-critical' }, SKIPPED: { label: 'Not checked', cls: 'lv-low' }
};

const RULES: Record<string, { title: string; page: 'ownership' | 'risks'; show: (v: number) => string; sign: string }> = {
  'truck-factor-min': { title: 'Truck Factor of the project', page: 'ownership', show: count, sign: '≥' },
  'inactive-main-author-ratio': { title: 'Files with an inactive main author', page: 'ownership', show: (v) => percent(100 * v), sign: '≤' },
  'single-author-file-ratio': { title: 'Files changed by one author only', page: 'ownership', show: (v) => percent(100 * v), sign: '≤' },
  'history-risk-refactor-ratio': { title: 'Classes with the history risk class REFACTOR', page: 'risks', show: (v) => percent(100 * v), sign: '≤' }
};
const CHECKS = (d?.checks ?? []).filter((c) => c.rule in RULES).map((c) => {
  const r = RULES[c.rule];
  const value = c.result === 'SKIPPED' ? 'needs a run with blame' : c.value === null ? 'nothing to check' : r.show(c.value);
  return { ...c, title: r.title, page: r.page, shown: value, bound: `${r.sign} ${r.show(c.limit)}` };
});

const cls = (key = 'class'): RankedColumn => ({ key, label: 'Class', show: (r) => simple(text(r, key)), href: (r) => link('metrics', { file: text(r, 'filePath') }), title: (r) => text(r, key) });
const top = (rows: Row[] | undefined, key: string, up = false) => [...(rows ?? [])].filter((r) => r[key] !== null).sort((a, b) => (up ? 1 : -1) * (num(a, key) - num(b, key))).slice(0, 5);
const emptyOf = (table: { available: boolean }, insight: string) => (table.available ? undefined : `This run left out the insight ${insight}.`);
const pkg = (key: string, label: string): RankedColumn => ({ key, label, show: (r) => relativeName(text(r, key), root), title: (r) => text(r, key) });

const HELP: HelpBlock[] = [
  { heading: 'What the page shows', text: 'The summary reads from the top down: what was analysed, how the repository works, the checks and the places that stand out. Every tile and list links to the page with the detail.' },
  fixHelp(hasIssueTypes(run)),
  { heading: 'How this repository works', text: 'The same number means something else in a repository that squashes its pull requests and in one that merges them. Read this block before you compare numbers.' },
  { heading: 'Checks', text: 'The rules of the check of GitLens with the limits of this run. The defaults of the limits are own choices and no result of a study. A rule without a limit is left out, a rule without data is named as not checked.' },
  { heading: 'What stands out', text: 'Each list ranks inside this repository. A place in a list is a reason to look, not a verdict.' }
];
</script>

<template>
  <Layout page="index" title="Summary" :error="loaded.error" :help="HELP">
    <template v-if="d && s">
      <section class="panel meta"><dl><div v-for="[k, v] in META" :key="k"><dt>{{ k }}</dt><dd>{{ v }}</dd></div></dl></section>
      <Kpis :items="KPIS" />

      <h2>How this repository works</h2>
      <section class="panel">
        <p><b>{{ WAY[way][0] }}</b> {{ WAY[way][1] }}</p>
        <ShareBar label="How commits reach the main branch" :parts="[{ label: 'Squash', value: s.mainBranchSquashCommits, colour: '--level-ok' }, { label: 'Merge', value: s.mainBranchMergeCommits, colour: '--level-low' }, { label: 'Direct', value: s.mainBranchDirectCommits, colour: '--level-medium-fill' }]" />
        <p class="muted small">Share of the {{ count(main) }} commits on the main branch.</p>
        <table class="plain">
          <tbody><tr v-for="n in NOTES" :key="n.what"><td>{{ n.what }}</td><td class="num"><b>{{ n.value }}</b></td><td class="muted">{{ n.means }}</td></tr></tbody>
        </table>
      </section>

      <h2>Checks</h2>
      <section class="panel">
        <table class="plain">
          <thead><tr><th>Rule</th><th>Result</th><th class="num">Value</th><th class="num">Limit</th></tr></thead>
          <tbody>
            <tr v-for="c in CHECKS" :key="c.rule">
              <td><a :href="link(c.page)">{{ c.title }}</a></td><td><span :class="['chip', STATE[c.result].cls]">{{ STATE[c.result].label }}</span></td>
              <td class="num">{{ c.shown }}</td><td class="num">{{ c.bound }}</td>
            </tr>
          </tbody>
        </table>
        <p class="muted small">The limits come from the settings of the run, section check.</p>
      </section>

      <h2>What stands out</h2>
      <div class="lists">
        <RankedTable title="Large and often changed" question="Classes with the highest Churn Size Score" :rows="top(d.churn.rows, 'churnSizeRank', true)" :empty="emptyOf(d.churn, 'churn_size')"
          :columns="[cls(), { key: 'commits', label: 'Commits', numeric: true }, { key: 'linesOfCode', label: 'Lines of Code', numeric: true }]" :more="{ href: link('risks'), label: 'All classes on Risks' }" />
        <RankedTable title="Often fixed" question="Classes with the most fixes" :rows="top(d.offenders.rows, 'repeatOffenderRank', true)" :empty="emptyOf(d.offenders, 'repeat_offenders')"
          :columns="[cls(), { key: 'bugfixCommits', label: 'Fixes', numeric: true }, { key: 'commits', label: 'Commits', numeric: true }]" :more="{ href: link('risks', { tab: 'offenders' }), label: 'All on Risks' }" />
        <RankedTable title="Changed together" question="Pairs of packages with the highest Coupling Degree" :rows="top(d.coupling.rows, 'couplingDegree')"
          :columns="[pkg('source', 'Package'), pkg('target', 'Package'), { key: 'couplingDegree', label: 'Degree', numeric: true }]" :more="{ href: link('coupling'), label: 'All pairs on Coupling' }" />
        <RankedTable title="Wide work items" question="Pull requests and tickets that changed the most classes" :rows="top(d.items.rows, 'classes')" :empty="d.items.available ? 'No commit names a work item.' : emptyOf(d.items, 'features')"
          :columns="[{ key: 'issueKey', label: 'Work item', href: (r) => link('work-items', { item: text(r, 'issueKey') }) }, { key: 'issueKeyKind', label: 'Kind' }, { key: 'classes', label: 'Classes', numeric: true }]" :more="{ href: link('work-items'), label: 'All on Work Items' }" />
      </div>
    </template>
  </Layout>
</template>

<style scoped>
.meta { margin-bottom: var(--space-3); }
dl { margin: 0; display: grid; grid-template-columns: repeat(auto-fit, minmax(420px, 1fr)); gap: 2px var(--space-5); }
dl > div { display: flex; gap: var(--space-2); }
dt { flex: 0 0 15em; color: var(--text-muted); }
dd { margin: 0; overflow-wrap: anywhere; }
.plain { border-collapse: collapse; width: 100%; margin: var(--space-3) 0 var(--space-2); }
.plain:first-child { margin-top: 0; }
.plain td, .plain th { padding: var(--space-1) var(--space-3) var(--space-1) 0; border-bottom: 1px solid var(--border); text-align: left; vertical-align: top; }
.plain th { font-size: var(--fs-1); color: var(--text-muted); }
.plain .num { text-align: right; white-space: nowrap; }
.lists { display: grid; grid-template-columns: repeat(auto-fit, minmax(480px, 1fr)); gap: var(--space-3); }
</style>
