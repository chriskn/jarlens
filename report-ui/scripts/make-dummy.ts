// Writes dummy/data/*.js: an invented small project in the data format of 26-CONTEXT.md.
// Run by `npm run dummy`; the result is committed so the build needs no generator.
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { COLUMNS, type FileName } from '../src/data/columns';

const OUT = join(dirname(fileURLToPath(import.meta.url)), '..', 'dummy', 'data');
const BASE = 'com.acme.shop';

let seed = 42;
function rnd(): number {
  seed = (seed * 1664525 + 1013904223) % 4294967296;
  return seed / 4294967296;
}
const int = (lo: number, hi: number) => lo + Math.floor(rnd() * (hi - lo + 1));
const num = (lo: number, hi: number, digits = 3) => Number((lo + rnd() * (hi - lo)).toFixed(digits));

type Row = Record<string, unknown>;

// Layers: a random class dependency only goes to the same or a later layer, so the only cycles are the explicit ones.
const LAYERS = ['web', 'api', 'service', 'repo', 'model', 'util'];
const CLASS_NAMES: Record<string, string[]> = {
  web: ['OrderController', 'CartController', 'LoginController', 'WebConfig', 'ErrorPage'],
  api: ['OrderDto', 'CartDto', 'AuditEvent', 'ApiClient', 'ApiError'],
  service: ['OrderService', 'PaymentService', 'CartService', 'PricingService', 'MailService'],
  repo: ['OrderRepo', 'AuditLog', 'CartRepo', 'ProductRepo', 'RepoConfig'],
  model: ['Order', 'Product', 'Customer', 'Money', 'Address'],
  util: ['Strings', 'Dates', 'Json', 'Checks', 'Ids']
};
const KINDS = ['Class', 'Class', 'Class', 'DataClass', 'Interface', 'Abstract', 'Enum', 'Object'];
const METHOD_NAMES = ['get', 'set', 'find', 'save', 'process', 'validate', 'toString', 'equals', 'build', 'run', 'load'];

const fq = (layer: string, name: string) => `${BASE}.${layer}.${name}`;
const pkgOf = (cls: string) => cls.slice(0, cls.lastIndexOf('.'));
const classes = LAYERS.flatMap((layer) => CLASS_NAMES[layer].map((name) => fq(layer, name)));
const layerOf = (cls: string) => LAYERS.indexOf(pkgOf(cls).slice(BASE.length + 1));

// Class dependencies: the class tangle, the package back edge, random ones along the layers.
const edges = new Map<string, { type: string; weight: number }>();
const addEdge = (from: string, to: string, type = 'COMPOSITION') =>
  edges.set(`${from}|${to}`, { type, weight: int(2, 14) });
const orderService = fq('service', 'OrderService');
const orderRepo = fq('repo', 'OrderRepo');
const auditLog = fq('repo', 'AuditLog');
addEdge(orderService, orderRepo);
addEdge(orderRepo, auditLog, 'INHERITANCE');
addEdge(auditLog, orderService, 'DEPENDENCY');
addEdge(fq('repo', 'CartRepo'), fq('api', 'CartDto'), 'DEPENDENCY'); // package back edge repo -> api
addEdge(fq('api', 'ApiClient'), fq('service', 'PricingService'));
addEdge(fq('service', 'CartService'), fq('repo', 'CartRepo'));
for (const from of classes) {
  for (let i = 0; i < 3; i++) {
    const to = classes[int(0, classes.length - 1)];
    if (from !== to && layerOf(to) > layerOf(from)) {
      addEdge(from, to, ['DEPENDENCY', 'DEPENDENCY', 'COMPOSITION', 'INHERITANCE', 'ANNOTATION'][int(0, 4)]);
    }
  }
}

const PACKAGE_COMPONENT = 'PKGSCC_001';
const CLASS_COMPONENT = 'CLSSCC_001';
const packageTangle = new Set([BASE + '.api', BASE + '.service', BASE + '.repo']);
const classTangle = new Set([orderService, orderRepo, auditLog]);
const classComponentOf = (cls: string) => (classTangle.has(cls) ? CLASS_COMPONENT : '');
const packageComponentOf = (pkg: string) => (packageTangle.has(pkg) ? PACKAGE_COMPONENT : '');

const classDependencies: Row[] = [...edges].map(([key, value]) => {
  const [from, to] = key.split('|');
  const component = classTangle.has(from) && classTangle.has(to) ? CLASS_COMPONENT : '';
  return { from, to, type: value.type, component, cyclic: component !== '', weight: value.weight };
});

