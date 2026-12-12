// The mark of the Hotspots page: one place the reader pointed at, as on the Treemap and the DSM. A mark narrows the levels
// below it and frames the places above it; the lists above stay whole. The rules are pure so a test can run them over every
// sequence of clicks.
import { packageOfClass } from './hotspotMap';

/** A package (exactly) or a subsystem (the package and everything below it). */
export interface Scope { kind: 'package' | 'subsystem'; name: string }
export interface Mark { scope?: Scope; cls?: string }

export const NO_MARK: Mark = {};
export type Level = 'Packages' | 'Classes' | 'Methods';

/** True when [pkg] lies in the scope; no scope holds everything. */
export function inScope(scope: Scope | undefined, pkg: string): boolean {
  if (!scope) return true;
  return scope.kind === 'package' ? pkg === scope.name : pkg === scope.name || pkg.startsWith(`${scope.name}.`);
}

const sameScope = (a: Scope | undefined, b: Scope) => a?.kind === b.kind && a.name === b.name;
/** A marked class stays marked while it lies in the new scope. */
const keepClass = (mark: Mark, scope: Scope | undefined) => (mark.cls && inScope(scope, packageOfClass(mark.cls)) ? mark.cls : undefined);

/** Marks a package or subsystem; the same click again removes the mark. */
export function toggleScope(mark: Mark, scope: Scope): Mark {
  if (sameScope(mark.scope, scope)) return { cls: mark.cls };
  return { scope, cls: keepClass(mark, scope) };
}

/** Marks a class; the same click again removes it. A class outside the scope drops the scope. */
export function toggleClass(mark: Mark, cls: string): Mark {
  if (mark.cls === cls) return { scope: mark.scope };
  return { scope: inScope(mark.scope, packageOfClass(cls)) ? mark.scope : undefined, cls };
}

export const clearMark = (): Mark => NO_MARK;

/** The package a list should frame: the marked package, or the package of the marked class. */
export function framedPackage(mark: Mark): string | undefined {
  if (mark.scope?.kind === 'package') return mark.scope.name;
  return mark.cls ? packageOfClass(mark.cls) : undefined;
}

/**
 * The rows a level shows under a mark. [packageOf] gives the package of a row.
 * Packages are narrowed by a subsystem only (a package mark frames its row); classes and methods by any scope.
 */
export function scopeRows<T>(level: Level, rows: T[], mark: Mark, packageOf: (row: T) => string): T[] {
  const { scope } = mark;
  if (!scope || (level === 'Packages' && scope.kind === 'package')) return rows;
  return rows.filter((row) => inScope(scope, packageOf(row)));
}

/** A list as the page holds it: its key, its level and its rows. */
export interface MarkList<K> { key: K; level: Level; rows: Record<string, unknown>[] }

/**
 * The lists that hold the marked place, so the page can open them: a marked class is a row of a class or method list,
 * its package a row of a package list, and a marked package or subsystem holds every row inside it.
 * Nothing marked holds nothing.
 */
export function listsHolding<K>(mark: Mark, lists: MarkList<K>[]): K[] {
  const framed = framedPackage(mark);
  const holds = (level: Level, row: Record<string, unknown>): boolean => {
    if (level === 'Packages') {
      const pkg = String(row.package);
      return (framed !== undefined && pkg === framed) || (mark.scope?.kind === 'subsystem' && inScope(mark.scope, pkg));
    }
    if (mark.cls) return row.class === mark.cls;
    return mark.scope !== undefined && inScope(mark.scope, packageOfClass(String(row.class)));
  };
  return lists.filter((l) => l.rows.some((r) => holds(l.level, r))).map((l) => l.key);
}
