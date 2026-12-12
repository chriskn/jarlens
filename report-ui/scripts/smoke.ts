// Smoke test of the report on file://: every page opens in a real browser, draws something, shows no error box, writes
// no console error or warning and asks for nothing outside its own folder (26-03 step 3).
// Usage: npm run smoke -- <report folder>   (default: sample/report, written by the Gradle task reportUiSample)
import { existsSync, readdirSync, readFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { chromium, type Browser } from 'playwright-core';
import { bundledPackages, missingFromNotice, type Lockfile } from './notice';
import { folderUrl, pageProblems, type PageObservation } from './smokeRules';

const ROOT = join(dirname(fileURLToPath(import.meta.url)), '..');
const folder = resolve(process.argv[2] ?? join(ROOT, 'sample', 'report'));
const base = folderUrl(folder);

// Besides each page, the links other pages build: a filtered table, a column list of the legend.
const LINKS = ['violations.html?type=GOD_CLASS', 'violations.html?severity=HIGH', 'legend.html#classes', 'metrics.html?pkg=com.github.chriskn.jarlens'];

/** The bundled Chromium of Playwright (CI installs it), else the Chrome of this machine. */
async function launch(): Promise<Browser> {
  try {
    return await chromium.launch();
  } catch {
    return chromium.launch({ channel: 'chrome' });
  }
}

async function observe(browser: Browser, target: string): Promise<PageObservation> {
  const page = await browser.newPage();
  const observation: PageObservation = { page: target, folder: base, requests: [], messages: [], pageErrors: [], failedRequests: [], appChildren: 0, alerts: 0 };
  page.on('request', (request) => observation.requests.push(request.url()));
  page.on('requestfailed', (request) => observation.failedRequests.push(request.url()));
  page.on('console', (message) => observation.messages.push({ type: message.type(), text: message.text() }));
  page.on('pageerror', (error) => observation.pageErrors.push(String(error)));
  await page.goto(`${base}${target}`);
  // a page draws after its scripts ran; a page that never draws is a finding, not a timeout of the test
  await page.waitForFunction(() => (document.querySelector('#app')?.childElementCount ?? 0) > 0, undefined, { timeout: 15000 }).catch(() => undefined);
  await page.waitForTimeout(500);
  observation.appChildren = await page.locator('#app > *').count();
  observation.alerts = await page.locator('[role="alert"]').count();
  await page.close();
  return observation;
}

const pages = readdirSync(folder).filter((name) => name.endsWith('.html')).sort();
if (pages.length === 0) {
  console.error(`No page in ${folder}. Write the report first (gradle reportUiSample).`);
  process.exit(2);
}

// the NOTICE of the report names every package the pages bundle (it is written from the lockfile at build time)
const problems: string[] = [];
const noticeFile = join(folder, 'assets', 'NOTICE');
if (!existsSync(noticeFile)) {
  problems.push('assets/NOTICE does not exist');
} else {
  const lock = JSON.parse(readFileSync(join(ROOT, 'package-lock.json'), 'utf8')) as Lockfile;
  const missing = missingFromNotice(readFileSync(noticeFile, 'utf8'), bundledPackages(lock));
  problems.push(...missing.map((name) => `assets/NOTICE does not name ${name}`));
}
console.log(`${problems.length === 0 ? 'ok  ' : 'FAIL'} assets/NOTICE`);

const browser = await launch();
for (const target of [...pages, ...LINKS]) {
  const found = pageProblems(await observe(browser, target));
  console.log(`${found.length === 0 ? 'ok  ' : 'FAIL'} ${target}`);
  problems.push(...found);
}
await browser.close();

if (problems.length > 0) {
  console.error(`\n${problems.length} problem(s):\n${problems.map((p) => `- ${p}`).join('\n')}`);
  process.exit(1);
}
console.log(`\n${pages.length + LINKS.length} pages ok in ${folder}`);