const packageEdges = new Map<string, number>();
for (const dep of classDependencies) {
  const from = pkgOf(dep.from as string);
  const to = pkgOf(dep.to as string);
  if (from !== to) {
    packageEdges.set(`${from}|${to}`, (packageEdges.get(`${from}|${to}`) ?? 0) + 1);
  }
}
const packageDependencies: Row[] = [...packageEdges].map(([key, count]) => {
  const [from, to] = key.split('|');
  const cyclic = packageTangle.has(from) && packageTangle.has(to);
  return { from, to, classes: count, component: cyclic ? PACKAGE_COMPONENT : '', cyclic };
});

const ca = (pkg: string) => packageDependencies.filter((d) => d.to === pkg).length;
const ce = (pkg: string) => packageDependencies.filter((d) => d.from === pkg).length;
const classCa = (cls: string) => classDependencies.filter((d) => d.to === cls).length;
const classCe = (cls: string) => classDependencies.filter((d) => d.from === cls).length;

const methods: Row[] = [];
const classRows: Row[] = classes.map((cls, index) => {
  const count = 2 + (index % 3) + (index % 4 === 0 ? 1 : 0);
  const ccs: number[] = [];
  for (let m = 0; m < count; m++) {
    const cc = index === 2 ? int(6, 22) : int(1, 8);
    ccs.push(cc);
    const name = m === 0 ? '<init>' : `${METHOD_NAMES[(index + m * 3) % METHOD_NAMES.length]}${m > 1 ? m : ''}`;
    methods.push({
      package: pkgOf(cls),
      class: cls,
      method: name,
      descriptor: m % 2 ? '(Ljava/lang/String;)V' : '()I',
      visibility: m === count - 1 ? 'PRIVATE' : 'PUBLIC',
      isLambda: false,
      kind: m === 0 ? 'CONSTRUCTOR' : 'METHOD',
      cyclomaticComplexity: cc,
      instructions: cc * int(4, 9),
      loops: cc > 6 ? int(1, 3) : 0,
      maxLoopNesting: cc > 6 ? int(1, 2) : 0,
      switchCases: cc > 12 ? int(2, 6) : 0,
      maxStack: int(2, 6),
      maxLocals: int(2, 12),
      parameters: m % 2,
      fanIn: int(0, 6),
      fanOut: int(0, 8),
      coupling: num(0, 1),
      distinctCalledClasses: int(0, 5),
      atfd: int(0, 3),
      atfdResolved: int(0, 3),
      isStatic: false,
      hasBody: true,
      isGenerated: false,
      enclosingMethod: '',
      firstLine: 10 + m * 14,
      declaringClass: cls
    });
  }
  const wmc = ccs.reduce((a, b) => a + b, 0);
  return {
    class: cls,
    package: pkgOf(cls),
    instability: num(0, 1),
    afferentCoupling: classCa(cls),
    efferentCoupling: classCe(cls),
    methodCount: count,
    publicMethods: count - 1,
    protectedMethods: 0,
    packagePrivateMethods: 0,
    privateMethods: 1,
    wmc,
    avgMethodCc: Number((wmc / count).toFixed(3)),
    maxMethodCc: Math.max(...ccs),
    lcom4: int(1, 3),
    avgParams: num(0, 2),
    maxParams: int(0, 4),
    instructions: wmc * 6,
    maxStack: int(2, 6),
    maxLocals: int(2, 12),
    rfc: int(3, 40),
    cbo: classCa(cls) + classCe(cls),
    tcc: num(0, 1),
    internalCoupling: int(0, 5),
    visibility: 'PUBLIC',
    type: 'Class',
    dit: int(1, 3),
    noc: int(0, 2),
    constructors: 1,
    getters: int(0, 3),
    setters: int(0, 2),
    factories: 0,
    delegates: int(0, 2),
    accessorRatio: num(0, 0.6),
    delegationRatio: num(0, 0.4),
    atfd: int(0, 4),
    atfdClasses: int(0, 3),
    cycles: classTangle.has(cls) ? 3 : 0,
    frameworkInstantiated: '',
    kind: KINDS[index % KINDS.length],
    generatedMethods: 0,
    atfdResolved: int(0, 4),
    atfdClassesResolved: int(0, 3),
    component: classComponentOf(cls),
    sourceFile: `${cls.slice(cls.lastIndexOf('.') + 1)}.java`
  };
});

