import type { HelpBlock } from './help';

/** "How to read the DSM": the explanation behind the button in the header of the dialog. */
export const DSM_HELP: HelpBlock[] = [
  {
    heading: 'What it shows',
    text: 'A row depends on the column. A cell is the number of class dependencies between the two, the diagonal the internal coupling of the row.'
  },
  {
    heading: 'Order and colours',
    text: 'Rows are in layer order: a cell above the diagonal points along the layers, a cell below it against them, and rows of one tangle are marked.'
  },
  {
    heading: 'What you can do',
    text: 'Click a + in the outline to unfold a package into its sub-packages and classes. Click a name to mark its rows and columns. Wheel to zoom, drag to move, click a cell for its dependencies, double-click it to unfold its row and column.'
  }
];
