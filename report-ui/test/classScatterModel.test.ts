import { describe, expect, it } from 'vitest';
import { CLASS_GROUPS, CLASS_METRICS, CLASS_PRESETS, classModel, isLogicClass } from '../src/classScatterModel';
import { defaultLog, formatValue, NONE, plotPoints } from '../src/scatterModel';

const thresholds = { weightedMethodsPerClass: '<= 100', cyclomaticComplexity: '<= 15', couplingBetweenObjects: '<= 10', lcom4: '<= 2' };

describe('class metrics and questions', () => {
  it('lists every metric once, in a known group', () => {
    const keys = CLASS_METRICS.map((m) => m.key);
    expect(new Set(keys).size).toBe(keys.length);
    expect(CLASS_METRICS.every((m) => CLASS_GROUPS.includes(m.group))).toBe(true);
  });

  it('offers the four agreed questions, each built from listed metrics', () => {
    expect(CLASS_PRESETS.map((p) => p.id)).toEqual(['tier', 'dominant', 'risk', 'god']);
    const keys = new Set(CLASS_METRICS.map((m) => m.key));
    for (const p of CLASS_PRESETS) {
      expect([p.x, p.y, p.size].every((k) => keys.has(k))).toBe(true);
      expect(p.colour === NONE || keys.has(p.colour)).toBe(true);
    }
  });

  it('puts WMC against the most complex method in the first question, where both limits are drawn', () => {
    const tier = CLASS_PRESETS[0];
    expect([tier.x, tier.y]).toEqual(['wmc', 'maxMethodCc']);
    expect(classModel.limitOf('wmc', thresholds)).toBe(100);
    expect(classModel.limitOf('maxMethodCc', thresholds)).toBe(15);
  });

  it('draws the JarLens WMC limit, not the 47 of the book, and the ATFD limit of 5 for the God class question', () => {
    expect(classModel.limitOf('wmc', thresholds)).toBe(100);
    expect(classModel.limitOf('atfd', thresholds)).toBe(5);
    expect(classModel.limitOf('methodCount', thresholds)).toBeUndefined();
  });

  it('starts counts on a log axis and ratios on a linear one', () => {
    expect(defaultLog('wmc', CLASS_METRICS)).toBe(true);
    expect(defaultLog('tcc', CLASS_METRICS)).toBe(false);
    expect(defaultLog('instability', CLASS_METRICS)).toBe(false);
  });

  it('knows that a high TCC is good', () => {
    expect(CLASS_METRICS.find((m) => m.key === 'tcc')?.higherIsBetter).toBe(true);
    expect(CLASS_METRICS.find((m) => m.key === 'wmc')?.higherIsBetter).toBeUndefined();
  });
});

describe('class points', () => {
  const rows = [
    { class: 'a.One', wmc: 10, atfd: 6, tcc: 0.2, methodCount: 4 },
    { class: 'a.Two', wmc: 50, atfd: 0, tcc: null, methodCount: 9 },
    { class: 'a.Three', wmc: null, atfd: 1, tcc: 0.5, methodCount: 2 }
  ];
  const options = { nameKey: classModel.nameKey, skipUndefined: classModel.skipUndefined };

  it('names the points by class', () => {
    expect(plotPoints(rows, { x: 'atfd', y: 'wmc', size: 'methodCount', colour: 'tcc' }, false, false, options).shown[0].name).toBe('a.One');
  });

  it('counts a class whose X or Y is undefined instead of drawing it at 0', () => {
    const { shown, missing } = plotPoints(rows, { x: 'atfd', y: 'wmc', size: 'methodCount', colour: 'none' }, false, false, options);
    expect(shown.map((p) => p.name)).toEqual(['a.One', 'a.Two']);
    expect(missing).toBe(1);
  });

  it('keeps a class whose colour is undefined, with no colour value', () => {
    const { shown } = plotPoints(rows, { x: 'atfd', y: 'wmc', size: 'methodCount', colour: 'tcc' }, false, false, options);
    expect(Number.isNaN(shown[1].colour)).toBe(true);
    expect(formatValue(shown[1].colour)).toBe('undefined');
  });

  it('counts the zeros of a log axis apart from the undefined ones', () => {
    const { hidden, missing } = plotPoints(rows, { x: 'atfd', y: 'wmc', size: 'methodCount', colour: 'none' }, true, false, options);
    expect([hidden, missing]).toEqual([1, 1]);
  });
});

describe('logic classes', () => {
  it('keeps the kinds of the distribution population and drops data classes, records, enums and the like', () => {
    expect(['Class', 'Object', 'FileFacade', 'Abstract'].every((k) => isLogicClass({ kind: k }))).toBe(true);
    expect(['DataClass', 'Record', 'Enum', 'Interface', 'Annotation', 'Synthetic', 'Companion'].some((k) => isLogicClass({ kind: k }))).toBe(false);
  });
});
