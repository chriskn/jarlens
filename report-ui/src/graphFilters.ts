// The filters of the graph as pure functions over ids, scores and links: what is hidden, faded or marked. The picture
// applies the sets in one batch; nothing here knows Cytoscape.

export interface Item {
  id: string;
  /** The box this node sits in; a box with a node that stays is never hidden, faded or dimmed. */
  parent?: string;
  /** Ca + Ce: how strongly the node is coupled. */
  score: number;
  /** The text the search looks at besides the id. */
  label?: string;
  /** No dependency at all; derived from the links when it is not given. */
  isolated?: boolean;
  /** A box (`package`) or a class; what a search with a scope looks at. */
  kind?: 'package' | 'class';
}

export interface Link {
  source: string;
  target: string;
}

export interface ViewOptions {
  /** Show the top N percent by score, 100 shows all. */
  topPercent: number;
  search: RegExp | null;
  /** Decides a node for the search instead of [search] (a scope, the camel-case reading); the regex then only says that a search is on. */
  matches?: (item: Item) => boolean;
  /** What the search does with a node that does not match: dim it, hide it, or (focus) keep the matches and their neighbourhood clear. */
  searchMode: 'dim' | 'hide' | 'focus';
  /** 0 is off; 1 to 3 keep the neighbourhood of [focusId] clear (of the matches in the search mode focus, where 0 reads as 1). */
  focusDepth: number;
  focusId?: string;
  hideIsolated: boolean;
}

export interface ViewSets {
  hidden: Set<string>;
  dim: Set<string>;
  far: Set<string>;
  top5: Set<string>;
}

export const FOCUS_DEPTHS = [0, 1, 2, 3];

/** The classes of a node the filters hid, dimmed or faded: such a node is not part of the view and does not react to the pointer. */
export const INERT_CLASSES = ['hidden', 'dim', 'out'];

/** Whether a node ignores hover, click and double-click; [hasClass] says whether it carries a class. */
export const isInert = (hasClass: (name: string) => boolean): boolean => INERT_CLASSES.some(hasClass);
const TOP = 5;

const byScore = (a: Item, b: Item) => b.score - a.score || a.id.localeCompare(b.id);

/** The ids of the top [percent] of the items by score; items that tie with the last one kept stay. */
export function topPercentIds(items: Item[], percent: number): Set<string> {
  if (percent >= 100 || items.length === 0) return new Set(items.map((i) => i.id));
  const wanted = Math.max(1, Math.ceil((items.length * Math.max(percent, 0)) / 100));
  const sorted = [...items].sort(byScore);
  const cutoff = sorted[wanted - 1].score;
  return new Set(sorted.filter((i) => i.score >= cutoff).map((i) => i.id));
}

/** The [TOP] most coupled of the items. */
export const topIds = (items: Item[]): Set<string> => new Set([...items].sort(byScore).slice(0, TOP).map((i) => i.id));

/** The items without a link to another item of the list. */
export function isolatedIds(items: Item[], links: Link[]): Set<string> {
  const ids = new Set(items.map((i) => i.id));
  const used = new Set<string>();
  links.forEach((l) => {
    if (l.source !== l.target && ids.has(l.source) && ids.has(l.target)) {
      used.add(l.source);
      used.add(l.target);
    }
  });
  return new Set(items.filter((i) => (i.isolated !== undefined ? i.isolated : !used.has(i.id))).map((i) => i.id));
}

/** [start] (one id or a group of ids) and everything within [depth] links of it, in either direction. */
export function neighbourhood(links: Link[], start: string | Iterable<string>, depth: number): Set<string> {
  const near = new Map<string, string[]>();
  const add = (a: string, b: string) => near.set(a, [...(near.get(a) ?? []), b]);
  links.forEach((l) => {
    add(l.source, l.target);
    add(l.target, l.source);
  });
  const seen = new Set(typeof start === 'string' ? [start] : start);
  let frontier = [...seen];
  for (let step = 0; step < depth && frontier.length > 0; step++) {
    const next: string[] = [];
    frontier.forEach((id) => (near.get(id) ?? []).forEach((other) => {
      if (!seen.has(other)) {
        seen.add(other);
        next.push(other);
      }
    }));
    frontier = next;
  }
  return seen;
}

/**
 * Composes the filters: top N and isolated hide; the search dims or hides what does not match; focus fades what is
 * further than the depth from the focused node; the top 5 are chosen among what stays visible. A hidden node is never
 * dimmed or faded as well.
 */
export function computeView(items: Item[], links: Link[], options: ViewOptions): ViewSets {
  const hidden = new Set<string>();
  const keep = topPercentIds(items, options.topPercent);
  items.forEach((i) => keep.has(i.id) || hidden.add(i.id));
  if (options.hideIsolated) isolatedIds(items, links).forEach((id) => hidden.add(id));

  const dim = new Set<string>();
  let matches: string[] = [];
  if (options.search || options.matches) {
    const regex = options.search;
    const matched = options.matches ?? ((i: Item) => regex!.test(i.label ?? '') || regex!.test(i.id));
    if (options.searchMode === 'focus') matches = items.filter(matched).map((i) => i.id);
    else {
      items.filter((i) => !matched(i)).forEach((i) => {
        if (options.searchMode === 'hide') hidden.add(i.id);
        else dim.add(i.id);
      });
    }
  }

  const far = new Set<string>();
  // the focus starts at the matches of a search in the mode focus, else at the selected node
  const seeds = matches.length > 0 ? matches : options.focusId && items.some((i) => i.id === options.focusId) ? [options.focusId] : [];
  const depth = matches.length > 0 ? Math.max(options.focusDepth, 1) : options.focusDepth;
  if (depth > 0 && seeds.length > 0) {
    // the focus group is the start and everything it holds, however deep; the focus is the group and what lies
    // within the depth of any member of it, so the nodes outside that an unfolded package depends on are in focus too
    const group = new Set(seeds);
    for (let grown = true; grown;) {
      grown = false;
      items.forEach((i) => {
        if (i.parent !== undefined && group.has(i.parent) && !group.has(i.id)) {
          group.add(i.id);
          grown = true;
        }
      });
    }
    const near = neighbourhood(links, group, depth);
    items.filter((i) => !near.has(i.id)).forEach((i) => far.add(i.id));
  }

  // a box that holds a node that stays is not hidden, faded or dimmed itself
  const parentOf = new Map(items.filter((i) => i.parent).map((i) => [i.id, i.parent!]));
  const ancestors = (id: string) => {
    const found: string[] = [];
    for (let p = parentOf.get(id); p !== undefined && found.length < items.length; p = parentOf.get(p)) found.push(p);
    return found;
  };
  items.forEach((i) => {
    const shown = !hidden.has(i.id);
    ancestors(i.id).forEach((p) => {
      if (shown) hidden.delete(p);
      if (!dim.has(i.id)) dim.delete(p);
      if (!far.has(i.id)) far.delete(p);
    });
  });
  const visible = items.filter((i) => !hidden.has(i.id));
  hidden.forEach((id) => {
    dim.delete(id);
    far.delete(id);
  });
  return { hidden, dim, far, top5: topIds(visible) };
}
