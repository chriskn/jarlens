// One Vite build per page with IIFE output: Chrome blocks ES modules on file://, and Rollup writes no IIFE
// for a build with several inputs (26-CONTEXT correction 2). Shared code is bundled into each page.
import vue from '@vitejs/plugin-vue';
import { copyFileSync, mkdirSync, readdirSync, readFileSync, rmSync, statSync, writeFileSync } from 'node:fs';
import { dirname, join, relative, sep } from 'node:path';
import { fileURLToPath } from 'node:url';
import { build } from 'vite';
import { bundledPackages, renderNotice, type Lockfile } from './notice';
import { shellBody, shellHead } from './shell';
import type { Page } from '../src/links';

const ROOT = join(dirname(fileURLToPath(import.meta.url)), '..');
const OUT = join(ROOT, 'dist', 'report');

const PAGES: Record<string, { title: string; data: string[] }> = {
  index: { title: 'JarLens report', data: ['summary', 'scoring'] },
  scoring: { title: 'Scoring', data: ['summary', 'scoring'] },
  violations: { title: 'Violations', data: ['summary', 'legend', 'violations'] },
  hotspots: { title: 'Hotspots', data: ['summary', 'legend', 'classes', 'packages'] },
  metrics: { title: 'Metrics', data: ['legend', 'summary', 'shards', 'packages', 'classes', 'nodes', 'package-dependencies'] },
  tangles: { title: 'Tangles', data: ['summary', 'legend', 'shards', 'tangles', 'tangle-members', 'tangle-back-edges', 'nodes', 'package-dependencies'] },
  graph: { title: 'Graph', data: ['summary', 'shards', 'graph', 'tangle-members'] },
  legend: { title: 'Legend', data: ['summary', 'legend'] }
};

function html(name: string): string {
  const page = PAGES[name];
  const scripts = page.data.map((d) => `  <script src="data/${d}.js"></script>`).join('\n');
  return `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>${page.title} - JarLens</title>
  <link rel="icon" href="assets/favicon.svg">
  <link rel="stylesheet" href="assets/${name}.css">
${shellHead()}
</head>
<body>
  <div id="app">${shellBody(name as Page)}</div>
${scripts}
  <script src="assets/${name}.js"></script>
</body>
</html>
`;
}

rmSync(OUT, { recursive: true, force: true });
mkdirSync(join(OUT, 'assets'), { recursive: true });
// the documentation site uses the same icon
copyFileSync(join(ROOT, '..', 'docs', 'assets', 'favicon.svg'), join(OUT, 'assets', 'favicon.svg'));

const sizes: Record<string, { js: number; css: number }> = {};
for (const name of Object.keys(PAGES)) {
  await build({
    root: ROOT,
    configFile: false,
    logLevel: 'warn',
    plugins: [vue()],
    define: { 'process.env.NODE_ENV': '"production"' },
    build: {
      outDir: OUT,
      emptyOutDir: false,
      copyPublicDir: false,
      target: 'es2020',
      lib: {
        entry: join(ROOT, 'src', 'pages', `${name}.ts`),
        formats: ['iife'],
        name: `JarlensPage_${name}`,
        fileName: () => `assets/${name}.js`,
        cssFileName: `assets/${name}`
      }
    }
  });
  writeFileSync(join(OUT, `${name}.html`), html(name));
  sizes[name] = { js: statSync(join(OUT, 'assets', `${name}.js`)).size, css: statSync(join(OUT, 'assets', `${name}.css`)).size };
}

// the licences of the bundled packages, from the lockfile: nothing to keep up to date by hand
writeFileSync(join(OUT, 'assets', 'NOTICE'), renderNotice(bundledPackages(JSON.parse(readFileSync(join(ROOT, 'package-lock.json'), 'utf8')) as Lockfile)));
// The Kotlin writer copies the pages and assets named here out of the jar (a jar cannot be listed as a folder).
const listed = readdirSync(OUT, { recursive: true, withFileTypes: true })
  .filter((entry) => entry.isFile())
  .map((entry) => relative(OUT, join(entry.parentPath, entry.name)).split(sep).join('/'))
  .sort();
writeFileSync(join(OUT, 'files.txt'), listed.join('\n') + '\n');
writeFileSync(join(ROOT, 'dist', 'bundle-sizes.json'), JSON.stringify(sizes, null, 2) + '\n');

console.log('page         js (kB)  css (kB)');
for (const [name, size] of Object.entries(sizes)) {
  console.log(`${name.padEnd(12)} ${(size.js / 1024).toFixed(0).padStart(7)}  ${(size.css / 1024).toFixed(0).padStart(8)}`);
}
console.log(`built ${OUT} (${readFileSync(join(OUT, 'index.html')).length} bytes index.html)`);
