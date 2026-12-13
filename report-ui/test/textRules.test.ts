// The text rules of the report (27-07, `Festlegungen für JarLens` of the style guide): every sentence a reader sees follows them.
// The test reads the sources and checks each string that holds prose, which is a string of at least three words.
import { readdirSync, readFileSync } from 'node:fs';
import { join, relative } from 'node:path';
import { describe, expect, it } from 'vitest';

const SRC = join(__dirname, '..', 'src');
const SKIP = new Set(['logoShape.ts']);

function files(dir: string): string[] {
  return readdirSync(dir, { withFileTypes: true }).flatMap((entry) => {
    const path = join(dir, entry.name);
    if (entry.isDirectory()) return files(path);
    return /\.(vue|ts)$/.test(entry.name) && !SKIP.has(entry.name) ? [path] : [];
  });
}

/** The strings and the text nodes of a source file that can be read as prose. */
function prose(source: string): string[] {
  // the expressions of a template are code: only the text of an attribute that is shown (title, aria-label) stays
  source = source.replace(/\s(v-[\w-]+|@[\w.:-]+|:(style|class|key|value|disabled|open|min|max|id|is|href|src|type|name|for|rows|columns|items|option|options|elements|model|data|height|width|size|selected|filter|nodes))="[^"]*"/g, ' ');
  const found: string[] = [];
  const quoted = /'((?:[^'\\\n]|\\.)*)'|"((?:[^"\\\n]|\\.)*)"|`((?:[^`\\]|\\.)*)`/g;
  for (const m of source.matchAll(quoted)) found.push(m[1] ?? m[2] ?? m[3] ?? '');
  for (const m of source.matchAll(/>([^<>{}\n]{12,})</g)) found.push(m[1]);
  return found.filter((text) => text.trim().split(/\s+/).filter((w) => /[A-Za-z]{2}/.test(w)).length >= 3 && !looksLikeCode(text));
}

function looksLikeCode(text: string): boolean {
  return /=>|\$\{[^}]*\}\s*[=(]|\b[a-z-]+:\s*[\w#.%()-]+;|\bfunction\b|^\s*(import|export|const|return)\b|var\(--|^\s*\/\/|^[\w$.[\]-]+\(|\\[dws]|^\^|\.\*|\bdata:image/.test(text);
}

const RULES: [string, RegExp][] = [
  ['no >= or <= (write ≥ and ≤)', /(>=|<=)/],
  ['no x between numbers (write ×)', /\d\s?x\s?\d/],
  ['no semicolon', /;/],
  ['no file name', /\.(csv|txt|json)\b/],
  ['no command line option', /(^|\s)--[a-z]/],
  ['British spelling: colour', /\bColou?rs?\b(?<!Colour|Colours)|\bcolors?\b/],
  ['plural of class', /\bclasss\b/],
  ['no percent with a space', /\d %/]
];

describe('the texts of the report', () => {
  const all = files(SRC).flatMap((path) => prose(readFileSync(path, 'utf8')).map((text) => ({ file: relative(SRC, path), text })));

  it('has prose to check', () => {
    expect(all.length).toBeGreaterThan(100);
  });

  for (const [name, pattern] of RULES) {
    it(name, () => {
      expect(all.filter((entry) => pattern.test(entry.text)).map((entry) => `${entry.file}: ${entry.text.slice(0, 100)}`)).toEqual([]);
    });
  }
});
