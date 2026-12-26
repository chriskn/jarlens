import type { ColumnFilter } from 'ag-grid-community';
import EnumFilter from './components/EnumFilter.vue';
import RegexFilter from './components/RegexFilter.vue';
import { fromModel, passes } from './enumFilter';
import { compileRegex, matches } from './regex';

// The own column filters: the component is the panel, doesFilterPass tests a row against the model of the filter.

/** The list of the possible values. */
export const ENUM_FILTER: ColumnFilter = {
  component: EnumFilter,
  doesFilterPass: ({ model, node, handlerParams }) => passes(fromModel(model), handlerParams.getValue(node))
};

/** A regular expression. */
export const REGEX_FILTER: ColumnFilter = {
  component: RegexFilter,
  doesFilterPass: ({ model, node, handlerParams }) => matches(compileRegex(model?.text ?? '').regex, handlerParams.getValue(node))
};
