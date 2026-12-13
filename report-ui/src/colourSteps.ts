// The steps of the colour of a metric as the legend writes them: what they say and which one holds for a value.

/** A step of the colour of a metric as the legend writes it: `op` is gt, gte, lt, lte, eq, between or else. */
export interface ColorStep { op: string; value?: number; from?: number; to?: number; color: string }

const COLOUR_WORD: Record<string, string> = { MEDIUM: 'Medium', HIGH: 'High' };

/** The comparison of a step as people read it: `> 100`, `≥ 20`, `1.5 to 4`. */
function stepText(s: ColorStep): string {
  switch (s.op) {
    case 'gt': return `> ${s.value}`;
    case 'gte': return `≥ ${s.value}`;
    case 'lt': return `< ${s.value}`;
    case 'lte': return `≤ ${s.value}`;
    case 'eq': return `= ${s.value}`;
    case 'between': return `${s.from} to ${s.to}`;
    default: return '';
  }
}

/** What the colour of a value means, from the steps of the legend: `Medium > 50, High > 100`. Empty if there is none. */
export function colourLimits(steps: ColorStep[] | undefined): string {
  const parts = (steps ?? [])
    .filter((s) => s.op !== 'else' && COLOUR_WORD[s.color])
    .map((s) => `${COLOUR_WORD[s.color]} ${stepText(s)}`);
  return parts.reverse().join(', ');
}

/** The colour name (NONE, LOW, MEDIUM, HIGH) of the first step that holds for the value. */
export function stepColor(value: number, steps: ColorStep[]): string | undefined {
  const holds = (s: ColorStep): boolean => {
    switch (s.op) {
      case 'gt': return value > s.value!;
      case 'gte': return value >= s.value!;
      case 'lt': return value < s.value!;
      case 'lte': return value <= s.value!;
      case 'eq': return value === s.value;
      case 'between': return value >= s.from! && value <= s.to!;
      default: return true;
    }
  };
  return steps.find(holds)?.color;
}
