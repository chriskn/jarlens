import type { Row } from './data/loader';
import type { MatrixCell } from './dsmTree';

/**
 * What a cell means. A row depends on the column. With the rows in layer order a dependency points to a later row
 * (above the diagonal, forward); below the diagonal it runs against the layering, unless both rows are in one tangle.
 */
export type CellKind = 'diagonal' | 'tangle' | 'forward' | 'backward';

export function cellKind(row: number, col: number, cyclic: boolean): CellKind {
  if (row === col) return 'diagonal';
  if (cyclic) return 'tangle';
  return col > row ? 'forward' : 'backward';
}

/**
 * The opacity of a cell by its count: the strongest cell is solid, the weakest stays visible. The scale is
 * logarithmic, because a few cells with hundreds of dependencies would otherwise wash out all the others.
 */
export function strength(count: number, max: number): number {
  return 0.5 + 0.5 * Math.min(1, Math.log1p(count) / Math.log1p(Math.max(max, 1)));
}

export type Rgb = [number, number, number];

/** `#rgb`, `#rrggbb` or `rgb(r, g, b)` as numbers; undefined for anything else (a `var()`, an empty custom property). */
export function parseColor(value: string): Rgb | undefined {
  const hex = /^#([0-9a-f]{3}|[0-9a-f]{6})$/i.exec(value.trim());
  if (hex) {
    const h = hex[1].length === 3 ? [...hex[1]].map((c) => c + c).join('') : hex[1];
    return [0, 2, 4].map((i) => parseInt(h.slice(i, i + 2), 16)) as Rgb;
  }
  const rgb = /^rgba?\(\s*(\d+)[\s,]+(\d+)[\s,]+(\d+)/i.exec(value.trim());
  return rgb ? [Number(rgb[1]), Number(rgb[2]), Number(rgb[3])] : undefined;
}

/** The color of [fg] drawn with [alpha] over [bg]. */
export const blend = (fg: Rgb, bg: Rgb, alpha: number): Rgb => fg.map((c, i) => Math.round(c * alpha + bg[i] * (1 - alpha))) as Rgb;

const luminance = ([r, g, b]: Rgb): number => {
  const lin = (c: number) => { const s = c / 255; return s <= 0.03928 ? s / 12.92 : ((s + 0.055) / 1.055) ** 2.4; };
  return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b);
};

/** The WCAG contrast ratio of two colors, 1 to 21. */
export function contrast(a: Rgb, b: Rgb): number {
  const [hi, lo] = [luminance(a), luminance(b)].sort((x, y) => y - x);
  return (hi + 0.05) / (lo + 0.05);
}

/** Of two text colors, the one with the better contrast on [background]. */
export function textOn(background: Rgb, light: string, dark: string): string {
  const l = parseColor(light);
  const d = parseColor(dark);
  if (!l || !d) return dark;
  return contrast(l, background) >= contrast(d, background) ? light : dark;
}

/** The diagonal: the internal coupling of a package (`internal`) or of a class (`internalCoupling`), by name. */
export function internalOf(packages: Row[], classes: Row[]): Map<string, number> {
  const map = new Map<string, number>();
  for (const p of packages) if (typeof p.internalCoupling === 'number') map.set(String(p.package), p.internalCoupling);
  for (const c of classes) if (typeof c.internalCoupling === 'number') map.set(String(c.class), c.internalCoupling);
  return map;
}

/** The cells by `row * n + col`, for the lookup under the mouse. */
export function cellsByPair(cells: MatrixCell[], n: number): Map<number, MatrixCell> {
  return new Map(cells.map((c) => [c.row * n + c.col, c]));
}