const packageRows: Row[] = LAYERS.map((layer) => {
  const pkg = `${BASE}.${layer}`;
  const inPackage = classRows.filter((c) => c.package === pkg);
  const wmcs = inPackage.map((c) => c.wmc as number);
  const afferent = ca(pkg);
  const efferent = ce(pkg);
  const instability = afferent + efferent === 0 ? 0 : Number((efferent / (afferent + efferent)).toFixed(3));
  const abstractness = Number((inPackage.filter((c) => c.kind === 'Interface' || c.kind === 'Abstract').length / inPackage.length).toFixed(3));
  return {
    package: pkg,
    classes: inPackage.length,
    publicClasses: inPackage.length,
    protectedClasses: 0,
    packagePrivateClasses: 0,
    privateClasses: 0,
    internal: int(0, 4),
    cohesion: num(0, 1),
    avgWmc: Number((wmcs.reduce((a, b) => a + b, 0) / wmcs.length).toFixed(3)),
    maxWmc: Math.max(...wmcs),
    avgLcom4: num(1, 2),
    maxMethodCc: Math.max(...inPackage.map((c) => c.maxMethodCc as number)),
    totalInstructions: inPackage.reduce((a, c) => a + (c.instructions as number), 0),
    avgInstructions: num(50, 300),
    maxInstructions: int(100, 500),
    ca: afferent,
    ce: efferent,
    coupling: afferent + efferent,
    instability,
    abstractness,
    distance: Number(Math.abs(abstractness + instability - 1).toFixed(3)),
    cycles: packageTangle.has(pkg) ? 2 : 0,
    dataClassShare: num(0, 0.5),
    component: packageComponentOf(pkg)
  };
});

const cycleComponents: Row[] = [
  {
    id: PACKAGE_COMPONENT,
    level: 'package',
    size: 3,
    paths: 2,
    parentChildOnly: false,
    hubs: [...packageTangle].map((name) => ({ name, inCycles: 2, ca: ca(name), ce: ce(name) })),
    backEdges: [
      { from: BASE + '.repo', to: BASE + '.service', classEdges: 1 },
      { from: BASE + '.repo', to: BASE + '.api', classEdges: 1 }
    ],
    backEdgeTotal: 2,
    members: [...packageTangle]
  },
  {
    id: CLASS_COMPONENT,
    level: 'class',
    size: 3,
    paths: 1,
    parentChildOnly: false,
    hubs: [...classTangle].map((name) => ({ name, inCycles: 1, ca: classCa(name), ce: classCe(name) })),
    backEdges: [{ from: auditLog, to: orderService, classEdges: 1 }],
    backEdgeTotal: 1,
    members: [...classTangle]
  }
];
const cycleMembers: Row[] = cycleComponents.flatMap((c) =>
  (c.members as string[]).map((member) => ({ component: c.id, member }))
);
const cycleBackEdges: Row[] = cycleComponents.flatMap((c) =>
  (c.backEdges as { from: string; to: string; classEdges: number }[]).map((e) => ({
    component: c.id,
    from: e.from,
    to: e.to,
    count: e.classEdges
  }))
);

const nodes: Row[] = [
  ...LAYERS.map((layer) => ({ name: `${BASE}.${layer}`, level: 'package', kind: '', package: '', external: false })),
  ...classRows.map((c) => ({ name: c.class, level: 'class', kind: c.kind, package: c.package, external: false })),
  { name: 'java.util.List', level: 'external', kind: '', package: 'java.util', external: true },
  { name: 'org.slf4j.Logger', level: 'external', kind: '', package: 'org.slf4j', external: true }
];
const externalDependencies: Row[] = [
  { from: fq('service', 'OrderService'), to: 'java.util.List', toPackage: 'java.util', type: 'COMPOSITION', weight: 4, jdk: true },
  { from: fq('repo', 'OrderRepo'), to: 'org.slf4j.Logger', toPackage: 'org.slf4j', type: 'COMPOSITION', weight: 2, jdk: false }
];
const syntheticMethods: Row[] = [
  { package: BASE + '.model', class: fq('model', 'Order'), method: 'access$000', descriptor: '(Lcom/acme/shop/model/Order;)I', kind: 'SYNTHETIC', declaringClass: fq('model', 'Order') },
  { package: BASE + '.model', class: fq('model', 'Money'), method: 'compareTo', descriptor: '(Ljava/lang/Object;)I', kind: 'BRIDGE', declaringClass: fq('model', 'Money') }
];

// 12 violations.
const violations: Row[] = [];
const violation = (id: string, type: string, severity: string, category: string, loc: Row, metric: [string, number, number, string | null], title: string, extra: Row = {}) =>
  violations.push({
    id, type, severity, category,
    package: loc.package, class: loc.class ?? null, method: loc.method ?? null, descriptor: loc.descriptor ?? null,
    declaringClass: loc.declaringClass ?? null, classKind: loc.classKind ?? null,
    metric: metric[0], value: metric[1], threshold: metric[2], unit: metric[3],
    title, cycle: [], suppressed: null, frameworkInstantiated: [], ...extra
  });
