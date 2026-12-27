<script setup lang="ts">
import { computed, ref } from 'vue';
import DataGrid from '../components/DataGrid.vue';
import EChart from '../components/EChart.vue';
import MissingInsights from '../components/MissingInsights.vue';
import Icon from '../components/Icon.vue';
import Layout from '../components/Layout.vue';
import { axis, css, legendStyle, stepColours, stepOf, type Step } from '../chart';
import { guard, type Row } from '../data/loader';
import { loadTable } from '../data/tables';
import { count, percent, plural } from '../format';
import { arranged, columnsFor } from '../grid';
import { SORT_HELP, fixHelp, type HelpBlock } from '../help';
import { link, parseParams } from '../links';
import { periodOf, periodsBetween, type Unit } from '../periods';
import { hasIssueTypes, commitUrl, loadRun, missingInsights, num, setting, simple, text } from '../run';
import { askedClasses, Trace } from '../trace';

const loaded = guard(() => ({ run: loadRun(), commits: loadTable('commits'), classes: loadTable('classes'), items: loadTable('work-items'), trace: new Trace() }));
const d = loaded.value;
const missing = missingInsights(d?.run, 'commit_messages');
const hasRisk = missingInsights(d?.run, 'commit_risk').length === 0;
const hasItems = missingInsights(d?.run, 'features').length === 0;
const itemsOf = d?.trace.itemsByCommit() ?? new Map<number, number[]>();
// the work items and the number of classes come from the trace; a key can hold a space, so the first one is kept apart
const all: Row[] = (d?.commits.rows ?? []).map((r, i) => {
  const found = (itemsOf.get(i) ?? []).map((k) => text(d!.items.rows[k], 'issueKey'));
  return { ...r, workItems: found.join(' '), firstItem: found[0], classes: d!.trace.classesOfCommit(i).length };
});
const params = parseParams(window.location.search);
const author = ref(params.author);
// the commits of one class, by the way of the class page Metrics; an unknown name narrows nothing
const classAt = d && hasItems ? askedClasses(d.classes.rows, params) : new Set<number>();
const className = ref(classAt.size > 0 ? text(d!.classes.rows[[...classAt][0]], 'class') : undefined);
const ofClass = d && classAt.size > 0 ? new Set([...d.trace.commitsOfClasses(classAt)].map((i) => all[i])) : new Set<Row>();
const fixes = all.filter((r) => r.fixSource).length;
const onlyFixes = ref(false);
const scope = computed(() => all.filter((r) => (!author.value || r.author === author.value) && (!className.value || ofClass.has(r)) && (!onlyFixes.value || r.fixSource)));

// ---- the timeline ---------------------------------------------------------------------------------------------------
const STEPS: Step[] = hasRisk ? [{ max: 2.4999, label: 'risk score below 2.5' }, { max: 4.9999, label: '2.5 to 5' }, { max: 7.4999, label: '5 to 7.5' }, { label: '7.5 or more' }] : [{ label: 'commits' }];
const dates = all.map((r) => text(r, 'commitDate')).sort();
const MAX_BARS = 160;
const unit: Unit = dates.length > 0 && periodsBetween(dates[0], dates[dates.length - 1], 'week').length <= MAX_BARS ? 'week' : 'month';
const periods = dates.length > 0 ? periodsBetween(dates[0], dates[dates.length - 1], unit) : [];
const at = new Map(periods.map((p, i) => [p, i]));
const period = ref<string>();
const option = computed(() => {
  const sums = STEPS.map(() => periods.map(() => 0));
  for (const r of scope.value) sums[stepOf(num(r, 'commitRiskScore'), STEPS)][at.get(periodOf(text(r, 'commitDate'), unit))!]++;
  return {
    animation: false, legend: legendStyle(), grid: { left: 56, right: 8, top: 36, bottom: 28 },
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    xAxis: axis('', { type: 'category', data: periods, splitLine: { show: false } }), yAxis: axis('Commits', { type: 'value', minInterval: 1, nameGap: 38 }),
    series: STEPS.map((s, i) => ({
      name: s.label, type: 'bar', stack: 'c', barCategoryGap: '20%', color: hasRisk ? stepColours(STEPS)[i] : css('--data'),
      data: sums[i].map((v, k) => ({ value: v, name: periods[k], itemStyle: { opacity: period.value && period.value !== periods[k] ? 0.3 : 1 } }))
    }))
  };
});
const onColumn = (index: number) => { const name = periods[index]; if (name) period.value = period.value === name ? undefined : name; };
const shown = computed(() => (period.value ? scope.value.filter((r) => periodOf(text(r, 'commitDate'), unit) === period.value) : scope.value));

// ---- figures and table ----------------------------------------------------------------------------------------------
const keysUsed = all.some((r) => r.noIssueKey !== null);
const share = (key: string, value: unknown = true) => { const n = scope.value.filter((r) => r[key] === value).length; return { n, p: scope.value.length ? (100 * n) / scope.value.length : 0 }; };
const FLAGS = computed(() => [
  { group: 'Risk', label: 'Big bang', key: 'bigBangCommit', about: 'many files or lines at once' },
  { group: 'Risk', label: 'Touches a top class', key: 'touchesTopChurnSizeClass', about: 'a class with one of the highest Churn Size Scores' },
  { group: 'Risk', label: 'New to the module', key: 'authorNewToModule', about: 'first commit of the author there' },
  { group: 'Risk', label: 'Late night', key: 'lateNight', about: 'local time of the author' },
  { group: 'Risk', label: 'No issue key', key: 'noIssueKey', about: keysUsed ? 'neither the message nor the merge names one' : 'not counted, too few commits have a key' },
  { group: 'Message', label: 'Names an issue key', key: 'hasIssueKey', about: 'in the message itself' },
  { group: 'Message', label: 'Has a body', key: 'hasMessageBody', about: 'more than a subject' },
  { group: 'Message', label: 'Short subject', key: 'shortSubject', about: `fewer than ${d ? String(setting(d.run, 'insights.commitMessages.shortMessageLength')) : ''} characters` }
// The share of late-night commits of one person is shown only on Authors.
].filter((f) => (hasRisk || f.group !== 'Risk') && !(author.value && f.key === 'lateNight')).map((f) => ({ ...f, ...share(f.key) })));
const conventional = computed(() => { const n = scope.value.filter((r) => r.conventionalType).length; return scope.value.length ? (100 * n) / scope.value.length : 0; });

