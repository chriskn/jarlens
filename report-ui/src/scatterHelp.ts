import type { HelpBlock } from './help';

/** "How to read the scatter plot": the explanation behind the button in the header of the dialog. */
export const SCATTER_HELP: HelpBlock[] = [
  {
    heading: 'What it shows',
    text: 'Every point is a package. Its position is the X and Y metric you choose, its size the Size metric, its colour the Colour metric. The Question menu fills all four with a ready-made pair, and changing any menu afterwards makes it a free choice.'
  },
  {
    heading: 'Log scale',
    text: 'Counts are skewed: a few packages have most of the instructions or dependencies. They start on a log scale, where each step is ten times the one before, so the small packages do not sit in a corner, while ratios from 0 to 1 and averages are linear and either axis can be switched with Log scale. A package with a value of 0 cannot be drawn on a log axis, and the line above the chart says how many are left out.'
  },
  {
    heading: 'Limits and zones',
    text: 'Dashed lines are the limits of the thresholds, and the shaded area is beyond both. For Instability against Abstractness the diagonal is the main sequence, and the two corners are the Zone of Pain (stable and concrete) and the Zone of Uselessness (unstable and abstract). The colour steps are fixed by the limit of the Colour metric, so a dark point means the same in every project.'
  },
  {
    heading: 'Trend line',
    text: 'The trend line is the straight line that fits the points best (least squares). R² says how much of the spread of Y it explains: near 1 the two metrics move together, near 0 they do not. It needs two linear axes, because a straight line on a log scale means something else.'
  },
  {
    heading: 'What you can do',
    text: 'Click a point to mark it. It gets a frame and its values show above the chart, a second click unmarks it. The points are the packages the table shows, so a filter there narrows the plot.'
  }
];
