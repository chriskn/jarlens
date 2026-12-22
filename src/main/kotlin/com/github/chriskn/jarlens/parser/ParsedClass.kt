package com.github.chriskn.jarlens.parser

import com.github.chriskn.jarlens.model.code.ClassKind
import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.FieldRef
import com.github.chriskn.jarlens.model.code.MethodKind
import com.github.chriskn.jarlens.model.code.Visibility

data class ParsedClass(
    val name: String, // Internal name: com/example/Foo
    val superName: String?, // Internal name or null for Object
    val interfaces: List<String>, // Internal names
    val methods: List<ParsedMethod>,
    val dependencies: Set<String>, // Internal names of referenced classes (for backward compat)
    val typedDependencies: Map<String, DependencyType>, // Dependencies with their types
    val innerClassInfo: InnerClassInfo?, // If this is an inner class
    val isAbstract: Boolean = false, // True if class is abstract
    val isInterface: Boolean = false, // True if this is an interface
    val isEnum: Boolean = false, // True if this is an enum
    val visibility: Visibility = Visibility.PUBLIC, // Class visibility (Phase 10: from ASM)
    val fields: List<ParsedField> = emptyList(), // Fields in class (Phase 10: from ASM)
    val enclosingClass: String? = null, // Internal name of the enclosing class for local/anonymous classes
    val annotations: List<String> = emptyList(), // Annotation descriptors until resolved, then dropped
    val frameworkReasons: List<String> = emptyList(), // Set by FrameworkResolver (Framework Instantiated)
    val isAnnotation: Boolean = false, // ACC_ANNOTATION
    val isSynthetic: Boolean = false, // ACC_SYNTHETIC on the class
    val kotlinKind: Int? = null, // `k` of kotlin.Metadata (1 class, 2 file facade, 3 synthetic, 4/5 multi-file)
    val kind: ClassKind = ClassKind.CLASS, // Set by ClassKindResolver
    val sourceFile: String = "", // SourceFile attribute (Foo.kt); empty if the compiler left it out
    // Per dependency: the members (header, fields, methods) of this class that name the target; empty if not parsed
    val dependencyWeights: Map<String, Int> = emptyMap(),
    // This class and those merged into it, as compiled; empty if nothing was merged into it
    val mergedTypes: List<ParsedType> = emptyList()
) {
    /** The classes compiled into this one, itself included, with their names and supertypes before any merge. */
    val originalTypes: List<ParsedType>
        get() = mergedTypes.ifEmpty { listOf(ParsedType(name, superName, interfaces)) }
}

/** A class as compiled: its internal name and supertypes. */
data class ParsedType(val name: String, val superName: String?, val interfaces: List<String>)

/** The name of every compiled class, mapped to the name of the class it is part of (itself, if not merged). */
fun List<ParsedClass>.mergedNames(): Map<String, String> =
    flatMap { cls -> cls.originalTypes.map { it.name to cls.name } }.toMap()

/**
 * Complexity metrics captured during bytecode parsing.
 */
data class ComplexityMetrics(
    val cyclomaticComplexity: Int = 1, // Decision points (starts at 1 for linear path)
    val instructionCount: Int = 0, // Total bytecode instructions
    val loopCount: Int = 0, // Loops (back edges grouped by loop header)
    val maxLoopNestingDepth: Int = 0, // Deepest loop nesting (0 = no loops)
    val maxStack: Int = 0, // JVM operand stack depth (expression complexity)
    val maxLocals: Int = 0, // Local variable slots (this + params + locals)
    val switchCaseCount: Int = 0 // Switch cases, default branch and tableswitch gaps excluded
)

data class ParsedMethod(
    val name: String,
    val descriptor: String,
    val dependencies: Set<String>, // Internal names from method body
    val invokes: List<Invocation> = emptyList(), // Methods this method calls (the invokes relation)
    val visibility: Visibility = Visibility.PUBLIC, // Method visibility (Phase 10: from ASM)
    val isSynthetic: Boolean = false, // True for synthetic or bridge methods (compiler-generated)
    val isBridge: Boolean = false, // ACC_BRIDGE; such a method is also counted in isSynthetic
    val complexity: ComplexityMetrics = ComplexityMetrics(), // Complexity metrics (Phase 10)
    val isStatic: Boolean = false, // True for static methods
    val shape: BodyShape? = null, // Body shape until the kind is resolved, then dropped
    val kind: MethodKind = MethodKind.OTHER, // Set by MethodKindResolver
    val accessedField: FieldRef? = null, // Field behind a getter or setter (internal names)
    // The accesses relation: every field the method reads or writes; foreign ones are dropped once ATFD is resolved
    val accesses: Set<FieldRef> = emptySet(),
    val foreignDataAccesses: Set<FieldRef> = emptySet(), // Set by ForeignDataResolver (ATFD)
    // Further fields reached through abstract accessors with plain implementations (ATFD Resolved)
    val resolvedAccessorData: Set<FieldRef> = emptySet(),
    val annotations: List<String> = emptyList(), // Annotation descriptors until resolved, then dropped
    val isGenerated: Boolean = false, // Compiler-generated, set by ClassKindResolver (Generated Methods)
    val hasBody: Boolean = true, // False for abstract and native methods
    val enclosingMethod: String? = null, // For a lambda body: name + descriptor of the method that creates it
    val firstLine: Int? = null, // Smallest line number; null without debug info
    val declaringClass: String? = null // Internal name of the class compiled with this method; kept by merges
) {
    /** Names of the fields of the declaring class the method accesses (LCOM4, TCC), in the order of access. */
    val selfFieldAccesses: Set<String>
        get() = accesses.filter { it.owner == declaringClass }.mapTo(LinkedHashSet()) { it.name }

    /** Fields of other classes the method accesses (ATFD), until resolved. */
    val fieldAccesses: Set<FieldRef>
        get() = accesses.filterTo(LinkedHashSet()) { it.owner != declaringClass }
}

/**
 * The `invokes` relation of the member model (`18-DOMAIN.md`): one method calls another, also in another class, with
 * the strength of the dependency. Uses internal class names (com/example/Foo) that will be converted later.
 * A merge renames [fromClass] and [toClass] to the merged classes; the declaring classes stay as compiled.
 */
data class Invocation(
    val fromClass: String, // Internal name: com/example/Foo
    val fromMethod: String, // Signature: "methodName(Ljava/lang/String;)V"
    val toClass: String, // Internal name: com/example/Bar
    val toMethod: String, // Signature: "targetMethod(I)I"
    val type: DependencyType,
    val fromDeclaringClass: String = fromClass, // Class the caller was compiled into
    val toDeclaringClass: String = toClass // Class the bytecode names as the owner of the callee
)

/**
 * Raw field record captured during bytecode parsing (from the ASM FieldVisitor).
 */
data class ParsedField(
    val name: String, // Field name (e.g., "userId")
    val descriptor: String, // JVM type descriptor (e.g., "Ljava/lang/String;")
    val visibility: Visibility = Visibility.PUBLIC, // Field visibility (Phase 10: from ASM)
    val isStatic: Boolean = false, // True if field is static
    val isFinal: Boolean = false, // True if field is final
    val annotations: List<String> = emptyList(), // Annotation descriptors until resolved, then dropped
    val declaringClass: String? = null // Internal name of the class compiled with this field; kept by merges
)

data class InnerClassInfo(
    val outerName: String?, // Null for local/anonymous
    val innerName: String?, // Null for anonymous
    val isAnonymous: Boolean,
    val isLocal: Boolean,
    val visibility: Visibility = Visibility.PUBLIC // Inner class visibility from InnerClasses attribute
)
