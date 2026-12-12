/**
 * The geometry of the DSM canvas, free of Vue and DOM so it can be tested. The matrix is n x n cells of [cell] pixels
 * at zoom 1; a point of the canvas is `world * zoom + pan`. Row 0 is at the top, column 0 at the left.
 */
export interface Size { width: number; height: number }
export interface View { zoom: number; panX: number; panY: number }
export interface Limits { min: number; max: number }
export interface CellPos { row: number; col: number }
export interface Rect { x: number; y: number; width: number; height: number }
export interface Range { row0: number; row1: number; col0: number; col1: number }

/** A small matrix is not blown up beyond this when it opens. */
const FIT_CAP = 2;
const MAX_ZOOM = 8;

function fitZoom(n: number, canvas: Size, cell: number): number {
  return Math.min(canvas.width, canvas.height) / (n * cell);
}

export function zoomLimits(n: number, canvas: Size, cell: number): Limits {
  if (n <= 0) return { min: 1, max: MAX_ZOOM };
  const min = Math.min(fitZoom(n, canvas, cell), FIT_CAP);
  return { min, max: Math.max(MAX_ZOOM, min * 4) };
}

/** The view the matrix opens with: all of it in the window, in the top left. */
export function fitView(n: number, canvas: Size, cell: number): View {
  if (n <= 0) return { zoom: 1, panX: 0, panY: 0 };
  const zoom = zoomLimits(n, canvas, cell).min;
  return clampPan({ zoom, panX: 0, panY: 0 }, n, canvas, cell);
}

/** The width (or height) of the label margin: the longest label plus [pad], between [min] and [max]. */
export const gutterOf = (longest: number, min: number, max: number, pad: number): number => Math.max(min, Math.min(max, Math.ceil(longest) + pad));

/** The cells that touch the canvas, as half-open ranges; empty when the matrix is out of sight. */
export function visibleRange(view: View, canvas: Size, n: number, cell: number): Range {
  const size = cell * view.zoom;
  const clamp = (v: number) => Math.max(0, Math.min(n, v));
  return {
    row0: clamp(Math.floor(-view.panY / size)),
    row1: clamp(Math.ceil((canvas.height - view.panY) / size)),
    col0: clamp(Math.floor(-view.panX / size)),
    col1: clamp(Math.ceil((canvas.width - view.panX) / size))
  };
}

export function cellRect(view: View, row: number, col: number, cell: number): Rect {
  const size = cell * view.zoom;
  return { x: view.panX + col * size, y: view.panY + row * size, width: size, height: size };
}

export function hitTest(view: View, x: number, y: number, n: number, cell: number): CellPos | undefined {
  const size = cell * view.zoom;
  const col = Math.floor((x - view.panX) / size);
  const row = Math.floor((y - view.panY) / size);
  return row >= 0 && col >= 0 && row < n && col < n ? { row, col } : undefined;
}

/** Zoom by [factor] around the canvas point (x, y), which stays where it is. */
export function zoomAt(view: View, factor: number, x: number, y: number, limits: Limits): View {
  const zoom = Math.max(limits.min, Math.min(limits.max, view.zoom * factor));
  const ratio = zoom / view.zoom;
  return { zoom, panX: x - (x - view.panX) * ratio, panY: y - (y - view.panY) * ratio };
}

/** Bring row and column [index] into sight: unchanged when both are visible, otherwise centred on both axes. */
export function revealIndex(view: View, index: number, canvas: Size, n: number, cell: number): View {
  const range = visibleRange(view, canvas, n, cell);
  const seen = (lo: number, hi: number) => index >= lo && index < hi;
  if (seen(range.row0, range.row1) && seen(range.col0, range.col1)) return view;
  const middle = (index + 0.5) * cell * view.zoom;
  return clampPan({ ...view, panX: canvas.width / 2 - middle, panY: canvas.height / 2 - middle }, n, canvas, cell);
}

/** Keep the matrix over the canvas; a matrix smaller than the canvas on one axis stays in the top left. */
export function clampPan(view: View, n: number, canvas: Size, cell: number): View {
  const axis = (pan: number, available: number) => {
    const content = n * cell * view.zoom;
    if (content <= available) return 0; // not centred: the row and column labels stand at the edge of the matrix
    return Math.max(available - content, Math.min(0, pan));
  };
  return { zoom: view.zoom, panX: axis(view.panX, canvas.width), panY: axis(view.panY, canvas.height) };
}
