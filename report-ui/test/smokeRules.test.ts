import { describe, expect, it } from 'vitest';
import { failsSmoke, folderUrl, isInsideFolder, pageProblems, type PageObservation } from '../scripts/smokeRules';

describe('the folder of a report as a URL', () => {
  it('ends with a slash and uses forward slashes, also for a Windows path', () => {
    expect(folderUrl('C:\\work\\sample\\report')).toBe('file:///C:/work/sample/report/');
    expect(folderUrl('/tmp/report/')).toBe('file:///tmp/report/');
  });
});

describe('a request of a page', () => {
  const folder = 'file:///C:/work/report/';

  it('is fine inside the report folder, with a query or a hash', () => {
    expect(isInsideFolder('file:///C:/work/report/data/summary.js', folder)).toBe(true);
    expect(isInsideFolder('file:///C:/work/report/violations.html?type=GOD_CLASS#x', folder)).toBe(true);
  });

  it('is fine inside a folder whose path has spaces or non-ASCII characters, which the browser reports percent-encoded', () => {
    const folder = folderUrl('C:/Users/John Doe/Björn/report');
    expect(isInsideFolder('file:///C:/Users/John%20Doe/Bj%C3%B6rn/report/data/summary.js', folder)).toBe(true);
    expect(isInsideFolder('file:///C:/Users/John%20Doe/other/data.js', folder)).toBe(false);
  });

  it('is fine for data and blob URLs, which stay in the page', () => {
    expect(isInsideFolder('data:image/png;base64,AAAA', folder)).toBe(true);
    expect(isInsideFolder('blob:null/1234', folder)).toBe(true);
  });

  it('is a failure for the network and for another folder, also a folder with the same start', () => {
    expect(isInsideFolder('https://cdn.example.com/lib.js', folder)).toBe(false);
    expect(isInsideFolder('file:///C:/work/other/x.js', folder)).toBe(false);
    expect(isInsideFolder('file:///C:/work/report-old/x.js', folder)).toBe(false);
  });
});

describe('a console message', () => {
  it('fails the smoke test as an error or a warning, not as log, info or debug', () => {
    expect(failsSmoke('error')).toBe(true);
    expect(failsSmoke('warning')).toBe(true);
    expect(failsSmoke('log')).toBe(false);
    expect(failsSmoke('info')).toBe(false);
    expect(failsSmoke('debug')).toBe(false);
  });
});

describe('a known warning', () => {
  it('is the Cytoscape note on the wheel sensitivity of the graph, and nothing else', () => {
    expect(failsSmoke('warning', 'You have set a custom wheel sensitivity.  This will make your app zoom unnaturally')).toBe(false);
    expect(failsSmoke('warning', 'You have set a custom something else')).toBe(true);
    expect(failsSmoke('error', 'You have set a custom wheel sensitivity.  This will make your app zoom unnaturally')).toBe(true);
  });
});

describe('the problems of a page', () => {
  const ok: PageObservation = { page: 'index.html', folder: 'file:///r/', requests: ['file:///r/index.html', 'file:///r/data/summary.js'], messages: [], pageErrors: [], failedRequests: [], appChildren: 3, alerts: 0 };

  it('are none for a page that loaded', () => {
    expect(pageProblems(ok)).toEqual([]);
  });

  it('name each kind: console, page error, failed request, outside request, empty page, alert', () => {
    const bad: PageObservation = {
      ...ok,
      requests: [...ok.requests, 'https://x.example/a.js'],
      messages: [{ type: 'warning', text: 'careful' }, { type: 'log', text: 'fine' }],
      pageErrors: ['boom'],
      failedRequests: ['file:///r/data/missing.js'],
      appChildren: 0,
      alerts: 1
    };
    const problems = pageProblems(bad);
    expect(problems).toHaveLength(6);
    expect(problems.join('\n')).toContain('index.html');
    expect(problems.some((p) => p.includes('https://x.example/a.js'))).toBe(true);
    expect(problems.some((p) => p.includes('careful'))).toBe(true);
    expect(problems.some((p) => p.includes('fine'))).toBe(false);
  });
});
