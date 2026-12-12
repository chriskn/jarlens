import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { initialDrawCount, LAYOUTS, layoutAllowed, layoutOptions, layoutReason } from '../src/graph';
import { DEFAULTS, graphBudget, resetTuning, setTuning, tuning } from '../src/graphBudget';
import { computeView, INERT_CLASSES, isInert, isolatedIds, neighbourhood, topIds, topPercentIds, type Item, type Link, type ViewOptions } from '../src/graphFilters';

const item = (id: string, score: number, extra: Partial<Item> = {}): Item => ({ id, score, ...extra });
const ids = (set: Set<string>) => [...set].sort();

const ITEMS = [item('a', 10), item('b', 8), item('c', 8), item('d', 3), item('e', 1), item('f', 0)];
const LINKS = [
  { source: 'a', target: 'b' }, { source: 'b', target: 'c' }, { source: 'c', target: 'd' }, { source: 'd', target: 'e' }
];
const OFF: ViewOptions = { topPercent: 100, search: null, searchMode: 'dim', focusDepth: 0, hideIsolated: false };

describe('top percent by coupling', () => {
  it('keeps everything at 100 percent and nothing is lost for an empty list', () => {
    expect(ids(topPercentIds(ITEMS, 100))).toEqual(['a', 'b', 'c', 'd', 'e', 'f']);
    expect(topPercentIds([], 50).size).toBe(0);
  });

  it('keeps the strongest share, rounded up, at least one', () => {
    expect(ids(topPercentIds(ITEMS, 20))).toEqual(['a', 'b', 'c']); // 2 wanted, b and c tie at the cutoff
    expect(ids(topPercentIds(ITEMS, 5))).toEqual(['a']);
    expect(ids(topPercentIds(ITEMS, 50))).toEqual(['a', 'b', 'c']);
  });

  it('keeps the items that tie with the last one kept', () => {
    expect(ids(topPercentIds([item('x', 5), item('y', 5), item('z', 5)], 10))).toEqual(['x', 'y', 'z']);
  });
});

describe('the five most coupled', () => {
  it('takes five by score, then name', () => {
    expect(ids(topIds(ITEMS))).toEqual(['a', 'b', 'c', 'd', 'e']);
    expect(ids(topIds([item('b', 1), item('a', 1)]))).toEqual(['a', 'b']);
  });
});

describe('isolated nodes', () => {
  it('derives them from the links, ignoring self loops and links to nodes that are not in the list', () => {
    const links = [...LINKS, { source: 'f', target: 'f' }, { source: 'f', target: 'zzz' }];
    expect(ids(isolatedIds(ITEMS, links))).toEqual(['f']);
  });

  it('trusts the flag a class carries, which also knows the dependencies outside its package', () => {
    const items = [item('a', 1, { isolated: false }), item('b', 1, { isolated: true }), item('c', 1)];
    expect(ids(isolatedIds(items, []))).toEqual(['b', 'c']);
  });
});

describe('focus depth', () => {
  it('walks the links in both directions, one to three steps', () => {
    expect(ids(neighbourhood(LINKS, 'c', 0))).toEqual(['c']);
    expect(ids(neighbourhood(LINKS, 'c', 1))).toEqual(['b', 'c', 'd']);
    expect(ids(neighbourhood(LINKS, 'c', 2))).toEqual(['a', 'b', 'c', 'd', 'e']);
    expect(ids(neighbourhood(LINKS, 'a', 3))).toEqual(['a', 'b', 'c', 'd']);
  });

  it('is finite on a cycle', () => {
    const cycle = [{ source: 'a', target: 'b' }, { source: 'b', target: 'a' }];
    expect(ids(neighbourhood(cycle, 'a', 3))).toEqual(['a', 'b']);
  });
});

