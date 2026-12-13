import type { HelpBlock } from './help';

/** "How to read the hotspots": the explanation behind the button in the header of the page. `limit` renders a threshold id as its rule. */
export function hotspotsHelp(limit: (id: string) => string, top: number | string): HelpBlock[] {
  return [
    {
      heading: 'What this page shows',
      text: 'Hotspots are the packages, classes and methods to read first. Each list answers one question and ranks within this JAR, so the top of a list is the most extreme place for that question and not a broken one. A hotspot is a pointer, not a verdict.'
    },
    {
      heading: 'Mark a place',
      text: 'The page reads from the package down to the method, and a click on a bar, on a row of the matrix or on a row of a table marks that place. Marking a package or a subsystem narrows the lists of classes and methods to its places, and marking a class shows its package in the package lists and the class in the class lists. The lists above a mark stay whole, the list that holds the marked place unfolds and the others fold, Ctrl+click on the marked row removes the mark, and a click on a title line folds or unfolds one list.'
    },
    {
      heading: 'Subsystems and violations',
      text: 'A subsystem is a group of packages that share their name up to a depth below the root package, chosen so that the JAR falls into at least five parts, and the bars count the hotspots of all lists per subsystem. A violation is one value over its limit and has a severity, while a hotspot list ranks by a value or a combination of values and has no limit. Many hotspots also have violations, and the Violations column shows how many.'
    },
    {
      heading: 'Impact',
      text: 'Impact = WMC × (1 + Ca), where Ca is the number of classes that use the class. The more classes use a complex class, the further a change reaches. Complex and widely used takes the WMC of the class, Dominant method the complexity of its most complex method.'
    },
    {
      heading: 'The three lists of classes',
      text: `Complex and widely used means the class is complex and many classes use it, Dominant method means one method does most of the work (cyclomatic complexity ${limit('reviewCandidates.maxMethodCc')}, passes the flat switch filter, ordered by impact), and Broad classes means the class does too much (WMC ${limit('reviewCandidates.wmc')} and ${limit('reviewCandidates.methodCount')} methods, ordered by WMC). A class can be in several lists, the matrices show one dot per list, and the columns Hotspot Count and Hotspot Lists of the class table name them. Classes whose God class violation is suppressed are skipped in Dominant method and Broad classes.`
    },
    {
      heading: 'Flat switch filter and length',
      text: `The most complex method of a class in Dominant method has a cyclomatic complexity ${limit('reviewCandidates.topMethodCc')} and ${limit('reviewCandidates.topMethodMaxLocals')} local variable slots. A long, flat switch has a high complexity but few local variables, so it fails the filter, its class is left out, and the counts show it as dropped as a flat switch. Every list shows the first ${top} entries of what the analysis kept (the number is set when the report is made), and the text under each list gives its order and filter.`
    }
  ];
}
