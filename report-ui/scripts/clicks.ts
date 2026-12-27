// The ways a reader takes, in a real browser on file://, on the sample reports. Usage: tsx scripts/clicks.ts [shots folder]
import { mkdirSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { chromium, type Page } from 'playwright-core';
import { folderUrl } from './smokeRules';

const ROOT = join(dirname(fileURLToPath(import.meta.url)), '..');
const shots = process.argv[2] ? resolve(process.argv[2]) : undefined;
if (shots) mkdirSync(shots, { recursive: true });
const browser = await chromium.launch().catch(() => chromium.launch({ channel: 'chrome' }));
type Sample = 'full' | 'plain' | 'part' | 'odd';
let bad = 0;
async function way(name: string, sample: Sample, url: string, steps: (p: Page) => Promise<unknown>) {
  const page = await browser.newPage({ viewport: { width: 1440, height: 1000 } });
  page.setDefaultTimeout(8000);
  const errors: string[] = [];
  page.on('pageerror', (e) => errors.push(String(e)));
  page.on('dialog', (d) => { errors.push(`a script of the data ran: ${d.message()}`); void d.dismiss(); });
  page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warning') errors.push(m.text()); });
  try {
    await page.goto(folderUrl(join(ROOT, 'sample', sample, 'html')) + url);
    await page.waitForSelector('#app > .shell');
    await steps(page);
    // names with markup are text on every page
    if (await page.locator('img[src="x"]').count() > 0) errors.push('markup of a name became an element');
    if (shots) await page.screenshot({ path: join(shots, `${name.replace(/\W+/g, '-')}.png`), fullPage: true });
  } catch (e) { errors.push(String(e).split('\n')[0]); }
  await page.close();
  bad += errors.length > 0 ? 1 : 0;
  console.log(`${errors.length === 0 ? 'ok  ' : 'FAIL'} ${name}${errors.map((e) => `\n     ${e}`).join('')}`);
}
const has = (p: Page, selector: string, text: string | RegExp) => p.locator(selector).filter({ hasText: text }).first().waitFor();
const row = (p: Page, text: string) => p.locator('.ag-row').filter({ hasText: text }).first();
const cell = (p: Page, text: string, column: string) => row(p, text).locator(`[col-id="${column}"]`).innerText().then((t) => t.trim());
const equal = (what: string, actual: unknown, expected: unknown) => { if (actual !== expected) throw new Error(`${what}: ${String(actual)}, expected ${String(expected)}`); };
const PAYMENT = 'metrics.html?class=shop.pay.Payment';

const ways: [string, Sample, string, (p: Page) => Promise<unknown>][] = [
  ['summary', 'full', 'index.html', async (p) => {
    await has(p, '.meta', /Repository\s*shop/); await has(p, 'tr', /Files with an inactive main author\s*Failed\s*42\.9%\s*≤ 30\.0%/);
    await has(p, '.panel', 'Several ways are mixed.').catch(() => has(p, '.panel', 'Commits go directly'));
    await p.getByRole('button', { name: 'How to read this page' }).click(); await has(p, '.help', 'How this repository works');
  }],
  ['summary without blame', 'plain', 'index.html', async (p) => { await has(p, 'tr', /Truck Factor of the project\s*Not checked\s*needs a run with blame/); }],
  ['the limits of the run', 'odd', 'index.html', async (p) => {
    await has(p, 'tr', /Truck Factor of the project\s*Passed\s*\d+\s*≥ 1/); await has(p, 'tr', /history risk class REFACTOR\s*\w+\s*[\d.]+%\s*≤ 75\.0%/);
    equal('a rule without a limit', await p.locator('tr').filter({ hasText: 'one author only' }).count(), 0);
  }],
  ['package to classes', 'full', 'metrics.html', async (p) => { await row(p, 'order').click(); await has(p, 'h2', /Classes in .*order \(2\)/); }],
  ['treemap', 'full', 'metrics.html', async (p) => {
    await p.getByRole('button', { name: 'Treemap' }).first().click(); await p.locator('.dialog canvas').first().waitFor(); await has(p, '.dialog', '2 packages');
    await p.getByLabel('Level').selectOption('classes'); await has(p, '.dialog h2', 'classes: all packages');
  }],
  ['facts of a class and its commits', 'full', PAYMENT, async (p) => {
    await has(p, '.facts', /Fixes\s*3 \(50\.0% of the commits\)/); await p.getByRole('link', { name: 'Commits of this class' }).click();
    await has(p, 'h2', '6 commits of 15 that changed Payment'); await p.getByLabel('Only fixes').check(); await has(p, 'h2', '3 commits of 15 that changed Payment');
  }],
  ['work items of a class', 'full', PAYMENT, async (p) => { await p.getByRole('link', { name: 'Work items of this class' }).click(); await has(p, 'h2', '3 work items that changed Payment'); }],
  ['coupling of a class', 'full', 'coupling.html?class=shop.pay.Payment', async (p) => { await has(p, 'h3', 'What changes with one class'); await p.locator('.net canvas').first().waitFor(); }],
  ['row marks the point', 'full', 'risks.html', async (p) => { await p.locator('.ag-row [col-id="commits"]').first().click(); await has(p, '.mark', 'Churn Size Rank 1'); }],
  ['history risk', 'full', 'risks.html?tab=history', async (p) => { await p.locator('.sev').first().waitFor(); await has(p, '.muted', 'Deprecated: a study'); }],
  ['history risk without blame', 'plain', 'risks.html?tab=history', async (p) => { await has(p, '.shell', 'No history risk in this run'); }],
  ['a person leaves', 'full', 'ownership.html', async (p) => {
    await p.getByRole('button', { name: 'Clear' }).click(); await has(p, '.muted', 'Choose a person.');
    await p.locator('.leave li').filter({ hasText: 'Cem' }).locator('input').check(); await has(p, '.kpi-label', 'files left without an author');
    equal('files without an author', (await p.locator('.figures .kpi').first().innerText()).trim(), '2');
  }],
  ['ownership without blame', 'plain', 'ownership.html', async (p) => { await has(p, '.shell', 'No ownership data in this run'); }],
  ['a person to the commits', 'full', 'authors.html', async (p) => {
    await p.locator('.ag-row a').filter({ hasText: 'Eve' }).click(); await has(p, 'h2', /1 commit of 15/); /* git takes the angle brackets out of a name */ await has(p, 'h2', 'Eve /script "Q" & Co');
    equal('late night of one person', await p.locator('.flag').filter({ hasText: 'Late night' }).count(), 0);
  }],
  ['bots are left out of the network', 'full', 'authors.html', async (p) => { await p.getByLabel('Show bots').waitFor(); equal('bot', await cell(p, 'dependabot[bot]', 'automatedAuthor'), 'yes'); }],
  ['a commit and its address', 'full', 'commits.html', async (p) => {
    const link = p.locator('.ag-row [col-id="commitSha"] a').first(); const href = await link.getAttribute('href');
    if (!/^https:\/\/git\.example\.org\/shop\/commit\/[0-9a-f]{40}$/.test(href ?? '')) throw new Error(`address ${href}`);
    equal('rel', await link.getAttribute('rel'), 'noopener noreferrer');
  }],
  ['no address without a setting', 'plain', 'commits.html', async (p) => { await p.locator('.ag-row').first().waitFor(); equal('links', await p.locator('.ag-row [col-id="commitSha"] a').count(), 0); }],
  ['a ticket', 'full', 'work-items.html?item=SHOP-1', async (p) => {
    await has(p, '#item .line', 'ticket, type Bug, 2 commits (2 fixes) by 2 authors, 2 classes in 2 packages');
    equal('address', await p.getByRole('link', { name: 'Open SHOP-1' }).getAttribute('href'), 'https://tracker.example.org/browse/SHOP-1');
  }],
  ['a merged pull request', 'full', 'work-items.html?item=%2312', async (p) => {
    await has(p, '#item .line', 'pull request, 2 commits (1 fix)');
    equal('address', await p.getByRole('link', { name: 'Open #12' }).getAttribute('href'), 'https://git.example.org/shop/issues/12');
    equal('named by', await p.locator('#item .ag-row [col-id="origin"]').first().innerText().then((t) => t.trim()), 'merge');
  }],
  ['a key with markup', 'full', 'work-items.html', async (p) => { await row(p, '<IMG SRC=X').locator('[col-id="commits"]').click(); await has(p, '#item h3', '<IMG SRC=X ONERROR=ALERT(1)>'); }],
  ['no work item', 'plain', 'work-items.html', async (p) => { await has(p, '.shell', 'No commit names a work item'); }],
  ['legend', 'full', 'legend.html', async (p) => {
    await p.getByPlaceholder('Filter by name or meaning').fill('fix storms'); await has(p, 'td', /Fix Storms\s*\(Bugfix Storms\)/);
    await p.getByRole('button', { name: 'Limits of this run' }).or(p.locator('.tab').filter({ hasText: 'Limits' })).first().click(); await has(p, 'td', 'Half-life');
  }],
  ['a column by its name in the files', 'full', 'legend.html', async (p) => { await p.getByPlaceholder('Filter by name or meaning').fill('Bugfix Storms'); await has(p, 'td', /Fix Storms\s*\(Bugfix Storms\)/); }],
  ['yes and no in a filter', 'full', 'authors.html', async (p) => {
    await p.locator('.ag-header-cell[col-id="automatedAuthor"] .ag-header-cell-filter-button').click();
    equal('values', (await p.locator('.enum-filter label').allInnerTexts()).map((t) => t.trim()).join(' '), '(all) yes no');
  }],
  ['one of two classes with one name', 'odd', 'risks.html', async (p) => {
    const first = p.locator('.ag-row').filter({ hasText: 'Task' }); equal('rows', await first.count(), 2);
    await first.nth(1).locator('[col-id="commits"]').click(); await has(p, '.mark', '1 commit, 9 lines of code');
    await first.nth(1).locator('a').click(); await has(p, '.facts', 'two/src/main/java/org/acme/shop/Task.java');
    await p.getByRole('link', { name: 'Commits of this class' }).click(); await has(p, 'h2', '1 commit of 4 that changed Task');
  }],
  ['work items of one of two classes', 'odd', 'metrics.html?file=two/src/main/java/org/acme/shop/Task.java', async (p) => { await p.getByRole('link', { name: 'Work items of this class' }).click(); await has(p, 'h2', '0 work items that changed Task'); }],
  ['a person with a semicolon', 'odd', 'ownership.html', async (p) => {
    equal('people', (await p.locator('.leave li .mono').allInnerTexts()).join('|'), 'Doe; Jane|Ann');
    equal('files without an author', (await p.locator('.figures .kpi').first().innerText()).trim(), '2');
  }],
  ['a key with a space', 'odd', 'commits.html', async (p) => {
    await p.setViewportSize({ width: 2600, height: 1000 }); /* a column out of sight is not drawn */
    await p.locator('.ag-row a').filter({ hasText: 'BIG IMPORT' }).click(); await has(p, '#item h3', 'BIG IMPORT'); equal('address', await p.getByRole('link', { name: 'Open BIG IMPORT' }).getAttribute('href'), 'https://tracker.example.org/browse/BIG%20IMPORT'); }],
  ['an unknown work item', 'full', 'work-items.html?item=NOPE-1', async (p) => { await has(p, 'p', 'NOPE-1 is no work item of this run.'); equal('item', await p.locator('#item').count(), 0); }],
  ['commits without the other insights', 'part', PAYMENT.replace('metrics', 'commits'), async (p) => {
    await has(p, 'p', 'need the insight features'); await has(p, 'h2', '15 commits'); equal('risk marks', await p.locator('.flag').filter({ hasText: 'Big bang' }).count(), 0);
  }],
  ['work items without the insight', 'part', 'work-items.html', async (p) => { await has(p, '.empty', 'left out the insight features'); }],
  ['risks without the insight', 'part', 'risks.html', async (p) => { await has(p, '.empty', 'left out the insight churn_size'); equal('rank', await p.getByText('Churn Size Rank').count(), 0); }],
  ['summary without the insights', 'part', 'index.html', async (p) => { await has(p, '.shell', 'needs the insight authors'); await has(p, 'td', 'This run left out the insight churn_size.'); }]
];
for (let i = 0; i < ways.length; i += 4) await Promise.all(ways.slice(i, i + 4).map((w) => way(...w)));
await browser.close();
process.exit(bad > 0 ? 1 : 0);