violation(PACKAGE_COMPONENT, 'CIRCULAR_DEPENDENCY', 'CRITICAL', 'STRUCTURAL', { package: BASE + '.service' }, ['Component Size', 3, 0, 'packages'], 'Circular dependency between 3 packages', { cycle: [...packageTangle] });
violation(CLASS_COMPONENT, 'CIRCULAR_DEPENDENCY', 'HIGH', 'STRUCTURAL', { package: BASE + '.service', class: orderService }, ['Component Size', 3, 0, 'classes'], 'Circular dependency between 3 classes', { cycle: [...classTangle] });
const worst = classRows[2];
violation('GOD_CLASS_001', 'GOD_CLASS', 'HIGH', 'STRUCTURAL', { package: worst.package, class: worst.class, classKind: worst.kind }, ['WMC', worst.wmc as number, 100, null], `God class ${worst.class}`);
const wideClass = classRows[7];
violation('GOD_CLASS_002', 'GOD_CLASS', 'MEDIUM', 'STRUCTURAL', { package: wideClass.package, class: wideClass.class, classKind: wideClass.kind }, ['WMC', 120, 100, null], `God class ${wideClass.class}`);
const worstMethods = methods.filter((m) => m.class === worst.class).sort((a, b) => (b.cyclomaticComplexity as number) - (a.cyclomaticComplexity as number));
for (let i = 0; i < 3; i++) {
  const m = worstMethods[i];
  violation(`HIGH_COMPLEXITY_METHOD_00${i + 1}`, 'HIGH_COMPLEXITY_METHOD', i === 0 ? 'HIGH' : 'MEDIUM', 'COMPLEXITY', { package: m.package, class: m.class, method: m.method, descriptor: m.descriptor, declaringClass: m.declaringClass }, ['Cyclomatic Complexity', m.cyclomaticComplexity as number, 15, null], `Method ${String(m.method)} is too complex`);
}
violation('LOW_COHESION_CLASS_001', 'LOW_COHESION_CLASS', 'LOW', 'COHESION', { package: classRows[11].package, class: classRows[11].class, classKind: classRows[11].kind }, ['LCOM4', 3, 1, null], `Low cohesion in ${classRows[11].class}`);
violation('UNSTABLE_PACKAGE_001', 'UNSTABLE_PACKAGE', 'MEDIUM', 'COUPLING', { package: BASE + '.web' }, ['Instability', 0.9, 0.8, null], 'Package com.acme.shop.web is unstable');
violation('HIGH_COUPLING_CLASS_001', 'HIGH_COUPLING_CLASS', 'LOW', 'COUPLING', { package: orderService.slice(0, orderService.lastIndexOf('.')), class: orderService, classKind: 'Class' }, ['CBO', 12, 10, null], `High coupling in ${orderService}`);
violation('HIGH_COUPLING_CLASS_002', 'HIGH_COUPLING_CLASS', 'LOW', 'COUPLING', { package: BASE + '.web', class: fq('web', 'OrderController'), classKind: 'Class' }, ['CBO', 11, 10, null], `High coupling in ${fq('web', 'OrderController')}`, { suppressed: 'kind:Class' });
violation('HIGH_COUPLING_PACKAGE_001', 'HIGH_COUPLING_PACKAGE', 'LOW', 'COUPLING', { package: BASE + '.service' }, ['Total Coupling', 22, 20, null], 'High coupling in package com.acme.shop.service');

const sev = (s: string) => violations.filter((v) => v.severity === s).length;
const countBy = (items: Row[], key: string) =>
  items.reduce<Record<string, number>>((acc, item) => ({ ...acc, [String(item[key])]: (acc[String(item[key])] ?? 0) + 1 }), {});
const ranked = <T extends object>(items: T[]) => items.map((item, i) => ({ rank: i + 1, ...item }));
const mean = (values: number[]) => values.reduce((a, b) => a + b, 0) / Math.max(values.length, 1);
const round3 = (v: number) => Number(v.toFixed(3));

