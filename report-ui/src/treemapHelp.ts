/** "How to read the treemap": the explanation behind the button in the header of the dialog. */
export const TREEMAP_HELP = [
  'Every tile is a class (or a package, when the level is Packages); its area is the size you choose, its colour the metric you choose. Classes sit inside the tile of their package.',
  'The colour steps are fixed by the limit of the metric: half the limit, the limit and twice the limit, so a dark tile means the same in every project. A metric without a limit (violations) is scaled to the data.',
  'Click a class (or a package on the Packages level) to mark it: it gets a frame and its values show above the chart; click it again to unmark. The tiles are those of the packages the table shows, so a filter there narrows the treemap and makes the tiles bigger.'
];
