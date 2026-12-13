// The columns each table of the Metrics page starts with, in this order; every other column is in the Columns menu.
const FINDINGS = ['violations', 'violationsCritical', 'violationsHigh'];

export const DEFAULT_COLUMNS = {
  packages: ['package', 'totalInstructions', 'classes', 'publicClasses', 'dataClassShare', ...FINDINGS, 'avgWmc', 'maxWmc', 'internalCoupling', 'ca', 'ce', 'coupling', 'relationalCohesion', 'abstractness', 'distance', 'cycles'],
  classes: ['class', 'visibility', 'kind', 'frameworkInstantiated', ...FINDINGS, 'methodCount', 'avgParams', 'maxParams', 'avgMethodCc', 'maxMethodCc', 'internalCoupling', 'ca', 'ce', 'cbo', 'atfd', 'atfdClasses', 'cycles'],
  methods: ['method', 'class', 'visibility', 'kind', 'parameters', 'instructions', ...FINDINGS, 'cyclomaticComplexity', 'maxStack', 'maxLocals', 'fanIn', 'fanOut', 'instability', 'atfd', 'isGenerated']
};

/** The default columns first, in their order, then the rest; the rest starts hidden. */
export const arranged = (keys: string[], defaults: string[]) => {
  const first = defaults.filter((k) => keys.includes(k));
  const rest = keys.filter((k) => !first.includes(k));
  return { keys: [...first, ...rest], hide: rest };
};
