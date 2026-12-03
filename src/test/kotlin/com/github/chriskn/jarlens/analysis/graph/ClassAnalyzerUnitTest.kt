package com.github.chriskn.jarlens.analysis.graph

import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.parser.Invocation
import com.github.chriskn.jarlens.testdata.aClass
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class ClassAnalyzerUnitTest : FunSpec({
    val analyzer = ClassAnalyzer()

    context("Method call graph building") {
        test("enrichWithMethodCalls creates bidirectional call relationships") {
            val method1 = Method("method1", "()V", emptySet(), emptySet())
            val method2 = Method("method2", "()V", emptySet(), emptySet())

            val class1 = aClass(
                name = "com.example.ClassA",
                methods = listOf(method1, method2),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            val pkg = Package("com.example", listOf(class1))

            val invokes = listOf(
                Invocation(
                    fromClass = "com/example/ClassA",
                    fromMethod = "method1()V",
                    toClass = "com/example/ClassA",
                    toMethod = "method2()V",
                    type = DependencyType.DEPENDENCY
                )
            )

            val enriched = analyzer.enrichWithMethodCalls(listOf(pkg), invokes)

            val enrichedClass = enriched.first().classes.first()
            val enrichedMethod1 = enrichedClass.methods.find { it.name == "method1" }!!
            val enrichedMethod2 = enrichedClass.methods.find { it.name == "method2" }!!

            // method1 should have outgoing call to method2
            enrichedMethod1.outgoingCalls.size shouldBe 1
            enrichedMethod1.outgoingCalls.first().toMethod shouldBe "method2()V"

            // method2 should have incoming call from method1
            enrichedMethod2.incomingCalls.size shouldBe 1
            enrichedMethod2.incomingCalls.first().fromMethod shouldBe "method1()V"
        }

        test("filters out calls to external methods not in JAR") {
            val method1 = Method("method1", "()V", emptySet())

            val class1 = aClass(
                name = "com.example.ClassA",
                methods = listOf(method1),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            val pkg = Package("com.example", listOf(class1))

            val invokes = listOf(
                // Call to external method (not in the package list)
                Invocation(
                    fromClass = "com/example/ClassA",
                    fromMethod = "method1()V",
                    toClass = "java/lang/String",
                    toMethod = "toString()Ljava/lang/String;",
                    type = DependencyType.DEPENDENCY
                )
            )

            val enriched = analyzer.enrichWithMethodCalls(listOf(pkg), invokes)

            val enrichedClass = enriched.first().classes.first()
            val enrichedMethod1 = enrichedClass.methods.first()

            // External call should be filtered out
            enrichedMethod1.outgoingCalls shouldBe emptySet()
        }

        test("filters out self-calls (method calling itself)") {
            val method1 = Method("recursive", "()V", emptySet())

            val class1 = aClass(
                name = "com.example.ClassA",
                methods = listOf(method1),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            val pkg = Package("com.example", listOf(class1))

            val invokes = listOf(
                // Self-call (recursive)
                Invocation(
                    fromClass = "com/example/ClassA",
                    fromMethod = "recursive()V",
                    toClass = "com/example/ClassA",
                    toMethod = "recursive()V",
                    type = DependencyType.DEPENDENCY
                )
            )

            val enriched = analyzer.enrichWithMethodCalls(listOf(pkg), invokes)

            val enrichedClass = enriched.first().classes.first()
            val enrichedMethod1 = enrichedClass.methods.first()

            // Self-call should be filtered out
            enrichedMethod1.outgoingCalls shouldBe emptySet()
            enrichedMethod1.incomingCalls shouldBe emptySet()
        }

        test("handles methods with no calls") {
            val method1 = Method("isolated", "()V", emptySet())

            val class1 = aClass(
                name = "com.example.ClassA",
                methods = listOf(method1),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            val pkg = Package("com.example", listOf(class1))

            val enriched = analyzer.enrichWithMethodCalls(listOf(pkg), emptyList())

            val enrichedClass = enriched.first().classes.first()
            val enrichedMethod1 = enrichedClass.methods.first()

            enrichedMethod1.outgoingCalls shouldBe emptySet()
            enrichedMethod1.incomingCalls shouldBe emptySet()
        }

        test("handles calls between different classes") {
            val method1 = Method("caller", "()V", emptySet())
            val method2 = Method("callee", "()V", emptySet())

            val class1 = aClass(
                name = "com.example.ClassA",
                methods = listOf(method1),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            val class2 = aClass(
                name = "com.example.ClassB",
                methods = listOf(method2),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            val pkg = Package("com.example", listOf(class1, class2))

            val invokes = listOf(
                Invocation(
                    fromClass = "com/example/ClassA",
                    fromMethod = "caller()V",
                    toClass = "com/example/ClassB",
                    toMethod = "callee()V",
                    type = DependencyType.DEPENDENCY
                )
            )

            val enriched = analyzer.enrichWithMethodCalls(listOf(pkg), invokes)

            val enrichedClassA = enriched.first().classes.find { it.name == "com.example.ClassA" }!!
            val enrichedClassB = enriched.first().classes.find { it.name == "com.example.ClassB" }!!

            val methodCaller = enrichedClassA.methods.first()
            val methodCallee = enrichedClassB.methods.first()

            // Verify bidirectional relationship
            methodCaller.outgoingCalls.size shouldBe 1
            methodCaller.outgoingCalls.first().toClass shouldBe "com.example.ClassB"

            methodCallee.incomingCalls.size shouldBe 1
            methodCallee.incomingCalls.first().fromClass shouldBe "com.example.ClassA"
        }

        test("handles multiple packages") {
            val method1 = Method("method1", "()V", emptySet())
            val method2 = Method("method2", "()V", emptySet())

            val class1 = aClass(
                name = "com.pkg1.ClassA",
                methods = listOf(method1),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            val class2 = aClass(
                name = "com.pkg2.ClassB",
                methods = listOf(method2),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            val pkg1 = Package("com.pkg1", listOf(class1))
            val pkg2 = Package("com.pkg2", listOf(class2))

            val invokes = listOf(
                Invocation(
                    fromClass = "com/pkg1/ClassA",
                    fromMethod = "method1()V",
                    toClass = "com/pkg2/ClassB",
                    toMethod = "method2()V",
                    type = DependencyType.DEPENDENCY
                )
            )

            val enriched = analyzer.enrichWithMethodCalls(listOf(pkg1, pkg2), invokes)

            enriched.size shouldBe 2
            val enrichedPkg1 = enriched.find { it.name == "com.pkg1" }!!
            val enrichedPkg2 = enriched.find { it.name == "com.pkg2" }!!

            val methodInPkg1 = enrichedPkg1.classes.first().methods.first()
            val methodInPkg2 = enrichedPkg2.classes.first().methods.first()

            methodInPkg1.outgoingCalls.size shouldBe 1
            methodInPkg2.incomingCalls.size shouldBe 1
        }

        test("preserves method descriptor format") {
            val method1 = Method("complexMethod", "(Ljava/lang/String;I)Z", emptySet())

            val class1 = aClass(
                name = "com.example.ClassA",
                methods = listOf(method1),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            val pkg = Package("com.example", listOf(class1))

            val enriched = analyzer.enrichWithMethodCalls(listOf(pkg), emptyList())

            val enrichedMethod = enriched.first().classes.first().methods.first()
            enrichedMethod.descriptor shouldBe "(Ljava/lang/String;I)Z"
        }

        test("handles calls with different dependency types") {
            val method1 = Method("caller", "()V", emptySet())
            val method2 = Method("callee", "()V", emptySet())

            val class1 = aClass(
                name = "com.example.ClassA",
                methods = listOf(method1),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            val class2 = aClass(
                name = "com.example.ClassB",
                methods = listOf(method2),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            val pkg = Package("com.example", listOf(class1, class2))

            val invokes = listOf(
                Invocation(
                    fromClass = "com/example/ClassA",
                    fromMethod = "caller()V",
                    toClass = "com/example/ClassB",
                    toMethod = "callee()V",
                    type = DependencyType.DEPENDENCY
                )
            )

            val enriched = analyzer.enrichWithMethodCalls(listOf(pkg), invokes)

            val enrichedClass = enriched.first().classes.find { it.name == "com.example.ClassA" }!!
            val callerMethod = enrichedClass.methods.find { it.name == "caller" }!!

            callerMethod.outgoingCalls.size shouldBe 1
            callerMethod.outgoingCalls.first().type shouldBe DependencyType.DEPENDENCY
        }
    }
})
