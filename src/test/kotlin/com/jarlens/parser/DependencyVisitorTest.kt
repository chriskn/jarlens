package com.jarlens.parser

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.objectweb.asm.Opcodes

class DependencyVisitorTest : FunSpec({

    context("maxStack and maxLocals") {
        test("maxStack defaults to 0 before visitMaxs is called") {
            val visitor = DependencyVisitor("com/example/Foo", "bar()V")
            visitor.complexity.maxStack shouldBe 0
        }

        test("maxLocals defaults to 0 before visitMaxs is called") {
            val visitor = DependencyVisitor("com/example/Foo", "bar()V")
            visitor.complexity.maxLocals shouldBe 0
        }

        test("visitMaxs captures maxStack") {
            val visitor = DependencyVisitor("com/example/Foo", "bar()V")
            visitor.visitMaxs(4, 2)
            visitor.complexity.maxStack shouldBe 4
        }

        test("visitMaxs captures maxLocals") {
            val visitor = DependencyVisitor("com/example/Foo", "bar()V")
            visitor.visitMaxs(4, 2)
            visitor.complexity.maxLocals shouldBe 2
        }

        test("captures maxStack and maxLocals independently") {
            val visitor = DependencyVisitor("com/example/Foo", "bar(I)V")
            visitor.visitMaxs(3, 5)
            visitor.complexity.maxStack shouldBe 3
            visitor.complexity.maxLocals shouldBe 5
        }
    }

    context("field access (B19)") {
        test("field access to another class is a dependency, not a method call") {
            val visitor = DependencyVisitor("com/example/Foo", "bar()V")

            visitor.visitFieldInsn(Opcodes.GETFIELD, "com/example/Other", "count", "I")

            visitor.dependencies shouldBe setOf("com/example/Other")
            visitor.methodCalls shouldBe emptyList()
        }
    }
})