describe('the composed view', () => {
  it('does nothing with every filter off, and marks the top five', () => {
    const view = computeView(ITEMS, LINKS, OFF);
    expect(view.hidden.size + view.dim.size + view.far.size).toBe(0);
    expect(ids(view.top5)).toEqual(['a', 'b', 'c', 'd', 'e']);
  });

  it('lets a matcher decide the search instead of the regex (scope, camel case), keeping the box of a match clear', () => {
    const nested = [
      item('p', 1, { kind: 'package' }), item('p.Hit', 1, { parent: 'p', kind: 'class' }), item('q', 1, { kind: 'package' }), item('q.Miss', 1, { parent: 'q', kind: 'class' })
    ];
    const matches = (i: Item) => i.kind === 'class' && i.id.endsWith('Hit');
    const view = computeView(nested, [], { ...OFF, search: /x/, matches });
    expect(ids(view.dim)).toEqual(['q', 'q.Miss']);
  });

  describe('the search in focus mode', () => {
    const matches = (i: Item) => i.id === 'a' || i.id === 'f';
    const focus = (extra: Partial<ViewOptions>) => computeView(ITEMS, LINKS, { ...OFF, search: /x/, matches, searchMode: 'focus', ...extra });

    it('keeps the matches and what lies within the depth of any of them clear, and fades the rest, nothing is dimmed or hidden', () => {
      const view = focus({ focusDepth: 1 });
      expect(ids(view.far)).toEqual(['c', 'd', 'e']);
      expect(view.dim.size + view.hidden.size).toBe(0);
    });

    it('reaches further with the depth, and reads an off depth as 1', () => {
      expect(ids(focus({ focusDepth: 2 }).far)).toEqual(['d', 'e']);
      expect(ids(focus({ focusDepth: 0 }).far)).toEqual(['c', 'd', 'e']);
    });

    it('takes what a match holds into the group, and leaves the picture alone when nothing matches', () => {
      const nested = [item('p', 1, { kind: 'package' }), item('p.in', 1, { parent: 'p' }), item('q', 1), item('r', 1)];
      const links = [{ source: 'p.in', target: 'q' }];
      const view = computeView(nested, links, { ...OFF, search: /x/, matches: (i) => i.id === 'p', searchMode: 'focus', focusDepth: 1 });
      expect(ids(view.far)).toEqual(['r']);
      expect(computeView(ITEMS, LINKS, { ...OFF, search: /x/, matches: () => false, searchMode: 'focus', focusDepth: 1 }).far.size).toBe(0);
    });

    it('wins over the selected node, which counts again when the search is empty', () => {
      expect(ids(focus({ focusDepth: 1, focusId: 'e' }).far)).toEqual(['c', 'd', 'e']);
      expect(ids(computeView(ITEMS, LINKS, { ...OFF, searchMode: 'focus', focusDepth: 1, focusId: 'e' }).far)).toEqual(['a', 'b', 'c', 'f']);
    });
  });

  it('does not let a hidden, dimmed or faded node react to the pointer, and every other node reacts', () => {
    const carries = (...names: string[]) => (name: string) => names.includes(name);
    ['hidden', 'dim', 'out'].forEach((name) => expect(isInert(carries(name)), name).toBe(true));
    expect(isInert(carries('hidden', 'out'))).toBe(true);
    expect(isInert(carries())).toBe(false);
    ['top5', 'hl', 'hl5', 'hover', 'package', 'class', 'unfolded', 'tangle'].forEach((name) => expect(isInert(carries(name)), name).toBe(false));
    // the classes that computeView's sets become in the picture are exactly the inert ones
    expect(INERT_CLASSES).toEqual(['hidden', 'dim', 'out']);
  });

  it('dims or hides what the search does not match, by name or label', () => {
    const regex = /^[ab]$/i;
    expect(ids(computeView(ITEMS, LINKS, { ...OFF, search: regex }).dim)).toEqual(['c', 'd', 'e', 'f']);
    const hidden = computeView(ITEMS, LINKS, { ...OFF, search: regex, searchMode: 'hide' });
    expect(ids(hidden.hidden)).toEqual(['c', 'd', 'e', 'f']);
    expect(hidden.dim.size).toBe(0);
    const byLabel = computeView([item('x1', 1, { label: 'Wanted' }), item('x2', 1, { label: 'Other' })], [], { ...OFF, search: /wanted/i });
    expect(ids(byLabel.dim)).toEqual(['x2']);
  });

  it('hides isolated nodes and the nodes outside the top percent', () => {
    expect(ids(computeView(ITEMS, LINKS, { ...OFF, hideIsolated: true }).hidden)).toEqual(['f']);
    expect(ids(computeView(ITEMS, LINKS, { ...OFF, topPercent: 20 }).hidden)).toEqual(['d', 'e', 'f']);
  });

  it('fades what is further than the focus depth from the focused node', () => {
    const view = computeView(ITEMS, LINKS, { ...OFF, focusDepth: 1, focusId: 'a' });
    expect(ids(view.far)).toEqual(['c', 'd', 'e', 'f']);
    expect(computeView(ITEMS, LINKS, { ...OFF, focusDepth: 1, focusId: 'unknown' }).far.size).toBe(0);
    expect(computeView(ITEMS, LINKS, { ...OFF, focusDepth: 0, focusId: 'a' }).far.size).toBe(0);
  });

  describe('the focus of an unfolded package', () => {
    // p holds q (which holds C) and D; C uses X, D is used by Y, X uses Z, W is unrelated
    const items: Item[] = ['p', 'q', 'C', 'D', 'X', 'Y', 'Z', 'W'].map((id) => ({
      id, score: 1, parent: { q: 'p', D: 'p', C: 'q' }[id as 'q' | 'D' | 'C']
    }));
    const links: Link[] = [
      { source: 'C', target: 'X' }, { source: 'Y', target: 'D' }, { source: 'X', target: 'Z' }, { source: 'q', target: 'D' }
    ];
    const far = (focusDepth: number, focusId: string) => ids(computeView(items, links, { ...OFF, focusDepth, focusId }).far);

    it('focuses a nested package with what it holds and what that is linked to, its own box stays clear', () => {
      expect(far(1, 'q')).toEqual(['W', 'Y', 'Z']);
    });

    it('puts what it holds, however deep, and every node linked to any of it in focus', () => {
      // p: C, q, D inside; X (from C) and Y (to D) linked; Z two links away, W unrelated
      expect(far(1, 'p')).toEqual(['W', 'Z']);
    });

    it('widens by the depth from every member of the group, not from the package alone', () => {
      expect(far(2, 'p')).toEqual(['W']);
      expect(far(3, 'p')).toEqual(['W']);
    });

    it('does not pull in the neighbours of a neighbour at depth 1 or a bystander inside the group', () => {
      expect(far(1, 'C')).toEqual(['D', 'W', 'Y', 'Z']);
    });

    it('leaves the box of a node that is in focus clear', () => {
      expect(far(1, 'D')).not.toContain('p');
    });
  });

  it('never dims or fades a node it hides, and picks the top five among the visible', () => {
    const view = computeView(ITEMS, LINKS, { ...OFF, topPercent: 20, search: /d|e/, focusDepth: 1, focusId: 'a' });
    expect(ids(view.hidden)).toEqual(['d', 'e', 'f']);
    view.hidden.forEach((id) => {
      expect(view.dim.has(id)).toBe(false);
      expect(view.far.has(id)).toBe(false);
    });
    expect(ids(view.top5)).toEqual(['a', 'b', 'c']);
    expect(ids(view.dim)).toEqual(['a', 'b', 'c']);
  });
});

