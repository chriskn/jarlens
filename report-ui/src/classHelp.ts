/** "How to read" texts of the three tools that work on classes: the explanation behind the button in the header of the dialog. */
export const CLASS_DSM_HELP = [
  'A flat list of the classes the class table shows (at most 100, the first rows in the order of the table): no packages, the package is part of the name. A row depends on the column. A cell is the number of dependencies between the two classes, the diagonal the internal coupling of the class. Only dependencies between two classes of the list are drawn, so a short list shows few cells.',
  'Rows are in layer order. A cell above the diagonal points along the layers, a cell below it against them, and classes of one tangle are marked. Click a name to mark its row and column. Wheel to zoom, drag to move, click a cell for its dependencies.'
];

export const CLASS_TREEMAP_HELP = [
  'Every tile is a class, without its package around it. A class name that occurs in two packages shows its package in brackets. The area is the size you choose, the colour the metric you choose. The tiles are the first rows of the class table, in its order, so sort and filter the table first.',
  'The colour steps are fixed by the limit of the metric: half the limit, the limit and twice the limit, so a dark tile means the same in every project. A metric without a limit (violations) is scaled to the data.',
  'Click a class to mark it: it gets a frame and its values show above the chart. Click it again to unmark.'
];

export const CLASS_SCATTER_HELP = [
  'Every point is a class. Its position is the X and Y metric you choose, its size the Size metric, its colour the Colour metric. The Question menu fills all four with a ready-made pair. Changing any menu afterwards makes it a free choice. The points are the first rows of the class table, in its order.',
  'Look first: complexity (WMC) against the most complex method, with the limits 100 and 15. The upper right corner holds the classes that break both. In our research on 17 open-source projects (232 classes judged by a developer who read the source) a class with a God class finding and a complex method finding was a clear concern in 42 to 50 % of the cases and at least a concern in 95 to 100 %. A high WMC alone rarely was. The result is in-sample, there is no untouched hold-out.',
  'Dominant method or flat dispatch: a method of high complexity with many local variables is a tangle. The same complexity with few locals is usually a flat table of cases. The locals are the highest of the class, not of its most complex method.',
  'Risk: complexity against the number of classes that depend on the class (Ca), the idea behind the Complex and widely used list of the summary.',
  'God class (Lanza and Marinescu 2006): a class that uses much foreign data (ATFD above 5), is complex and has little cohesion (low TCC, drawn red). This is the rule of the book. Our research did not test it. The dashed line at WMC is the limit of JarLens (100), the book uses 47.',
  'Counts are skewed and start on a log scale. Ratios and averages are linear. A class with a value of 0 cannot be drawn on a log axis, and a class whose X or Y is undefined (TCC without instance fields, for example) is left out. The line above the chart counts both. A colour that is undefined is grey. "Logic classes only" leaves out data classes, records, enums and the like, whose WMC and LCOM4 come from plain accessor methods.',
  'Coupling and cohesion (CBO, LCOM4) did not separate the classes a developer worried about from the others in our research, and coupling grows with the size of a JAR, so read them for one JAR, not across JARs.'
];
