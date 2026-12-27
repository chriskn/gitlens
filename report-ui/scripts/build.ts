// One Vite build per page with IIFE output: Chrome blocks ES modules on file://, and the bundler writes no IIFE for a
// build with several inputs. Shared code is bundled into each page. Every page is built in a process of its own.
// Usage: tsx scripts/build.ts [page ...]   (default: all pages)
import vue from '@vitejs/plugin-vue';
import { spawn } from 'node:child_process';
import { copyFileSync, mkdirSync, readdirSync, readFileSync, rmSync, statSync, writeFileSync } from 'node:fs';
import { availableParallelism } from 'node:os';
import { dirname, join, relative, sep } from 'node:path';
import { fileURLToPath } from 'node:url';
import { build } from 'vite';
import { bundledPackages, renderNotice, type Lockfile } from './notice';
import { DATA } from './pageData';
import { shellBody, shellHead } from './shell';
import { NAV_PAGES } from '../src/navPages';
import type { Page } from '../src/links';

const ROOT = join(dirname(fileURLToPath(import.meta.url)), '..');
const OUT = join(ROOT, 'dist', 'report');
// a build takes about one core and 1 GB; half of the cores stay free
const PARALLEL = Math.max(1, Math.min(NAV_PAGES.length, Math.floor(availableParallelism() / 2)));
const LIMIT_MS = 120_000;

function html(name: Page): string {
  const title = NAV_PAGES.find((p) => p.page === name)!.label;
  const scripts = DATA[name].map((d) => `  <script src="data/${d}.js"></script>`).join('\n');
  return `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>${title} - GitLens</title>
  <link rel="icon" href="assets/favicon.svg">
  <link rel="stylesheet" href="assets/${name}.css">
${shellHead()}
</head>
<body>
  <div id="app">${shellBody(name)}</div>
${scripts}
  <script src="assets/${name}.js"></script>
</body>
</html>
`;
}

async function page(name: Page): Promise<string> {
  await build({
    root: ROOT,
    configFile: false,
    logLevel: 'warn',
    plugins: [vue()],
    define: { 'process.env.NODE_ENV': '"production"' },
    build: {
      outDir: OUT, emptyOutDir: false, copyPublicDir: false, target: 'es2020',
      lib: { entry: join(ROOT, 'src', 'pages', `${name}.ts`), formats: ['iife'], name: `GitlensPage_${name.replace('-', '_')}`, fileName: () => `assets/${name}.js`, cssFileName: `assets/${name}` }
    }
  });
  writeFileSync(join(OUT, `${name}.html`), html(name));
  return `${name.padEnd(12)} js ${(statSync(join(OUT, 'assets', `${name}.js`)).size / 1024).toFixed(0).padStart(5)} kB`;
}

function child(name: Page): Promise<boolean> {
  return new Promise((resolve) => {
    const run = spawn(process.execPath, ['--import', 'tsx', join(ROOT, 'scripts', 'build.ts'), '--one', name], { cwd: ROOT, stdio: ['ignore', 'inherit', 'inherit'] });
    const timer = setTimeout(() => { console.error(`${name}: stopped after ${LIMIT_MS / 1000} s`); run.kill(); }, LIMIT_MS);
    run.on('exit', (code) => { clearTimeout(timer); resolve(code === 0); });
  });
}

const [flag, one] = process.argv.slice(2);
if (flag === '--one') {
  console.log(await page(one as Page));
  process.exit(0);
}
const wanted = process.argv.slice(2);
const pages = NAV_PAGES.map((p) => p.page).filter((p) => wanted.length === 0 || wanted.includes(p));
if (wanted.length === 0) rmSync(OUT, { recursive: true, force: true });
mkdirSync(join(OUT, 'assets'), { recursive: true });
const queue = [...pages];
const failed: Page[] = [];
await Promise.all(Array.from({ length: PARALLEL }, async () => {
  for (let next = queue.shift(); next; next = queue.shift()) if (!(await child(next))) failed.push(next);
}));
if (failed.length > 0) {
  console.error(`not built: ${failed.join(', ')}`);
  process.exit(1);
}
// the documentation site uses the same icon
copyFileSync(join(ROOT, '..', 'docs', 'assets', 'favicon.svg'), join(OUT, 'assets', 'favicon.svg'));
// the licences of the bundled packages, from the lockfile: nothing to keep up to date by hand
writeFileSync(join(OUT, 'assets', 'NOTICE'), renderNotice(bundledPackages(JSON.parse(readFileSync(join(ROOT, 'package-lock.json'), 'utf8')) as Lockfile)));
// GitLens copies the files named here out of the jar, because a jar cannot be listed as a folder
const listed = readdirSync(OUT, { recursive: true, withFileTypes: true })
  .filter((entry) => entry.isFile() && entry.name !== 'files.txt')
  .map((entry) => relative(OUT, join(entry.parentPath, entry.name)).split(sep).join('/'))
  .sort();
writeFileSync(join(OUT, 'files.txt'), listed.join('\n') + '\n');
