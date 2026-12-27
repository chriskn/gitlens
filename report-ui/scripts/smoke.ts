// Smoke test on file://: every page of a sample opens in a real browser, draws something, shows no error box, writes no
// console error or warning and asks for nothing outside its folder. Pages run side by side.
// Usage: tsx scripts/smoke.ts [--shots DIR] [FOLDER ...]   (default: every report below sample/)
import { existsSync, mkdirSync, readdirSync } from 'node:fs';
import { basename, dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { chromium, type Browser } from 'playwright-core';
import { folderUrl, pageProblems, type PageObservation } from './smokeRules';

const ROOT = join(dirname(fileURLToPath(import.meta.url)), '..');
const args = process.argv.slice(2);
const at = args.indexOf('--shots');
const shots = at >= 0 ? resolve(args.splice(at, 2)[1]) : undefined;
const SAMPLES = join(ROOT, 'sample');
const folders = args.length > 0 ? args.map((a) => resolve(a)) : readdirSync(SAMPLES).map((n) => join(SAMPLES, n, 'html')).filter((f) => existsSync(join(f, 'index.html')));
if (folders.length === 0) throw new Error('no report below sample/: run the Gradle task reportUiSample first');
if (shots) mkdirSync(shots, { recursive: true });

async function observe(browser: Browser, folder: string, target: string): Promise<PageObservation> {
  const base = folderUrl(folder);
  const page = await browser.newPage({ viewport: { width: 1440, height: 1000 } });
  const o: PageObservation = { page: `${basename(dirname(folder))}/${target}`, folder: base, requests: [], messages: [], pageErrors: [], failedRequests: [], appChildren: 0, alerts: 0 };
  page.on('request', (r) => o.requests.push(r.url()));
  page.on('requestfailed', (r) => o.failedRequests.push(r.url()));
  page.on('console', (m) => o.messages.push({ type: m.type(), text: m.text() }));
  page.on('pageerror', (e) => o.pageErrors.push(String(e)));
  await page.goto(`${base}${target}`);
  // the shell is no page: wait until Vue has put its own layout in the place of it
  const mounted = await page.waitForSelector('#app > .shell', { timeout: 15000 }).then(() => true, () => false);
  await page.waitForTimeout(700);
  o.appChildren = mounted ? await page.locator('#app > .shell').count() : 0;
  o.alerts = await page.locator('[role="alert"]').count();
  if (shots) await page.screenshot({ path: join(shots, `${o.page.replace(/[^A-Za-z0-9-]+/g, '_')}.png`), fullPage: true });
  await page.close();
  return o;
}

const targets = folders.flatMap((folder) => readdirSync(folder).filter((n) => n.endsWith('.html')).sort().map((page) => ({ folder, page })));
const browser = await chromium.launch().catch(() => chromium.launch({ channel: 'chrome' }));
const problems: string[] = [];
for (let i = 0; i < targets.length; i += 4) {
  for (const o of await Promise.all(targets.slice(i, i + 4).map((t) => observe(browser, t.folder, t.page)))) {
    const found = pageProblems(o);
    console.log(`${found.length === 0 ? 'ok  ' : 'FAIL'} ${o.page}`);
    problems.push(...found);
  }
}
await browser.close();
if (problems.length > 0) {
  console.error(problems.map((p) => `- ${p}`).join('\n'));
  process.exit(1);
}
