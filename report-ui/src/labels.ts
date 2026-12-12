/**
 * Plain words for the metric keys of the data files; the key itself stays in the tooltip of a column header. A key
 * without an entry is split at its capitals ("maxMethodCc" -> "Max method cc").
 */
const LABELS: Record<string, string> = {
  ca: 'Depended on by', afferentCoupling: 'Depended on by',
  ce: 'Depends on', efferentCoupling: 'Depends on',
  cbo: 'Coupling (CBO)', coupling: 'Coupling (Ca + Ce)',
  wmc: 'Complexity (WMC)', avgWmc: 'Average complexity (WMC)', maxWmc: 'Highest class complexity (WMC)',
  cc: 'Cyclomatic complexity', cyclomaticComplexity: 'Cyclomatic complexity', maxMethodCc: 'Most complex method (CC)',
  lcom4: 'Lack of cohesion (LCOM4)', avgLcom4: 'Average lack of cohesion (LCOM4)',
  instability: 'Instability', abstractness: 'Abstractness', distance: 'Distance from the main sequence',
  instructions: 'Instructions', totalInstructions: 'Instructions', avgInstructions: 'Average instructions', maxInstructions: 'Most instructions',
  methodCount: 'Methods', classes: 'Classes', cycles: 'Cycles', cohesion: 'Package cohesion',
  dataClassShare: 'Share of data classes', priority: 'Priority', inTangle: 'In a tangle',
  topMethod: 'Method', reasons: 'Reason', impact: 'Impact', topMethodCc: 'Method CC', topMethodLine: 'Method line'
};

export function labelOf(key: string): string {
  const known = LABELS[key];
  if (known) {
    return known;
  }
  const words = key.replace(/([a-z0-9])([A-Z])/g, '$1 $2').toLowerCase();
  return words.charAt(0).toUpperCase() + words.slice(1);
}
