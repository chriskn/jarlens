import type { HelpBlock } from './help';

/** "How to read the treemap": the explanation behind the button in the header of the dialog. */
export const TREEMAP_HELP: HelpBlock[] = [
  {
    heading: 'What it shows',
    text: 'Every tile is a class, or a package when the level is Packages. Its area is the size you choose, its colour the metric you choose. Classes sit inside the tile of their package.'
  },
  {
    heading: 'Colours',
    text: 'The colour steps are fixed by the limit of the metric: half the limit, the limit and twice the limit. A dark tile means the same in every project. A metric without a limit (Violations) is scaled to the data.'
  },
  {
    heading: 'What you can do',
    text: 'Click a tile to mark it. It gets a frame and its values show above the chart, a second click unmarks it. The tiles are those of the packages the table shows, so a filter there narrows the treemap and makes the tiles bigger.'
  }
];