describe('the node budget', () => {
  // the tests run in node: a window with the two things the tuning reads, the address and the session storage
  const fake = { location: { search: '' }, sessionStorage: new Map<string, string>() };
  const setUrl = (search: string) => {
    fake.location.search = search;
  };

  beforeEach(() => {
    fake.sessionStorage.clear();
    setUrl('');
    vi.stubGlobal('window', {
      location: fake.location,
      sessionStorage: {
        getItem: (k: string) => fake.sessionStorage.get(k) ?? null,
        setItem: (k: string, v: string) => fake.sessionStorage.set(k, v),
        removeItem: (k: string) => fake.sessionStorage.delete(k)
      }
    });
  });

  afterEach(() => {
    resetTuning();
    vi.unstubAllGlobals();
  });

  it('is 312 unless set, and every value has a default', () => {
    expect(graphBudget()).toBe(312);
    expect(DEFAULTS).toMatchObject({ budget: 312, drawMore: 50, animationLimit: 100, hoverEdgeLimit: 150 });
  });

  it('is set for the session and read by every user of it', () => {
    setTuning('budget', 75);
    expect(graphBudget()).toBe(75);
    expect(initialDrawCount(300, 25)).toBe(50); // what is left of the budget after the packages
    expect(initialDrawCount(30, 10)).toBe(30);
    expect(initialDrawCount(300, 80)).toBe(0);
    expect(initialDrawCount(300, 25, 200)).toBe(201); // a class that is asked for is drawn too
  });

  it('can come from the URL, which wins, and refuses values that are no number of at least one', () => {
    setTuning('budget', 75);
    setUrl('?budget=400&drawMore=abc');
    expect(graphBudget()).toBe(400);
    expect(initialDrawCount(1000, 0)).toBe(400);
    expect(tuning('drawMore')).toBe(50);
    setTuning('drawMore', 0);
    expect(tuning('drawMore')).toBe(50);
  });
});

