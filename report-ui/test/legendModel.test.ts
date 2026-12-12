import { describe, expect, it } from 'vitest';
import { filterColumns, groupSettings, orderFiles } from '../src/legendModel';

const rules = [
  { id: 'packageComponentSize', text: '<= 0' },
  { id: 'suppression.godClass.maxCbo', text: '<= -1' },
  { id: 'reviewCandidates.wmc', text: '>= 100' },
  { id: 'suppression.dataPackage.share', text: '>= 0.5' },
  { id: 'distributions.minN', text: '30' },
  { id: 'summaryLists.topCriticalCount', text: '10' },
  { id: 'odd.thing', text: '1' }
];

describe('the settings of a run', () => {
  it('come in groups by the first part of the key, in a fixed order', () => {
    expect(groupSettings(rules).map((g) => g.group)).toEqual(['Dependency cycles', 'Suppression', 'Review candidates', 'Summary lists', 'Distributions', 'Odd']);
  });

  it('keep the order of the keys inside a group and drop the group from the name', () => {
    const suppression = groupSettings(rules).find((g) => g.group === 'Suppression');
    expect(suppression?.items).toEqual([{ key: 'godClass.maxCbo', value: '<= -1' }, { key: 'dataPackage.share', value: '>= 0.5' }]);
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
    const files = ['nodes', 'violations', 'cycle-members', 'packages', 'methods', 'classes'].map((file) => ({ file, columns: [] }));
    expect(orderFiles(files).map((f) => f.file)).toEqual(['packages', 'classes', 'methods', 'violations', 'nodes', 'cycle-members']);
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
