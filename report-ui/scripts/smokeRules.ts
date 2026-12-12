// What the smoke test (smoke.ts) counts as a problem, apart from the browser so that Vitest can test it.

export interface ConsoleMessage { type: string; text: string }

/** What a page showed and requested while it loaded. */
export interface PageObservation {
  page: string;
  folder: string;
  requests: string[];
  messages: ConsoleMessage[];
  pageErrors: string[];
  failedRequests: string[];
  /** The number of elements inside #app after the load: zero means nothing was drawn. */
  appChildren: number;
  /** The number of error boxes (role alert) on the page: the page could not read its data. */
  alerts: number;
}

/** The URL of a report folder given as a path of this system; it ends with a slash. */
export function folderUrl(path: string): string {
  const slashes = path.replaceAll('\\', '/').replace(/\/+$/, '');
  return `file://${slashes.startsWith('/') ? '' : '/'}${slashes}/`;
}

/** A report works offline: a request is fine inside its own folder, and data or blob URLs never leave the page. */
export function isInsideFolder(url: string, folder: string): boolean {
  return decoded(url).startsWith(decoded(folder)) || url.startsWith('data:') || url.startsWith('blob:');
}

/** The browser reports a request percent-encoded (a space is %20), the folder comes from a path as it is: both are compared decoded. */
function decoded(url: string): string {
  try {
    return decodeURIComponent(url);
  } catch {
    return url;
  }
}

/** The warnings that stay: the graph zooms by 0.6 of the wheel step on purpose (GraphView), and Cytoscape says so on every start. */
const KNOWN_WARNINGS = ['You have set a custom wheel sensitivity.'];

/** An error or a warning fails the test, log, info and debug do not. A known warning does not fail it either. */
export const failsSmoke = (type: string, text = ''): boolean =>
  type === 'error' || (type === 'warning' && !KNOWN_WARNINGS.some((known) => text.startsWith(known)));

export function pageProblems(o: PageObservation): string[] {
  return [
    ...o.messages.filter((m) => failsSmoke(m.type, m.text)).map((m) => `${o.page}: console ${m.type}: ${m.text}`),
    ...o.pageErrors.map((e) => `${o.page}: page error: ${e}`),
    ...o.failedRequests.map((u) => `${o.page}: request failed: ${u}`),
    ...o.requests.filter((u) => !isInsideFolder(u, o.folder)).map((u) => `${o.page}: request outside the report folder: ${u}`),
    ...(o.appChildren === 0 ? [`${o.page}: nothing was drawn into #app`] : []),
    ...(o.alerts > 0 ? [`${o.page}: the page shows an error box`] : [])
  ];
}
