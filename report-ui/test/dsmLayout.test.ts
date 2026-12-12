import { describe, expect, it } from 'vitest';
import { cellRect, clampPan, fitView, gutterOf, hitTest, revealIndex, visibleRange, zoomAt, zoomLimits, type Size } from '../src/dsmLayout';

const CELL = 20;
const canvas: Size = { width: 400, height: 300 };

describe('fitView', () => {
  it('fits the matrix into the smaller side of the canvas and starts in the top left, next to its labels', () => {
    const view = fitView(30, canvas, CELL); // 600 px of matrix, 300 px of height
    expect(view.zoom).toBeCloseTo(0.5);
    expect(view.panY).toBe(0);
  });

  it('does not centre a matrix that is narrower than the canvas: the labels stay at its edge', () => {
    expect(fitView(30, canvas, CELL).panX).toBe(0);
  });

  it('does not blow a small matrix up beyond the zoom cap', () => {
    expect(fitView(2, canvas, CELL).zoom).toBeLessThanOrEqual(zoomLimits(2, canvas, CELL).max);
    expect(fitView(2, canvas, CELL).zoom).toBeCloseTo(2);
  });

  it('is defined for an empty matrix', () => {
    expect(fitView(0, canvas, CELL)).toEqual({ zoom: 1, panX: 0, panY: 0 });
  });
});

describe('zoomLimits', () => {
  it('cannot zoom out below the fit and zooms in to a readable cell', () => {
    const { min, max } = zoomLimits(30, canvas, CELL);
    expect(min).toBeCloseTo(0.5);
    expect(max).toBeGreaterThanOrEqual(4);
  });

  it('keeps max above min for a huge matrix', () => {
    const { min, max } = zoomLimits(5000, canvas, CELL);
    expect(max).toBeGreaterThan(min);
  });
});

describe('visibleRange', () => {
  it('lists only the cells that touch the canvas', () => {
    const view = { zoom: 1, panX: 0, panY: 0 };
    expect(visibleRange(view, canvas, 100, CELL)).toEqual({ row0: 0, row1: 15, col0: 0, col1: 20 });
  });

  it('follows the pan and never leaves the matrix', () => {
    const view = { zoom: 1, panX: -100, panY: -60 };
    expect(visibleRange(view, canvas, 100, CELL)).toEqual({ row0: 3, row1: 18, col0: 5, col1: 25 });
    expect(visibleRange({ zoom: 1, panX: 0, panY: 0 }, canvas, 5, CELL)).toEqual({ row0: 0, row1: 5, col0: 0, col1: 5 });
  });

  it('is empty when the matrix is panned out of sight', () => {
    const range = visibleRange({ zoom: 1, panX: -5000, panY: 0 }, canvas, 10, CELL);
    expect(range.col1).toBeLessThanOrEqual(range.col0);
  });
});

describe('cellRect and hitTest', () => {
  const view = { zoom: 2, panX: 10, panY: 20 };

  it('are inverse to each other for every cell', () => {
    for (let row = 0; row < 6; row++) {
      for (let col = 0; col < 6; col++) {
        const r = cellRect(view, row, col, CELL);
        expect(hitTest(view, r.x + r.width / 2, r.y + r.height / 2, 6, CELL)).toEqual({ row, col });
      }
    }
  });

  it('finds no cell outside the matrix', () => {
    expect(hitTest(view, 5, 5, 6, CELL)).toBeUndefined();
    expect(hitTest(view, 10 + 6 * CELL * 2 + 1, 30, 6, CELL)).toBeUndefined();
  });

  it('puts the cell edge into the next cell', () => {
    expect(hitTest(view, 10 + CELL * 2, 20, 6, CELL)).toEqual({ row: 0, col: 1 });
  });
});

describe('zoomAt', () => {
  const limits = zoomLimits(100, canvas, CELL);

  it('keeps the point under the cursor where it is', () => {
    const view = { zoom: 1, panX: -50, panY: -30 };
    const cursor = { x: 200, y: 120 };
    const before = hitTest(view, cursor.x, cursor.y, 100, CELL);
    const next = zoomAt(view, 2, cursor.x, cursor.y, limits);
    expect(next.zoom).toBe(2);
    expect(hitTest(next, cursor.x, cursor.y, 100, CELL)).toEqual(before);
    expect((cursor.x - next.panX) / next.zoom).toBeCloseTo((cursor.x - view.panX) / view.zoom);
  });

  it('stops at the zoom limits', () => {
    expect(zoomAt({ zoom: limits.max, panX: 0, panY: 0 }, 2, 0, 0, limits).zoom).toBe(limits.max);
    expect(zoomAt({ zoom: limits.min, panX: 0, panY: 0 }, 0.5, 0, 0, limits).zoom).toBe(limits.min);
  });
});

describe('clampPan', () => {
  it('keeps a zoomed-in matrix over the canvas', () => {
    const view = clampPan({ zoom: 2, panX: 500, panY: 500 }, 30, canvas, CELL);
    expect(view.panX).toBe(0);
    expect(view.panY).toBe(0);
    const far = clampPan({ zoom: 2, panX: -5000, panY: -5000 }, 30, canvas, CELL);
    expect(far.panX).toBe(400 - 30 * CELL * 2);
    expect(far.panY).toBe(300 - 30 * CELL * 2);
  });

  it('holds a matrix that is smaller than the canvas in the top left', () => {
    const view = clampPan({ zoom: 1, panX: 300, panY: 200 }, 5, canvas, CELL);
    expect(view.panX).toBe(0);
    expect(view.panY).toBe(0);
  });
});

describe('revealIndex', () => {
  it('leaves the view alone when the row and the column are in sight', () => {
    const view = { zoom: 1, panX: 0, panY: 0 };
    expect(revealIndex(view, 5, canvas, 100, CELL)).toEqual(view);
  });

  it('centres a row that is out of sight, on both axes', () => {
    const view = revealIndex({ zoom: 1, panX: 0, panY: 0 }, 60, canvas, 100, CELL);
    expect(hitTest(view, canvas.width / 2, canvas.height / 2, 100, CELL)).toEqual({ row: 60, col: 60 });
  });

  it('stays inside the matrix for the last row', () => {
    const view = revealIndex({ zoom: 1, panX: 0, panY: 0 }, 99, canvas, 100, CELL);
    expect(view.panY).toBe(canvas.height - 100 * CELL);
    expect(hitTest(view, canvas.width - 1, canvas.height - 1, 100, CELL)).toEqual({ row: 99, col: 99 });
  });
});

describe('gutterOf', () => {
  it('fits the longest label with a margin', () => {
    expect(gutterOf(180, 60, 400, 12)).toBe(192);
  });

  it('keeps a minimum for short labels and a cap for long ones', () => {
    expect(gutterOf(10, 60, 400, 12)).toBe(60);
    expect(gutterOf(900, 60, 400, 12)).toBe(400);
  });

  it('rounds up to whole pixels', () => {
    expect(gutterOf(100.2, 60, 400, 12)).toBe(113);
  });
});