// Review candidates in the shape of summary.json (the values are invented: the classes of the dummy project are
// far below the real limits, so the type is only spread over the three cases).
const TYPES = ['both', 'dominant method', 'broad'];
const reviewCandidates = [...classRows]
  .sort((a, b) => (b.wmc as number) - (a.wmc as number))
  .slice(0, 6)
  .map((c, i) => {
    const top = methods.filter((m) => m.class === c.class).sort((a, b) => (b.cyclomaticComplexity as number) - (a.cyclomaticComplexity as number))[0];
    return {
      rank: i + 1,
      class: c.class,
      package: c.package,
      kind: c.kind,
      type: TYPES[i % TYPES.length],
      reasons: [`maxCc=${String(c.maxMethodCc)}`, `topMethodMaxLocals=${String(top.maxLocals)}`, `wmc=${String(c.wmc)}`, `methodCount=${String(c.methodCount)}`],
      topMethod: { name: top.method, descriptor: top.descriptor, cyclomaticComplexity: top.cyclomaticComplexity, firstLine: top.firstLine, maxLocals: top.maxLocals, declaringClass: top.declaringClass },
      ca: c.afferentCoupling,
      cbo: c.cbo,
      lcom4: c.lcom4,
      frameworkInstantiated: [],
      impact: (top.cyclomaticComplexity as number) * (1 + (c.afferentCoupling as number)),
      wmc: c.wmc
    };
  });

// The top lists of summary.json, computed from the dummy rows with the order of listDefinitions.
const topMethods = ranked(
  [...methods]
    .sort((a, b) => (b.cyclomaticComplexity as number) - (a.cyclomaticComplexity as number) || (b.instructions as number) - (a.instructions as number))
    .slice(0, 10)
    .map((m) => ({ class: m.class, name: m.method, descriptor: m.descriptor, firstLine: m.firstLine, kind: classRows.find((c) => c.class === m.class)!.kind, cyclomaticComplexity: m.cyclomaticComplexity, instructions: m.instructions, declaringClass: m.declaringClass }))
);
const largestClasses = ranked(
  [...classRows].sort((a, b) => (b.wmc as number) - (a.wmc as number)).slice(0, 10).map((c) => ({ class: c.class, kind: c.kind, wmc: c.wmc, cbo: c.cbo, lcom4: c.lcom4 }))
);
const cycleHubs = ranked(
  packageRows.filter((p) => (p.cycles as number) > 0).sort((a, b) => (b.cycles as number) - (a.cycles as number)).map((p) => ({ package: p.package, cycles: p.cycles, ca: p.ca, ce: p.ce, classes: p.classes }))
);
const zoneOfPain = ranked(
  [...packageRows].filter((p) => (p.distance as number) > 0 && (p.ca as number) > 0).sort((a, b) => (b.distance as number) * (b.ca as number) - (a.distance as number) * (a.ca as number))
    .map((p) => ({ package: p.package, distance: p.distance, ca: p.ca, instability: p.instability, abstractness: p.abstractness, classes: p.classes }))
);
// Risk = how bad (WMC) times how important in the dependency graph (1 + Ca), doubled for a class in a tangle.
const riskHotspots = ranked(
  classRows
    .map((c) => ({ c, priority: (c.wmc as number) * (1 + (c.afferentCoupling as number)) * (classTangle.has(c.class as string) ? 2 : 1) }))
    .sort((a, b) => b.priority - a.priority || String(a.c.class).localeCompare(String(b.c.class)))
    .slice(0, 10)
    .map(({ c, priority }) => ({ class: c.class, kind: c.kind, wmc: c.wmc, ca: c.afferentCoupling, inTangle: classTangle.has(c.class as string), priority }))
);
const mostDependent = ranked(
  [...packageRows].filter((p) => (p.ce as number) > 0).sort((a, b) => (b.ce as number) - (a.ce as number)).map((p) => ({ package: p.package, ce: p.ce, cycles: p.cycles, ca: p.ca, classes: p.classes }))
);

// Percentiles by linear interpolation (type 7), as the real distributions; the interval is the point value here.
function percentile(values: number[], p: number) {
  const sorted = [...values].sort((a, b) => a - b);
  const h = (sorted.length - 1) * p;
  const lo = Math.floor(h);
  const v = sorted[lo] + (h - lo) * ((sorted[Math.min(lo + 1, sorted.length - 1)] ?? sorted[lo]) - sorted[lo]);
  return { value: round3(v), lo: round3(v), hi: round3(v), loOpen: false, hiOpen: false };
}
function distribution(values: number[], limit: number) {
  return {
    n: values.length, lowN: values.length < 30,
    p50: percentile(values, 0.5), p75: percentile(values, 0.75), p90: percentile(values, 0.9),
    max: Math.max(...values), limit,
    shareAbove: round3((100 * values.filter((v) => v > limit).length) / values.length), instructionShareAbove: 0
  };
}
const distributions = {
  population: { logicKinds: ['FileFacade', 'Object', 'Abstract', 'Class'], classes: classRows.length, logicClasses: classRows.length, instructions: 0, logicInstructions: 0, methods: methods.length, methodRule: 'methods of the logic classes, without lambda, generated, bodiless, getter, setter' },
  percentileMethod: 'linear interpolation (type 7)',
  confidence: 0.95,
  minN: 30,
  class: {
    wmc: distribution(classRows.map((c) => c.wmc as number), 100),
    cbo: distribution(classRows.map((c) => c.cbo as number), 10),
    ce: distribution(classRows.map((c) => c.efferentCoupling as number), 10)
  },
  method: { cc: distribution(methods.map((m) => m.cyclomaticComplexity as number), 15) }
};

