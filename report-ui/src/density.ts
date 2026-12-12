import { ref } from 'vue';

export type Density = 'comfortable' | 'compact';

const KEY = 'jarlens.density';
function stored(): Density {
  try {
    return window.localStorage.getItem(KEY) === 'compact' ? 'compact' : 'comfortable';
  } catch {
    return 'comfortable';
  }
}

/** The row height of every table of the report, remembered in this browser. */
export const density = ref<Density>(stored());

export function toggleDensity() {
  density.value = density.value === 'compact' ? 'comfortable' : 'compact';
  try {
    window.localStorage.setItem(KEY, density.value);
  } catch {
    // no storage (private window, file:// restrictions): the choice holds for this page only
  }
}

export const ROW_HEIGHT: Record<Density, number> = { comfortable: 40, compact: 28 };
