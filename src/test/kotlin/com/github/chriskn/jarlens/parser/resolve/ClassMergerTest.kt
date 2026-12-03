package com.github.chriskn.jarlens.parser.resolve

import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.FieldRef
import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.parser.InnerClassInfo
import com.github.chriskn.jarlens.parser.Invocation
import com.github.chriskn.jarlens.parser.ParsedClass
import com.github.chriskn.jarlens.parser.ParsedField
import com.github.chriskn.jarlens.parser.ParsedMethod
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe

class ClassMergerTest : FunSpec({

    test("simple nested class merge combines methods and fields") {
        val parent = ParsedClass(
            name = "com/example/A",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = listOf(
                ParsedMethod(name = "parentMethod", descriptor = "()V", dependencies = emptySet())
            ),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null,
            fields = listOf(
                ParsedField(name = "parentField", descriptor = "I")
            )
        )

        val nested = ParsedClass(
            name = "com/example/A\$B",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = listOf(
                ParsedMethod(name = "nestedMethod", descriptor = "()V", dependencies = emptySet())
            ),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null,
            fields = listOf(
                ParsedField(name = "nestedField", descriptor = "I")
            )
        )

        val result = ClassMerger.mergeNestedClasses(listOf(parent, nested))

        result shouldHaveSize 1
        val merged = result.first()
        merged.name shouldBe "com/example/A"
        merged.methods shouldHaveSize 2
        merged.fields shouldHaveSize 2
        merged.methods.map { it.name } shouldContain "parentMethod"
        merged.methods.map { it.name } shouldContain "nestedMethod"
        merged.fields.map { it.name } shouldContain "parentField"
        merged.fields.map { it.name } shouldContain "nestedField"
    }

    test("companion object merges with parent class") {
        val parent = ParsedClass(
            name = "com/example/Foo",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = listOf(
                ParsedMethod(name = "instanceMethod", descriptor = "()V", dependencies = emptySet())
            ),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null,
            fields = emptyList()
        )

        val companion = ParsedClass(
            name = "com/example/Foo\$Companion",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = listOf(
                ParsedMethod(name = "staticMethod", descriptor = "()V", dependencies = emptySet())
            ),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null,
            fields = listOf(
                ParsedField(name = "constant", descriptor = "I", isStatic = true, isFinal = true)
            )
        )

        val result = ClassMerger.mergeNestedClasses(listOf(parent, companion))

        result shouldHaveSize 1
        val merged = result.first()
        merged.name shouldBe "com/example/Foo"
        merged.methods shouldHaveSize 2
        merged.fields.map { it.name } shouldContain "constant"
    }

    test("multi-level nesting flattens to parent") {
        val parent = ParsedClass(
            name = "com/example/A",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = listOf(
                ParsedMethod(name = "a", descriptor = "()V", dependencies = emptySet())
            ),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )

        val levelOne = ParsedClass(
            name = "com/example/A\$B",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = listOf(
                ParsedMethod(name = "b", descriptor = "()V", dependencies = emptySet())
            ),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )

        val levelTwo = ParsedClass(
            name = "com/example/A\$B\$C",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = listOf(
                ParsedMethod(name = "c", descriptor = "()V", dependencies = emptySet())
            ),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )

        val result = ClassMerger.mergeNestedClasses(listOf(parent, levelOne, levelTwo))

        result shouldHaveSize 1
        val merged = result.first()
        merged.name shouldBe "com/example/A"
        merged.methods shouldHaveSize 3
        merged.methods.map { it.name } shouldContain "a"
        merged.methods.map { it.name } shouldContain "b"
        merged.methods.map { it.name } shouldContain "c"
    }

    test("dependency rewriting maps nested classes to parents") {
        val classA = ParsedClass(
            name = "com/example/A",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = emptyList(),
            dependencies = setOf("com/example/X\$Y"),
            typedDependencies = mapOf("com/example/X\$Y" to DependencyType.DEPENDENCY),
            innerClassInfo = null
        )

        val nestedB = ParsedClass(
            name = "com/example/A\$B",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = emptyList(),
            dependencies = setOf("com/example/X"),
            typedDependencies = mapOf("com/example/X" to DependencyType.DEPENDENCY),
            innerClassInfo = null
        )

        val classX = ParsedClass(
            name = "com/example/X",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = emptyList(),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )

        val nestedY = ParsedClass(
            name = "com/example/X\$Y",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = emptyList(),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )

        val result = ClassMerger.mergeNestedClasses(listOf(classA, nestedB, classX, nestedY))

        result shouldHaveSize 2
        val mergedA = result.first { it.name == "com/example/A" }

        // Both A and A$B depend on X (after rewriting X$Y -> X)
        mergedA.dependencies shouldContain "com/example/X"
        mergedA.dependencies shouldHaveSize 1 // Deduplicated
    }

    test("self-reference becomes internal coupling") {
        val nestedB = ParsedClass(
            name = "com/example/A\$B",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = emptyList(),
            dependencies = setOf("com/example/A\$C"),
            typedDependencies = mapOf("com/example/A\$C" to DependencyType.DEPENDENCY),
            innerClassInfo = null
        )

        val nestedC = ParsedClass(
            name = "com/example/A\$C",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = emptyList(),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )

        val result = ClassMerger.mergeNestedClasses(listOf(nestedB, nestedC))

        result shouldHaveSize 1
        val merged = result.first()

        // A$B -> A$C becomes A -> A (self-reference)
        merged.dependencies shouldContain "com/example/A"
    }

    test("dependency type priority preserves highest priority") {
        val nestedB = ParsedClass(
            name = "com/example/A\$B",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = emptyList(),
            dependencies = setOf("com/example/X"),
            typedDependencies = mapOf("com/example/X" to DependencyType.DEPENDENCY),
            innerClassInfo = null
        )

        val nestedC = ParsedClass(
            name = "com/example/A\$C",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = emptyList(),
            dependencies = setOf("com/example/X"),
            typedDependencies = mapOf("com/example/X" to DependencyType.INHERITANCE),
            innerClassInfo = null
        )

        val classX = ParsedClass(
            name = "com/example/X",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = emptyList(),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )

        val result = ClassMerger.mergeNestedClasses(listOf(nestedB, nestedC, classX))

        val merged = result.first { it.name == "com/example/A" }

        // INHERITANCE (priority 4) should win over DEPENDENCY (priority 1)
        merged.typedDependencies["com/example/X"] shouldBe DependencyType.INHERITANCE
    }

    test("method call graph rewriting updates fromClass and toClass") {
        val parentA = ParsedClass(
            name = "com/example/A",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = emptyList(),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )

        val nestedB = ParsedClass(
            name = "com/example/A\$B",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = listOf(
                ParsedMethod(
                    name = "method1",
                    descriptor = "()V",
                    dependencies = emptySet(),
                    invokes = listOf(
                        Invocation(
                            fromClass = "com/example/A\$B",
                            fromMethod = "method1()V",
                            toClass = "com/example/X\$Y",
                            toMethod = "target()V",
                            type = DependencyType.DEPENDENCY
                        )
                    )
                )
            ),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )

        val classX = ParsedClass(
            name = "com/example/X",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = emptyList(),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )

        val nestedY = ParsedClass(
            name = "com/example/X\$Y",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = emptyList(),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )

        val result = ClassMerger.mergeNestedClasses(listOf(parentA, nestedB, classX, nestedY))

        val merged = result.first { it.name == "com/example/A" }
        val methodCall = merged.methods.first().invokes.first()

        // fromClass: A$B -> A, toClass: X$Y -> X
        methodCall.fromClass shouldBe "com/example/A"
        methodCall.toClass shouldBe "com/example/X"
    }

    test("foreign data and accessed fields follow the nested merge") {
        fun cls(name: String, methods: List<ParsedMethod> = emptyList()) = ParsedClass(
            name = name,
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = methods,
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )
        val nestedB = cls(
            "com/example/A\$B",
            listOf(
                ParsedMethod(
                    name = "getG",
                    descriptor = "()I",
                    dependencies = emptySet(),
                    accessedField = FieldRef("com/example/A\$B", "g"),
                    foreignDataAccesses = setOf(FieldRef("com/example/X\$Y", "f"), FieldRef("com/example/Z", "h"))
                )
            )
        )

        val result = ClassMerger.mergeNestedClasses(
            listOf(cls("com/example/A"), nestedB, cls("com/example/X"), cls("com/example/X\$Y"))
        )

        val method = result.first { it.name == "com/example/A" }.methods.single()
        method.accessedField shouldBe FieldRef("com/example/A", "g")
        method.foreignDataAccesses shouldBe setOf(FieldRef("com/example/X", "f"), FieldRef("com/example/Z", "h"))
    }

    test("accessed fields follow the anonymous merge") {
        val host = ParsedClass(
            name = "com/example/Foo",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = emptyList(),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )
        val anonymous = host.copy(
            name = "com/example/Foo\$1",
            methods = listOf(
                ParsedMethod(
                    name = "getX",
                    descriptor = "()I",
                    dependencies = emptySet(),
                    accessedField = FieldRef("com/example/Foo\$1", "x")
                )
            ),
            innerClassInfo = InnerClassInfo(outerName = null, innerName = null, isAnonymous = true, isLocal = false)
        )

        val result = ClassMerger.mergeAnonymousClasses(listOf(host, anonymous))

        result.single().methods.single().accessedField shouldBe FieldRef("com/example/Foo", "x")
    }

    test("compiler-generated classes merge into parent") {
        val parent = ParsedClass(
            name = "com/example/Foo",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = emptyList(),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )

        val whenMappings = ParsedClass(
            name = "com/example/Foo\$WhenMappings",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = listOf(
                ParsedMethod(name = "<clinit>", descriptor = "()V", dependencies = emptySet())
            ),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )

        val serializer = ParsedClass(
            name = "com/example/Foo\$\$serializer",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = listOf(
                ParsedMethod(name = "serialize", descriptor = "()V", dependencies = emptySet())
            ),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )

        val result = ClassMerger.mergeNestedClasses(listOf(parent, whenMappings, serializer))

        result shouldHaveSize 1
        val merged = result.first()
        merged.name shouldBe "com/example/Foo"
        merged.methods shouldHaveSize 2
    }

    test("empty parent uses first nested as base") {
        // Scenario: No A.class file, only A$B.class and A$C.class
        val nestedB = ParsedClass(
            name = "com/example/A\$B",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = listOf(
                ParsedMethod(name = "methodB", descriptor = "()V", dependencies = emptySet())
            ),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null,
            visibility = Visibility.PUBLIC
        )

        val nestedC = ParsedClass(
            name = "com/example/A\$C",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = listOf(
                ParsedMethod(name = "methodC", descriptor = "()V", dependencies = emptySet())
            ),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null,
            visibility = Visibility.PRIVATE
        )

        val result = ClassMerger.mergeNestedClasses(listOf(nestedB, nestedC))

        result shouldHaveSize 1
        val merged = result.first()

        // Name should be rewritten to parent name
        merged.name shouldBe "com/example/A"
        merged.methods shouldHaveSize 2
        // Should preserve first nested class's properties (A$B used as base)
        merged.visibility shouldBe Visibility.PUBLIC
    }

    test("unrelated classes stay separate") {
        val classA = ParsedClass(
            name = "com/example/A",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = emptyList(),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )

        val classB = ParsedClass(
            name = "com/example/B",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = emptyList(),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )

        val result = ClassMerger.mergeNestedClasses(listOf(classA, classB))

        // Unrelated classes are not merged
        result shouldHaveSize 2
        result.map { it.name } shouldContain "com/example/A"
        result.map { it.name } shouldContain "com/example/B"
    }

    test("preserves parent class metadata") {
        val parent = ParsedClass(
            name = "com/example/Foo",
            superName = "com/example/BaseClass",
            interfaces = listOf("com/example/Interface1", "com/example/Interface2"),
            methods = emptyList(),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null,
            isAbstract = true,
            isInterface = false,
            isEnum = false,
            visibility = Visibility.PUBLIC
        )

        val companion = ParsedClass(
            name = "com/example/Foo\$Companion",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = emptyList(),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null,
            isAbstract = false,
            isInterface = false,
            isEnum = false,
            visibility = Visibility.PUBLIC
        )

        val result = ClassMerger.mergeNestedClasses(listOf(parent, companion))

        val merged = result.first()
        merged.name shouldBe "com/example/Foo"
        merged.superName shouldBe "com/example/BaseClass"
        merged.interfaces shouldHaveSize 2
        merged.isAbstract shouldBe true
        merged.isInterface shouldBe false
        merged.isEnum shouldBe false
        merged.visibility shouldBe Visibility.PUBLIC
    }

    test("anonymous classes merge into parent") {
        val parent = ParsedClass(
            name = "com/example/Foo",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = listOf(
                ParsedMethod(name = "bar", descriptor = "()V", dependencies = emptySet())
            ),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )

        val anonymous = ParsedClass(
            name = "com/example/Foo\$1",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = listOf(
                ParsedMethod(name = "run", descriptor = "()V", dependencies = emptySet())
            ),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = InnerClassInfo(
                outerName = "com/example/Foo",
                innerName = null, // Null means anonymous
                isAnonymous = true,
                isLocal = false
            )
        )

        val result = ClassMerger.mergeAnonymousClasses(listOf(parent, anonymous))

        result shouldHaveSize 1
        val merged = result.first()
        merged.name shouldBe "com/example/Foo"
        merged.methods shouldHaveSize 2
        merged.methods.map { it.name } shouldContain "bar"
        merged.methods.map { it.name } shouldContain "run"
    }

    test("lambda classes merge into parent") {
        val parent = ParsedClass(
            name = "com/example/Bar",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = listOf(
                ParsedMethod(name = "process", descriptor = "()V", dependencies = emptySet())
            ),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )

        val lambda = ParsedClass(
            name = "com/example/Bar\$lambda\$1",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = listOf(
                ParsedMethod(
                    name = "compare",
                    descriptor = "(Ljava/lang/Object;Ljava/lang/Object;)I",
                    dependencies = emptySet()
                )
            ),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = InnerClassInfo(
                outerName = "com/example/Bar",
                innerName = null,
                isAnonymous = true,
                isLocal = false
            )
        )

        val result = ClassMerger.mergeAnonymousClasses(listOf(parent, lambda))

        result shouldHaveSize 1
        val merged = result.first()
        merged.name shouldBe "com/example/Bar"
        merged.methods shouldHaveSize 2
        merged.methods.map { it.name } shouldContain "process"
        merged.methods.map { it.name } shouldContain "compare"
    }

    test("anonymous classes without parent create merged parent") {
        val anonymous = ParsedClass(
            name = "com/example/Baz\$1",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = listOf(
                ParsedMethod(name = "onClick", descriptor = "()V", dependencies = emptySet())
            ),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = InnerClassInfo(
                outerName = "com/example/Baz",
                innerName = null,
                isAnonymous = true,
                isLocal = false
            )
        )

        val result = ClassMerger.mergeAnonymousClasses(listOf(anonymous))

        result shouldHaveSize 1
        val merged = result.first()
        merged.name shouldBe "com/example/Baz" // Renamed to parent
        merged.methods shouldHaveSize 1
        merged.methods.map { it.name } shouldContain "onClick"
    }

    test("non-anonymous classes unchanged by mergeAnonymousClasses") {
        val normal = ParsedClass(
            name = "com/example/Normal",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = emptyList(),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = null
        )

        val companion = ParsedClass(
            name = "com/example/Normal\$Companion",
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = emptyList(),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = InnerClassInfo(
                outerName = "com/example/Normal",
                innerName = "Companion", // Not null
                isAnonymous = false,
                isLocal = false
            )
        )

        val result = ClassMerger.mergeAnonymousClasses(listOf(normal, companion))

        // Companion should NOT be merged (not anonymous)
        result shouldHaveSize 2
        result.map { it.name } shouldContain "com/example/Normal"
        result.map { it.name } shouldContain "com/example/Normal\$Companion"
    }
})