describe('the layouts of the picture', () => {
  afterEach(resetTuning);

  it('allows the bounded layouts only within the node budget, the linear ones always', () => {
    const table = (nodes: number) => LAYOUTS.map((l) => [l.name, layoutAllowed(l.name, nodes)]);
    expect(table(312)).toEqual([['preset', true], ['dagre', true], ['fcose', true], ['cose', true], ['breadthfirst', true], ['circle', true], ['grid', true]]);
    expect(table(313)).toEqual([['preset', true], ['dagre', false], ['fcose', false], ['cose', false], ['breadthfirst', true], ['circle', true], ['grid', true]]);
    expect(layoutAllowed('nothing', 1)).toBe(false);
  });

  it('follows the budget and says why a layout is off', () => {
    setTuning('budget', 300);
    expect(layoutAllowed('fcose', 250)).toBe(true);
    setTuning('budget', 75);
    expect(layoutAllowed('fcose', 100)).toBe(false);
    expect(layoutReason('fcose', 100)).toBe('up to 75 nodes (100 shown)');
    expect(layoutReason('grid', 100)).toBe('');
  });

  it('builds the options of every layout, and the spacing widens the distances', () => {
    LAYOUTS.forEach((l) => expect(layoutOptions(l.name).name).toBe(l.name));
    expect(layoutOptions('dagre', 2).nodeSep).toBe(60);
    expect(layoutOptions('grid', 1.5).spacingFactor).toBe(1.5);
    expect(layoutOptions('fcose', 2).idealEdgeLength).toBe(300);
    expect(layoutOptions('fcose').animate).toBe(false);
  });
});

describe('boxes that hold nodes', () => {
  const nested = [item('box', 0), item('in1', 5, { parent: 'box' }), item('in2', 1, { parent: 'box' }), item('other', 9)];

  it('keeps a box that holds a node that stays, whatever hides or fades the box itself', () => {
    const hide = computeView(nested, [], { ...OFF, search: /in1/, searchMode: 'hide' });
    expect(ids(hide.hidden)).toEqual(['in2', 'other']);
    const dim = computeView(nested, [], { ...OFF, search: /in1/ });
    expect(ids(dim.dim)).toEqual(['in2', 'other']);
    const focus = computeView(nested, [{ source: 'in1', target: 'other' }], { ...OFF, focusDepth: 1, focusId: 'in1' });
    expect(ids(focus.far)).toEqual(['in2']);
  });

  it('hides a box when nothing in it stays', () => {
    const view = computeView(nested, [], { ...OFF, search: /other/, searchMode: 'hide' });
    expect(ids(view.hidden)).toEqual(['box', 'in1', 'in2']);
  });
});
