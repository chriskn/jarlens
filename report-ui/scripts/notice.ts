// The NOTICE of the report: the third-party packages in assets/*.js, read from the lockfile (26-03 step 6).
// A package that npm marks as dev or devOptional belongs to the build or the tests and is not bundled.

export interface LockEntry { version?: string; license?: string; dev?: boolean; devOptional?: boolean; optional?: boolean; name?: string }
export interface Lockfile { packages: Record<string, LockEntry> }
export interface BundledPackage { name: string; version: string; license: string }

const MARK = 'node_modules/';

export function bundledPackages(lock: Lockfile): BundledPackage[] {
  const found: BundledPackage[] = [];
  for (const [path, entry] of Object.entries(lock.packages)) {
    if (!path.includes(MARK) || entry.dev || entry.devOptional) {
      continue;
    }
    found.push({ name: path.slice(path.lastIndexOf(MARK) + MARK.length), version: entry.version ?? 'unknown', license: entry.license ?? 'unknown' });
  }
  return found.sort((a, b) => a.name.localeCompare(b.name, 'en', { sensitivity: 'base' }) || a.version.localeCompare(b.version));
}

export function renderNotice(packages: readonly BundledPackage[]): string {
  const width = Math.max(...packages.map((p) => `${p.name} ${p.version}`.length));
  const lines = packages.map((p) => `${`${p.name} ${p.version}`.padEnd(width)}  ${p.license}`);
  return [
    'The JarLens report bundles these third-party packages in assets/*.js, with the licence each package declares:',
    '',
    ...lines,
    '',
    'Each package is the copyright of its authors. The full licence texts are in the packages named above.',
    ''
  ].join('\n');
}

/** The names of the packages that the text does not mention. */
export function missingFromNotice(text: string, packages: readonly BundledPackage[]): string[] {
  return [...new Set(packages.map((p) => p.name))].filter((name) => !text.includes(name));
}
