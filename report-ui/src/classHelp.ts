import type { HelpBlock } from './help';

/** "How to read" texts of the three tools that work on classes: the explanation behind the button in the header of the dialog. */
export const CLASS_DSM_HELP: HelpBlock[] = [
  {
    heading: 'What it shows',
    text: 'A flat list of the classes the class table shows (at most 100, the first rows in the order of the table). A row depends on the column. A cell is the number of dependencies between the two classes, the diagonal the internal coupling of the class.'
  },
  {
    heading: 'Which dependencies',
    text: 'Only dependencies between two classes of the list are drawn, so a short list shows few cells. Rows are in layer order: a cell above the diagonal points along the layers, a cell below it against them, and classes of one tangle are marked.'
  },
  {
    heading: 'What you can do',
    text: 'Click a name to mark its row and column. Wheel to zoom, drag to move, click a cell for its dependencies.'
  }
];

export const CLASS_TREEMAP_HELP: HelpBlock[] = [
  {
    heading: 'What it shows',
    text: 'Every tile is a class, without its package around it. A class name that occurs in two packages shows its package in brackets. The area is the size you choose, the colour the metric you choose.'
  },
  {
    heading: 'Which classes',
    text: 'The tiles are the first rows of the class table, in its order, so sort and filter the table first.'
  },
  {
    heading: 'Colours',
    text: 'The colour steps are fixed by the limit of the metric: half the limit, the limit and twice the limit. A dark tile means the same in every project. A metric without a limit (Violations) is scaled to the data.'
  },
  {
    heading: 'What you can do',
    text: 'Click a class to mark it. It gets a frame and its values show above the chart, a second click unmarks it.'
  }
];

export const CLASS_SCATTER_HELP: HelpBlock[] = [
  {
    heading: 'What it shows',
    text: 'Every point is a class. Its position is the X and Y metric you choose, its size the Size metric, its colour the Colour metric. The points are the first rows of the class table, in its order.'
  },
  {
    heading: 'Questions',
    text: 'The Question menu fills all four metrics with a ready-made pair, and changing any menu afterwards makes it a free choice. Look first plots the complexity (WMC) against the most complex method, and the upper right corner holds the classes that break both limits. Dominant method or flat dispatch plots the most complex method against the local variables: high complexity with many locals is a tangled method, with few locals it is usually a flat table of cases.'
  },
  {
    heading: 'Risk and God class',
    text: 'Risk plots the complexity against the number of classes that depend on the class (Ca), the idea behind the Complex and widely used list of the summary. God class (Lanza and Marinescu 2006) plots the foreign data (ATFD) against the complexity, with little cohesion (low TCC) drawn red. It is the rule of the book, and its limit differs from the limit of JarLens.'
  },
  {
    heading: 'Log scale and undefined values',
    text: 'Counts are skewed and start on a log scale, ratios and averages are linear. A class with a value of 0 cannot be drawn on a log axis, and a class whose X or Y is not defined (TCC without instance fields, for example) is left out. The line above the chart counts both, and a colour that is not defined is grey.'
  },
  {
    heading: 'Logic classes only',
    text: 'This option leaves out data classes, records, enums and the like, whose WMC and LCOM4 come from plain accessor methods.'
  },
  {
    heading: 'Reading coupling and cohesion',
    text: 'Coupling grows with the size of a JAR, so read CBO for one JAR and not across JARs. The same holds for LCOM4.'
  }
];