// ---- Scoring: the points of default-thresholds.yaml (jar-level health points), the values of the dummy rows.
type Band = { rule: string; points: number; test: (v: number) => boolean };
const lt = (limit: number, points: number): Band => ({ rule: `< ${limit}`, points, test: (v) => v < limit });
const otherwise = (points: number): Band => ({ rule: 'else', points, test: () => true });
const SCORING = [
  { id: 'couplingHealth', title: 'Coupling', inputs: [
    { id: 'jarAvgInstability', title: 'Average instability of the packages', value: mean(packageRows.map((p) => p.instability as number)), bands: [lt(0.3, 50), lt(0.5, 45), lt(0.7, 40), lt(0.8, 30), lt(0.9, 20), otherwise(10)] },
    { id: 'jarAvgCbo', title: 'Average CBO of the classes', value: mean(classRows.map((c) => c.cbo as number)), bands: [lt(5, 30), lt(10, 25), lt(15, 15), otherwise(5)] },
    { id: 'jarClassTanglePercent', title: 'Classes in class tangles (percent, without an outer class and its nested classes)', value: (100 * classTangle.size) / classRows.length, bands: [lt(10, 20), lt(20, 15), lt(35, 10), lt(50, 5), otherwise(0)] }
  ] },
  { id: 'complexityHealth', title: 'Complexity', inputs: [
    { id: 'jarAvgWmc', title: 'Average WMC of the classes', value: mean(classRows.map((c) => c.wmc as number)), bands: [lt(15, 40), lt(30, 30), lt(50, 20), otherwise(10)] },
    { id: 'jarAvgMethodCc', title: 'Average cyclomatic complexity of the methods', value: mean(methods.map((m) => m.cyclomaticComplexity as number)), bands: [lt(3, 40), lt(5, 35), lt(10, 25), otherwise(10)] },
    { id: 'jarMaxWmc', title: 'Largest WMC of a class', value: Math.max(...classRows.map((c) => c.wmc as number)), bands: [lt(50, 20), lt(100, 10), otherwise(0)] }
  ] },
  { id: 'cohesionHealth', title: 'Cohesion', inputs: [
    { id: 'jarAvgLcom4', title: 'Average LCOM4 of the classes', value: mean(classRows.map((c) => c.lcom4 as number)), bands: [lt(2, 60), lt(5, 40), lt(10, 20), otherwise(10)] },
    { id: 'jarAvgPackageCohesion', title: 'Average relational cohesion of the packages', value: mean(packageRows.map((p) => p.cohesion as number)), bands: [
      { rule: 'between 1.5 and 4.0', points: 40, test: (v: number) => v >= 1.5 && v <= 4 }, lt(1, 10), lt(1.5, 25), otherwise(20)
    ] }
  ] },
  { id: 'designQualityHealth', title: 'Design quality', inputs: [
    { id: 'jarPackageComponentPercent', title: 'Packages in package tangles (percent, without a package and its sub-packages)', value: (100 * packageTangle.size) / packageRows.length, bands: [lt(10, 40), lt(40, 30), lt(60, 20), lt(80, 10), otherwise(0)] },
    { id: 'jarAvgDistance', title: 'Average distance of the packages from the main sequence', value: mean(packageRows.map((p) => p.distance as number)), bands: [lt(0.2, 60), lt(0.4, 40), lt(0.6, 20), otherwise(10)] }
  ] }
];
const GRADES = [
  { rule: '>= 90', label: 'Excellent', test: (s: number) => s >= 90 },
  { rule: '>= 70', label: 'Good', test: (s: number) => s >= 70 },
  { rule: '>= 50', label: 'Acceptable', test: (s: number) => s >= 50 },
  { rule: 'else', label: 'Poor', test: () => true }
];
const grade = (score: number) => GRADES.find((g) => g.test(score))!.label;
const scoringComponents = SCORING.map((component) => {
  const inputs = component.inputs.map((input) => {
    const matched = input.bands.findIndex((b) => b.test(input.value));
    return {
      id: input.id, title: input.title, value: round3(input.value), points: input.bands[matched].points,
      maxPoints: Math.max(...input.bands.map((b) => b.points)), matched,
      bands: input.bands.map((b) => ({ rule: b.rule, points: b.points }))
    };
  });
  const score = inputs.reduce((a, i) => a + i.points, 0);
  return { id: component.id, title: component.title, score, grade: grade(score), maxPoints: inputs.reduce((a, i) => a + i.maxPoints, 0), inputs };
});
const overallScore = Math.round(mean(scoringComponents.map((c) => c.score)));
const scoring = {
  schemaVersion: 1,
  overall: { id: 'overallHealth', score: overallScore, grade: grade(overallScore), formula: 'the average of the four health scores' },
  gradeBands: GRADES.map((g) => ({ rule: g.rule, label: g.label })),
  components: scoringComponents
};
const healthOf = (id: string) => scoringComponents.find((c) => c.id === id)!.score;

