export interface Rule { id: string; text: string }
export interface LegendColumn { key: string; label?: string; description: string }
export interface LegendFile { file: string; columns: LegendColumn[] }
export interface SettingGroup { group: string; items: { key: string; value: string }[] }

const GROUP_LABEL: Record<string, string> = {
  cycles: 'Dependency cycles', suppression: 'Suppression', reviewCandidates: 'Review candidates', summaryLists: 'Summary lists', distributions: 'Distributions'
};
const GROUP_ORDER = ['Dependency cycles', 'Suppression', 'Review candidates', 'Summary lists', 'Distributions'];

const capitalised = (text: string) => text.charAt(0).toUpperCase() + text.slice(1);

/** The group of a setting: the first part of its key, a key without a dot is a setting of the cycle components. */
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
    entry.items.push({ key, value: rule.text });
    groups.set(group, entry);
  }
  const rank = (name: string) => (GROUP_ORDER.includes(name) ? GROUP_ORDER.indexOf(name) : GROUP_ORDER.length);
  return [...groups.values()].sort((a, b) => rank(a.group) - rank(b.group));
}

const TABLE_FILES = ['packages', 'classes', 'methods', 'violations'];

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
