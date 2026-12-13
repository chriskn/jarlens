export type Page = 'index' | 'violations' | 'hotspots' | 'scoring' | 'metrics' | 'tangles' | 'graph' | 'legend';

export interface LinkParams {
  pkg?: string;
  class?: string;
  /** A method name; with a class it narrows the violations to that method. */
  method?: string;
  /** The id of a tangle. */
  tangle?: string;
  focus?: string;
  /** Violation type, such as GOD_CLASS. */
  type?: string;
  severity?: string;
}

const KEYS = ['pkg', 'class', 'method', 'tangle', 'focus', 'type', 'severity'] as const;

/** The one place that builds a link to a page: `violations.html?pkg=a.b&class=a.b.C`. */
export function link(page: Page, params: LinkParams = {}): string {
  const query = new URLSearchParams();
  for (const key of KEYS) {
    const value = params[key];
    if (value) {
      query.set(key, value);
    }
  }
  const text = query.toString();
  return text ? `${page}.html?${text}` : `${page}.html`;
}

export function parseParams(search: string): LinkParams {
  const query = new URLSearchParams(search);
  const params: LinkParams = {};
  for (const key of KEYS) {
    const value = query.get(key);
    if (value) {
      params[key] = value;
    }
  }
  // an old link says cycle where the id of a tangle is meant
  const old = query.get('cycle');
  if (old && !params.tangle) {
    params.tangle = old;
  }
  return params;
}