const summary = {
  schemaVersion: 1,
  provenance: {
    jar: 'shop-dummy.jar', jarlensVersion: '0.0.0-dummy', analysisDate: '2026-12-05T10:00:00', mergeNested: false,
    excludedPackages: [], excludedClassPatterns: [], frameworkAnnotationsFile: null, thresholdsFile: null, top: 10,
    excludedClasses: 0, skippedClasses: 0, warnings: ['Dummy data: an invented project, not a real analysis']
  },
  thresholds: {
    couplingBetweenObjects: '<= 10', cyclomaticComplexity: '<= 15', instabilityPkg: '<= 0.8', lcom4: '<= 2', weightedMethodsPerClass: '<= 100',
    classComponentWithinPackage: '<= 0', packageComponentSize: '<= 0', 'reviewCandidates.wmc': '>= 100', 'reviewCandidates.maxMethodCc': '>= 20'
  },
  size: { packages: packageRows.length, classes: classRows.length, methods: methods.length, instructions: classRows.reduce((a, c) => a + (c.instructions as number), 0) },
  health: {
    overallHealth: overallScore, couplingHealth: healthOf('couplingHealth'), complexityHealth: healthOf('complexityHealth'),
    cohesionHealth: healthOf('cohesionHealth'), designQualityHealth: healthOf('designQualityHealth')
  },
  judgmentInputs: {
    packageCycles: 2, packagesInCycles: 3, packageTanglePercent: 50, classTanglePercent: 10, packageComponentPercent: 50, packageComponents: 1,
    classComponents: 1, largestComponent: 3, parentChildOnly: 0, largestClassComponent: 3, nestedOnlyClassComponents: 0,
    unstablePackages: { raw: 1, afterFilter: 1 }, highlyCoupledPackages: 1,
    godClasses: { raw: 2, afterFilter: 2 }, highCouplingClasses: { raw: 2, afterFilter: 1 },
    complexMethods: { raw: 3, afterFilter: 3 }, lowCohesionClasses: { raw: 1, afterFilter: 1 }
  },
  violations: { total: violations.length },
  violationsByType: countBy(violations, 'type'),
  violationsBySeverity: { CRITICAL: sev('CRITICAL'), HIGH: sev('HIGH'), MEDIUM: sev('MEDIUM'), LOW: sev('LOW') },
  classesByKind: countBy(classRows, 'kind'),
  classes: { frameworkInstantiated: 0, generatedMethods: 0 },
  topMethods, largestClasses,
  reviewCandidates,
  reviewCandidateCounts: { dominantMethod: 2, broad: 2, both: 2, droppedByHotspotFilter: 0 },
  distributions,
  listDefinitions: {
    topMethods: { order: 'cyclomatic complexity desc, then instructions desc, then class, method, descriptor', filter: 'methods with a suppressed complexity violation (generated methods) are skipped; the first 10' },
    largestClasses: { order: 'WMC desc, then class', filter: 'classes with a suppressed God class violation are skipped; the first 10' },
    reviewCandidates: {
      order: 'dominant method and both first, by impact desc (impact = complexity of the top method x (1 + Ca)), then class; then broad, by WMC desc, then class',
      filter: 'a dominant method (max method CC >= 20 with a top method of CC >= 15 and >= 16 local slots) or a broad class (WMC >= 100 with >= 40 methods); classes of the kinds DataClass, Record, Enum, Annotation, Synthetic, Companion are skipped; the first 25 of each group'
    },
    cycleHubs: { order: 'cycles desc, then package', filter: 'packages in at least one cycle; the first 10' },
    zoneOfPain: { order: 'distance x Ca desc, then distance desc, then package', filter: 'at least 5 classes, a defined instability, no data package (Data Class Share >= 0.5), distance above 0 and Ca above 0; the first 10' },
    riskHotspots: { order: 'priority desc, then class (priority = WMC x (1 + Ca), doubled for a class in a class tangle)', filter: 'all classes of the logic kinds; the first 10' },
    mostDependent: { order: 'Ce desc, then package', filter: 'at least 3 classes and Ce above 0; the first 10' }
  },
  suppressedInTopLists: { topMethods: 0, largestClasses: 0 },
  cycleHubs, zoneOfPain, riskHotspots, mostDependent
};

