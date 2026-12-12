// Row keys of the JSON files, in column order (taken from the output of jarlens 0.16.4).
// The dummy data and the Vitest check follow this list; 26-02 writes the real files.
export const COLUMNS = {
  "violations": { array: "violations", keys: ["id", "type", "severity", "category", "package", "class", "method", "descriptor", "declaringClass", "classKind", "metric", "value", "threshold", "unit", "title", "cycle", "suppressed", "frameworkInstantiated"] },
  "packages": { array: "packages", keys: ["package", "classes", "publicClasses", "protectedClasses", "packagePrivateClasses", "privateClasses", "internal", "cohesion", "avgWmc", "maxWmc", "avgLcom4", "maxMethodCc", "totalInstructions", "avgInstructions", "maxInstructions", "ca", "ce", "coupling", "instability", "abstractness", "distance", "cycles", "dataClassShare", "component"] },
  "classes": { array: "classes", keys: ["class", "package", "instability", "afferentCoupling", "efferentCoupling", "methodCount", "publicMethods", "protectedMethods", "packagePrivateMethods", "privateMethods", "wmc", "avgMethodCc", "maxMethodCc", "lcom4", "avgParams", "maxParams", "instructions", "maxStack", "maxLocals", "rfc", "cbo", "tcc", "internalCoupling", "visibility", "type", "dit", "noc", "constructors", "getters", "setters", "factories", "delegates", "accessorRatio", "delegationRatio", "atfd", "atfdClasses", "cycles", "frameworkInstantiated", "kind", "generatedMethods", "atfdResolved", "atfdClassesResolved", "component", "sourceFile"] },
  "methods": { array: "methods", keys: ["package", "class", "method", "descriptor", "visibility", "isLambda", "kind", "cyclomaticComplexity", "instructions", "loops", "maxLoopNesting", "switchCases", "maxStack", "maxLocals", "parameters", "fanIn", "fanOut", "coupling", "distinctCalledClasses", "atfd", "atfdResolved", "isStatic", "hasBody", "isGenerated", "enclosingMethod", "firstLine", "declaringClass"] },
  "cycle-components": { array: "components", keys: ["id", "level", "size", "paths", "parentChildOnly", "hubs", "backEdges", "backEdgeTotal", "members"] },
  "cycle-members": { array: "members", keys: ["component", "member"] },
  "cycle-back-edges": { array: "backEdges", keys: ["component", "from", "to", "count"] },
  "package-dependencies": { array: "dependencies", keys: ["from", "to", "classes", "component", "cyclic"] },
  "class-dependencies": { array: "dependencies", keys: ["from", "to", "type", "component", "cyclic", "weight"] },
  "nodes": { array: "nodes", keys: ["name", "level", "kind", "package", "external"] },
  "external-dependencies": { array: "dependencies", keys: ["from", "to", "toPackage", "type", "weight", "jdk"] },
  "synthetic-methods": { array: "methods", keys: ["package", "class", "method", "descriptor", "kind", "declaringClass"] },
} as const;

export type FileName = keyof typeof COLUMNS;

/** Keys of an entry of `reviewCandidates` in summary.json (taken from the output of jarlens 0.16.4). */
export const REVIEW_CANDIDATE_KEYS = ['rank', 'class', 'package', 'kind', 'type', 'reasons', 'topMethod', 'ca', 'cbo', 'lcom4', 'frameworkInstantiated', 'impact', 'wmc'] as const;
