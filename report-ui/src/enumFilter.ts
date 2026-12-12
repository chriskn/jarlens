import { isEmpty } from './cells';

/** What a list filter lets through: rows with one of the [values], and the rows without a value if [blank]. */
export interface Choice { values: string[]; blank: boolean }

export const NO_CHOICE: Choice = { values: [], blank: false };

export const isActive = (choice: Choice): boolean => choice.blank || choice.values.length > 0;

const textOf = (cell: unknown): string => (Array.isArray(cell) ? cell.join('; ') : String(cell ?? ''));

/** True if the row passes: nothing chosen lets every row through. */
export function passes(choice: Choice, cell: unknown): boolean {
  if (!isActive(choice)) return true;
  return isEmpty(cell) ? choice.blank : choice.values.includes(textOf(cell));
}

/** The value in or out of the choice. */
export const toggled = (choice: Choice, value: string): Choice =>
  ({ ...choice, values: choice.values.includes(value) ? choice.values.filter((v) => v !== value) : [...choice.values, value] });

/**
 * The model of the filter: one value is the model of the text filter ("equals"), only the blank rows is its "blank", so a
 * link from another page sets the filter the same way; several values are a set.
 */
export function toModel(choice: Choice): Record<string, unknown> | null {
  if (!isActive(choice)) return null;
  if (choice.values.length === 1 && !choice.blank) return { filterType: 'text', type: 'equals', filter: choice.values[0] };
  if (choice.values.length === 0) return { filterType: 'text', type: 'blank' };
  return { filterType: 'set', values: choice.values, blank: choice.blank };
}

export function fromModel(model: { type?: string; filter?: string; values?: string[]; blank?: boolean } | null | undefined): Choice {
  if (!model) return NO_CHOICE;
  if (model.type === 'blank') return { values: [], blank: true };
  if (Array.isArray(model.values)) return { values: [...model.values], blank: model.blank === true };
  return model.filter ? { values: [model.filter], blank: false } : NO_CHOICE;
}
