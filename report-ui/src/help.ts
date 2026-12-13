/** One block of a "How to read" text: a heading and at most three sentences. */
export interface HelpBlock { heading: string; text: string }

/** The block that every page with a table has. */
export const SORT_HELP: HelpBlock = {
  heading: 'Sorting a table',
  text: 'Click a column header to sort a table. Shift+click or Ctrl+click adds a column to the sort.'
};
