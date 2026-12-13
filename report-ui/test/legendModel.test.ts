import { describe, expect, it } from 'vitest';
import { fileLabel, filterColumns, groupSettings, orderFiles, settingValue } from '../src/legendModel';

const rules = [
  { id: 'packageTangleSize', text: '<= 0' },
  { id: 'suppression.godClass.maxCbo', text: '<= -1', title: 'God class: coupling that is acceptable', meaning: 'A God class with a CBO up to this value is suppressed.' },
  { id: 'reviewCandidates.wmc', text: '>= 100' },
  { id: 'suppression.dataPackage.share', text: '>= 0.5' },
  { id: 'distributions.minN', text: '30' },
  { id: 'summaryLists.topCriticalCount', text: '10' },
  { id: 'odd.thing', text: '1' }
];

describe('the settings of a run', () => {
  it('come in groups by the first part of the key, in a fixed order', () => {
    expect(groupSettings(rules).map((g) => g.group)).toEqual(['Tangles', 'Suppression', 'Dominant method and broad classes', 'Summary lists', 'Distributions', 'Odd']);
  });

  it('keep the order of the keys inside a group and drop the group from the name', () => {
    const suppression = groupSettings(rules).find((g) => g.group === 'Suppression');
    expect(suppression?.items.map((i) => [i.key, i.value])).toEqual([['godClass.maxCbo', '<= -1'], ['dataPackage.share', '>= 0.5']]);
  });

  it('carry the title and the meaning of a setting, the key as title without them', () => {
    const items = groupSettings(rules).flatMap((g) => g.items);
    expect(items.find((i) => i.key === 'godClass.maxCbo')).toMatchObject({ title: 'God class: coupling that is acceptable', meaning: 'A God class with a CBO up to this value is suppressed.' });
    expect(items.find((i) => i.key === 'thing')).toMatchObject({ title: 'thing', meaning: '' });
  });

  it('lose no setting', () => {
    expect(groupSettings(rules).flatMap((g) => g.items)).toHaveLength(rules.length);
  });

  it('are empty without rules', () => {
    expect(groupSettings([])).toEqual([]);
  });
});

describe('the files of the column reference', () => {
  it('start with the four tables of the pages, then the data files as they come', () => {
    const files = ['nodes', 'violations', 'tangle-members', 'packages', 'methods', 'classes'].map((file) => ({ file, columns: [] }));
    expect(orderFiles(files).map((f) => f.file)).toEqual(['packages', 'classes', 'methods', 'violations', 'nodes', 'tangle-members']);
  });
});

describe('the column filter', () => {
  const columns = [{ key: 'wmc', label: 'Complexity (WMC)', description: 'Weighted methods' }, { key: 'ca', description: 'Afferent coupling' }];

  it('matches label, key and description without regard to case', () => {
    expect(filterColumns(columns, 'COMPLEX')).toHaveLength(1);
    expect(filterColumns(columns, 'ca')).toHaveLength(1);
    expect(filterColumns(columns, 'afferent')).toHaveLength(1);
  });

  it('lets everything pass for an empty text', () => {
    expect(filterColumns(columns, '  ')).toHaveLength(2);
  });
});

describe('the texts of the legend', () => {
  it('names a data file in words', () => {
    expect(fileLabel('tangle-members')).toBe('Tangle members');
    expect(fileLabel('packages')).toBe('Packages');
  });

  it('writes a setting with real signs and a list with commas', () => {
    expect(settingValue('>= 0.5')).toBe('≥ 0.5');
    expect(settingValue('DataClass;Record;Enum')).toBe('DataClass, Record, Enum');
  });
});