const first = ['commitSha', 'commitDate', 'author', 'fixSource', 'commitRiskScore', 'filesChanged', 'linesChanged', 'bigBangCommit', 'touchesTopChurnSizeClass', 'authorNewToModule', 'workItems'];
const { keys, hide } = arranged([...(d?.commits.keys ?? []).filter((k) => k !== 'bugfix'), ...(hasItems ? ['workItems', 'classes'] : [])], first);
const columns = columnsFor(keys, all, {
  file: 'commits', hide, sort: hasRisk ? 'commitRiskScore' : 'commitDate', labels: { commitSha: 'Commit', workItems: 'Work Items', classes: 'Classes' },
  href: { commitSha: (r) => commitUrl(d!.run, text(r, 'commitSha')), workItems: (r) => link('work-items', { item: text(r, 'firstItem') }) }
});
const HELP: HelpBlock[] = [
  { heading: 'What this page shows', text: 'When the work was done, which commits look risky and how good the messages are. The bars count the commits after the filters of the run, without merges.' },
  { heading: 'Commit Risk Score', text: 'A heuristic from 0 to 10, not validated. It adds up the marks under Risk, and the weights are own choices. A high score is a reason for a second look at the change, not at its author.' },
  fixHelp(hasIssueTypes(d?.run)),
  { heading: 'Fix Source', text: 'Fix Source says why a commit is a fix: by its ticket or by its message. An empty cell is no fix. Only fixes narrows the whole page to these commits.' },
  { heading: 'Commits of a class', text: 'The link Commits of this class on Metrics opens this page with the commits that changed the class, also under its earlier names.' },
  { heading: 'Narrowing the table', text: 'Click a bar to see only its commits, and click it again to see all. The buttons above the table remove a choice.' },
  { heading: 'Messages', text: 'The report never holds the text of a message, only what a pattern found in it. The link of a commit opens it at the host of the repository.' },
  SORT_HELP
];
</script>

<template>
  <Layout page="commits" title="Commits" :error="loaded.error" wide :help="HELP">
    <MissingInsights v-if="missing.length > 0" title="No commits in this run" :names="missing" />
    <template v-else-if="d">
      <p v-if="(params.file || params.class) && !hasItems" class="muted">The commits of a class need the insight features, which this run left out. The page shows all commits.</p>
      <section class="panel"><h3>Commits per {{ unit }}</h3><EChart :option="option" height="300px" :label="`Commits per ${unit}${hasRisk ? ' by risk score' : ''}`" @column="onColumn" /></section>
      <div class="flags">
        <section v-for="g in hasRisk ? ['Risk', 'Message'] : ['Message']" :key="g" class="panel">
          <h3>{{ g === 'Risk' ? 'What makes a commit risky' : 'What the messages say' }}</h3>
          <div v-for="f in FLAGS.filter((x) => x.group === g)" :key="f.key" class="flag">
            <span>{{ f.label }} <span class="muted small">{{ f.about }}</span></span><span class="track"><span :style="{ width: f.p + '%' }" /></span><span class="num">{{ f.key === 'noIssueKey' && !keysUsed ? '–' : percent(f.p) }}</span>
          </div>
          <div v-if="g === 'Message'" class="flag"><span>Conventional Commits <span class="muted small">the subject starts with a type</span></span><span class="track"><span :style="{ width: conventional + '%' }" /></span><span class="num">{{ percent(conventional) }}</span></div>
        </section>
      </div>
      <h2>{{ plural(shown.length, 'commit', 'commits') }}<template v-if="shown.length < all.length"> of {{ count(all.length) }}</template><template v-if="className"> that changed {{ simple(className) }}</template>
        <button v-if="className" type="button" class="btn-quiet" title="Show the commits of all classes" @click="className = undefined"><Icon name="close" />{{ simple(className) }}</button>
        <button v-if="period" type="button" class="btn-quiet" @click="period = undefined"><Icon name="close" />{{ unit === 'week' ? 'Week of' : 'Month' }} {{ period }}</button>
        <button v-if="author" type="button" class="btn-quiet" @click="author = undefined"><Icon name="close" />{{ author }}</button></h2>
      <p v-if="fixes > 0"><label class="only"><input v-model="onlyFixes" type="checkbox" /> Only fixes</label> <span class="muted">{{ count(fixes) }} of {{ count(all.length) }} commits, also narrows the chart and the shares</span></p>
      <DataGrid :rows="shown" :columns="columns" empty="No commits" />
    </template>
  </Layout>
</template>

<style scoped>
.flags { display: grid; grid-template-columns: repeat(auto-fit, minmax(440px, 1fr)); gap: var(--space-3); margin-top: var(--space-3); }
.flag { display: grid; grid-template-columns: minmax(0, 1fr) 120px 56px; align-items: center; gap: var(--space-3); padding: 3px 0; }
.track { height: 8px; border-radius: 2px; background: var(--data-track); overflow: hidden; }
.track > span { display: block; height: 100%; background: var(--data); }
.only { margin-right: var(--space-2); }
h2 button { margin-left: var(--space-2); }
</style>
