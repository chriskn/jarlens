import { describe, expect, it } from 'vitest';
import { NAV_PAGES } from '../src/navPages';
import { shellBody, shellHead } from '../scripts/shell';

describe('the shell a page paints before its script has loaded', () => {
  it('links every page of the navigation and marks the current one', () => {
    const body = shellBody('tangles');

    for (const entry of NAV_PAGES) {
      expect(body).toContain(`href="${entry.page}.html"`);
    }
    expect(body.match(/class="current"/g)).toHaveLength(1);
    expect(body).toContain('class="current" aria-current="page">Tangles</a>');
  });

  it('has the title of the page in its head', () => {
    expect(shellBody('index')).toContain('<h1>Summary</h1>');
  });

  it('restores the hidden navigation before the first paint', () => {
    expect(shellHead()).toContain("getItem('jarlens.nav') === 'min'");
  });
});
