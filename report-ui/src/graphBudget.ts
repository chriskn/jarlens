/**
 * The tuning values of the graph page, in one place. Each can be changed without a rebuild: the URL parameter of the
 * same name (`?budget=400`, for a test run or a link), the value kept for the session (the field in the panel), or
 * the default below. Nothing else holds one of these numbers.
 */
export interface Tuning {
  /** Visible nodes per picture. */
  budget: number;
  /** How many more classes "Draw more" adds. */
  drawMore: number;
  /** Above this many visible nodes nothing is animated. */
  animationLimit: number;
  /** A node with more edges than this is not highlighted on hover. */
  hoverEdgeLimit: number;
}

export const DEFAULTS: Tuning = { budget: 312, drawMore: 50, animationLimit: 100, hoverEdgeLimit: 150 };

const STORE = 'jarlens.graph.';
const memory: Partial<Tuning> = {};

const positive = (value: unknown): number | undefined => {
  const n = Number(value);
  return Number.isFinite(n) && n >= 1 ? Math.floor(n) : undefined;
};

function stored(name: keyof Tuning): number | undefined {
  try {
    return positive(window.sessionStorage.getItem(STORE + name));
  } catch {
    return undefined;
  }
}

function fromUrl(name: keyof Tuning): number | undefined {
  try {
    return positive(new URLSearchParams(window.location.search).get(name));
  } catch {
    return undefined;
  }
}

/** The value in force: the URL parameter, then the one set in this session, then the default. */
export const tuning = <K extends keyof Tuning>(name: K): number =>
  fromUrl(name) ?? memory[name] ?? stored(name) ?? DEFAULTS[name];

/** Sets a value for this session (kept in the session storage where the browser allows it). */
export function setTuning(name: keyof Tuning, value: number): void {
  const n = positive(value);
  if (n === undefined) return;
  memory[name] = n;
  try {
    window.sessionStorage.setItem(STORE + name, String(n));
  } catch {
    // the value stays in memory for this page
  }
}

/** Forgets the values set in this session (the tests use it). */
export function resetTuning(): void {
  (Object.keys(memory) as (keyof Tuning)[]).forEach((k) => delete memory[k]);
  try {
    Object.keys(DEFAULTS).forEach((k) => window.sessionStorage.removeItem(STORE + k));
  } catch {
    // nothing to forget
  }
}

/** The node budget: how many nodes one picture shows. */
export const graphBudget = (): number => tuning('budget');
