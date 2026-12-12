import { describe, expect, it } from 'vitest';
import { camelRegex, compileQuery, indexOf, matchesQuery, search, type Entry, type SearchScope } from '../src/graphSearch';

const ROWS = [
  { name: 'app', level: 'package', kind: '', package: '', external: false },
  { name: 'app.export', level: 'package', kind: '', package: '', external: false },
  { name: 'app.export.html', level: 'package', kind: '', package: '', external: false },
  { name: 'app.export.html.HtmlReportWriter', level: 'class', kind: 'Class', package: 'app.export.html', external: false },
  { name: 'app.export.html.HtmlTable', level: 'class', kind: 'Class', package: 'app.export.html', external: false },
  { name: 'app.export.ReportWriter', level: 'class', kind: 'Interface', package: 'app.export', external: false },
  { name: 'app.model.Html', level: 'class', kind: 'Class', package: 'app.model', external: false },
  { name: 'java.lang.String', level: 'external', kind: '', package: 'java.lang', external: true }
];
const INDEX = indexOf(ROWS);
const find = (text: string, scope: SearchScope = 'all') => {
  const { query } = compileQuery(text, scope);
  return search(INDEX, query!, 50).hits.map((e) => e.name);
};

describe('the index', () => {
  it('holds the packages and classes of the JAR with the short name and the holder, not external classes', () => {
    expect(INDEX).toHaveLength(7);
    expect(INDEX.find((e) => e.name === 'app.export.html')).toEqual({ name: 'app.export.html', label: 'html', kind: 'package', pkg: 'app.export' });
    expect(INDEX.find((e) => e.name === 'app.export.html.HtmlTable')).toEqual(
      { name: 'app.export.html.HtmlTable', label: 'HtmlTable', kind: 'class', pkg: 'app.export.html' }
    );
  });

  it('keeps to the start package of the page and leaves the start package itself out', () => {
    expect(indexOf(ROWS, 'app.export').map((e) => e.name)).toEqual(
      ['app.export.html', 'app.export.html.HtmlReportWriter', 'app.export.html.HtmlTable', 'app.export.ReportWriter']
    );
  });
});

describe('the camel-case reading', () => {
  it('reads every capital as the start of a hump of the short name', () => {
    expect(camelRegex('HRW')!.test('HtmlReportWriter')).toBe(true);
    expect(camelRegex('HtmlRW')!.test('HtmlReportWriter')).toBe(true);
    expect(camelRegex('HRW')!.test('HtmlWriterReport')).toBe(false);
    expect(camelRegex('HT')!.test('HtmlReportWriter')).toBe(false);
  });

  it('applies to a text with a capital and name characters only, and takes the first letter as a capital', () => {
    expect(camelRegex('html')).toBeNull();
    expect(camelRegex('a.b')).toBeNull();
    expect(camelRegex('hRW')!.test('HtmlReportWriter')).toBe(true);
  });
});

describe('the query', () => {
  it('is empty for an empty text and an error for a text that is no regular expression', () => {
    expect(compileQuery('  ', 'all')).toEqual({ query: null, error: false });
    expect(compileQuery('(', 'all')).toEqual({ query: null, error: true });
  });

  it('matches without regard to case, the short and the full name', () => {
    expect(find('htmltable')).toEqual(['app.export.html.HtmlTable']);
    expect(find('export\\.html\\.')).toEqual(['app.export.html.HtmlTable', 'app.export.html.HtmlReportWriter']);
  });

  it('finds a class by its capitals', () => {
    expect(find('HRW')).toEqual(['app.export.html.HtmlReportWriter']);
  });

  it('keeps to the scope', () => {
    expect(find('html', 'package')).toEqual(['app.export.html']);
    expect(find('html', 'class')).toEqual(['app.model.Html', 'app.export.html.HtmlTable', 'app.export.html.HtmlReportWriter']);
    expect(find('html', 'all')).toHaveLength(4);
  });

  it('decides a node of the picture the same way', () => {
    const { query } = compileQuery('HRW', 'class');
    expect(matchesQuery(query!, 'app.export.html.HtmlReportWriter', 'HtmlReportWriter', 'class')).toBe(true);
    expect(matchesQuery(query!, 'app.export.html.HtmlReportWriter', 'HtmlReportWriter', 'package')).toBe(false);
  });
});

describe('the ranking', () => {
  const entry = (name: string): Entry => ({ name, label: name.slice(name.lastIndexOf('.') + 1), kind: 'class', pkg: '' });

  it('puts the equal short name first, then one starting with the text, then one containing it, then the rest', () => {
    const index = ['z.XHtml', 'z.HtmlAll', 'a.Html', 'b.Other.html.Thing'].map(entry);
    const { query } = compileQuery('html', 'all');
    expect(search(index, query!, 10).hits.map((e) => e.name)).toEqual(['a.Html', 'z.HtmlAll', 'z.XHtml', 'b.Other.html.Thing']);
  });

  it('cuts the list at the limit and still counts all hits', () => {
    const { query } = compileQuery('Html', 'all');
    expect(search(INDEX, query!, 2)).toEqual({ hits: expect.any(Array), total: 4 });
    expect(search(INDEX, query!, 2).hits).toHaveLength(2);
  });
});
