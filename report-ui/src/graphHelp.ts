import { DEFAULTS } from './graphBudget';
import { SORT_HELP, type HelpBlock } from './help';

/** "How to read the graph": the explanation behind the button in the header of the page. */
export const GRAPH_HELP: HelpBlock[] = [
  {
    heading: 'What it shows',
    text: 'The graph shows the dependencies of the code one level at a time. A node is a package or a class, and a level shows the packages and the own classes of one package side by side. The arrows are dependencies (inheritance, composition, dependency and annotation), and a link to a package, a class or a tangle on another page opens the graph at that place.'
  },
  {
    heading: 'Arrows',
    text: 'The number on an arrow between packages is how many class dependencies run from one package to the other, counting everything below them. A violet arrow is part of a tangle, and a violet frame means the package has a tangle inside. A dependency between two shown classes connects the classes, otherwise it ends at the package, and what the classes of an unfolded package do not account for stays on the package.'
  },
  {
    heading: 'Unfold and zoom',
    text: 'A package with a plus in its corner unfolds in place: its packages and classes appear inside it, and the packages around it move aside. The minus folds it again, and Unfold all and Fold all do it for every package. To see one package alone, double-click it to zoom in (or select it and use Zoom in), and the path at the top goes back out.'
  },
  {
    heading: 'Node budget',
    text: `The node budget (${DEFAULTS.budget} by default, a field in the controls) is how many nodes, packages and classes together, one picture shows. A package that would go over it does not unfold and says so, and Unfold all unfolds what fits and says how many did not. A level draws its packages first and then as many of its own classes as the budget leaves, most important first (tangles, then violations, then coupling), and Draw more adds the classes listed below the picture.`
  },
  {
    heading: 'Search and filters',
    text: 'Search takes a regular expression, or capitals for a camel-case name (HRW finds HtmlReportWriter), in packages, classes or both, and it fades or hides what does not match, or with Focus keeps the matches and what lies within the focus depth of them. While the cursor is in the field it lists every match in the JAR, even in a package that is not drawn, and a click on one shows it. The slider keeps the most coupled nodes (Ca + Ce), Focus depth the nodes within one to three dependencies of the selected one, Hide isolated and Hide internal package dependencies drop nodes and arrows, and the two Highlight switches mark tangles and the 5 most coupled.'
  },
  {
    heading: 'Layout',
    text: 'Nodes stand where the analysis put them. Apply layout draws them again in the browser with Dagre, fCoSE, CoSE, Breadthfirst, Circle or Grid. The first three cost much time on big pictures and are off above the node budget.'
  },
  SORT_HELP
];