// Column groups of the grids: the metric categories of MetricMetadata.kt (scripts/categories.json maps the key of
// a metric column to its category); the columns that are no metric go to Identity, Properties or Structure.
const CATEGORIES: Record<string, string> = JSON.parse(readFileSync(join(dirname(fileURLToPath(import.meta.url)), 'categories.json'), 'utf8'));
const CATEGORY_ORDER = ['SIZE', 'COMPLEXITY', 'COUPLING', 'COHESION', 'INHERITANCE', 'ROLE', 'DESIGN', 'STRUCTURE', 'VISIBILITY'];
const IDENTITY = ['package', 'class', 'method', 'descriptor', 'declaringClass', 'sourceFile'];
const label = (c: string) => c.charAt(0) + c.slice(1).toLowerCase();

function groupsOf(keys: readonly string[]): [string, string[]][] {
  const groups = new Map<string, string[]>();
  const add = (name: string, key: string) => groups.set(name, [...(groups.get(name) ?? []), key]);
  for (const key of keys) {
    if (IDENTITY.includes(key)) add('Identity', key);
    else if (key === 'component') add('Structure', key);
    else if (CATEGORIES[key]) add(label(CATEGORIES[key]), key);
    else add('Properties', key);
  }
  const order = ['Identity', ...CATEGORY_ORDER.map(label), 'Properties'];
  return order.filter((name) => groups.has(name)).map((name) => [name, groups.get(name)!]);
}

const GROUPS = {
  violations: [
    ['Identity', ['id', 'type', 'severity', 'category']],
    ['Location', ['package', 'class', 'method', 'descriptor', 'declaringClass', 'classKind']],
    ['Metric', ['metric', 'value', 'threshold', 'unit']],
    ['Details', ['title', 'cycle', 'suppressed', 'frameworkInstantiated']]
  ],
  packages: groupsOf(COLUMNS.packages.keys),
  classes: groupsOf(COLUMNS.classes.keys),
  methods: groupsOf(COLUMNS.methods.keys)
};
const legend = {
  schemaVersion: 1,
  files: (Object.keys(COLUMNS) as FileName[]).map((file) => ({
    file,
    columns: COLUMNS[file].keys.map((key) => ({ key, description: `Dummy description of ${key} in ${file}` }))
  })),
  groups: GROUPS,
  thresholds: [
    { metric: 'WMC', acceptable: '<= 100', severity: 'HIGH' },
    { metric: 'Cyclomatic Complexity', acceptable: '<= 15', severity: 'MEDIUM' },
    { metric: 'CBO', acceptable: '<= 10', severity: 'LOW' }
  ],
  rules: [{ id: 'rule:wmc-cbo', text: 'Dummy rule: a violation expected for the kind of class is suppressed.' }]
};

const FILES: Record<string, Row[]> = {
  violations, packages: packageRows, classes: classRows, methods,
  'cycle-components': cycleComponents, 'cycle-members': cycleMembers, 'cycle-back-edges': cycleBackEdges,
  'package-dependencies': packageDependencies, 'class-dependencies': classDependencies, nodes,
  'external-dependencies': externalDependencies, 'synthetic-methods': syntheticMethods
};

function write(name: string, content: unknown) {
  writeFileSync(join(OUT, `${name}.js`), `window.JARLENS = window.JARLENS || {};\nwindow.JARLENS[${JSON.stringify(name)}] = ${JSON.stringify(content)};\n`);
}
mkdirSync(OUT, { recursive: true });
for (const name of Object.keys(FILES)) {
  write(name, { schemaVersion: 1, [COLUMNS[name as FileName].array]: FILES[name] });
}
write('scoring', scoring);
write('summary', summary);
write('legend', legend);
console.log(`dummy data: ${classRows.length} classes, ${methods.length} methods, ${violations.length} violations`);
