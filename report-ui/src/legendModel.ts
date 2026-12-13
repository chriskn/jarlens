import { rule } from './format';

export interface Rule { id: string; text: string; title?: string; meaning?: string }
export interface LegendColumn { key: string; label?: string; shortLabel?: string; description: string }
export interface LegendFile { file: string; columns: LegendColumn[] }
export interface SettingGroup { group: string; items: { key: string; value: string; title: string; meaning: string }[] }

const GROUP_LABEL: Record<string, string> = {
  cycles: 'Tangles', suppression: 'Suppression', reviewCandidates: 'Hotspot rules', summaryLists: 'Hotspot lists', distributions: 'Distributions'
};
const GROUP_ORDER = ['Tangles', 'Suppression', 'Hotspot rules', 'Hotspot lists', 'Distributions'];

const capitalised = (text: string) => text.charAt(0).toUpperCase() + text.slice(1);

/** The group of a setting: the first part of its key, a key without a dot is a setting of the tangles. */
function groupOf(id: string): { group: string; key: string } {
  const dot = id.indexOf('.');
  if (dot < 0) {
    return { group: GROUP_LABEL.cycles, key: id };
  }
  const prefix = id.slice(0, dot);
  return { group: GROUP_LABEL[prefix] ?? capitalised(prefix), key: id.slice(dot + 1) };
}

/** The settings of this run in groups: the known groups in a fixed order, then any other in the order it appears. */
export function groupSettings(rules: readonly Rule[]): SettingGroup[] {
  const groups = new Map<string, SettingGroup>();
  for (const rule of rules) {
    const { group, key } = groupOf(rule.id);
    const entry = groups.get(group) ?? { group, items: [] };
    entry.items.push({ key, value: rule.text, title: rule.title ?? key, meaning: rule.meaning ?? '' });
    groups.set(group, entry);
  }
  const rank = (name: string) => (GROUP_ORDER.includes(name) ? GROUP_ORDER.indexOf(name) : GROUP_ORDER.length);
  return [...groups.values()].sort((a, b) => rank(a.group) - rank(b.group));
}

const TABLE_FILES = ['packages', 'classes', 'methods', 'violations'];

/** The name of a data file as the pages say it: the four tables by their page, the others in words (`tangle-members` is Tangle members). */
export function fileLabel(file: string): string {
  const words = file.replace(/-/g, ' ');
  return words.charAt(0).toUpperCase() + words.slice(1);
}

/** A value of a setting as people read it: the signs of a rule, a list with commas. */
export const settingValue = (value: string): string => rule(value).replace(/;/g, ', ');

/** The four tables of the pages first, then the other data files in their order. */
export function orderFiles(files: readonly LegendFile[]): LegendFile[] {
  const rank = (f: LegendFile) => (TABLE_FILES.includes(f.file) ? TABLE_FILES.indexOf(f.file) : TABLE_FILES.length);
  return [...files].sort((a, b) => rank(a) - rank(b));
}

export function filterColumns(columns: readonly LegendColumn[], text: string): LegendColumn[] {
  const needle = text.trim().toLowerCase();
  if (!needle) {
    return [...columns];
  }
  return columns.filter((c) => [c.key, c.label ?? '', c.description].some((part) => part.toLowerCase().includes(needle)));
}
