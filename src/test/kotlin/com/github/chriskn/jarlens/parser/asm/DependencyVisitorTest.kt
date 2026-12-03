package com.github.chriskn.jarlens.parser.asm

import com.github.chriskn.jarlens.model.code.FieldRef
import com.github.chriskn.jarlens.parser.BodyShape
import com.github.chriskn.jarlens.parser.ShapeInsn
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.objectweb.asm.Handle
import org.objectweb.asm.Label
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type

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
            visitor.invokes shouldBe emptyList()
        }
    }

    context("field access to other classes (ATFD)") {
        listOf(Opcodes.GETFIELD, Opcodes.GETSTATIC, Opcodes.PUTFIELD, Opcodes.PUTSTATIC).forEach { opcode ->
            test("records opcode $opcode on another class") {
                val visitor = DependencyVisitor("com/example/Foo", "bar()V")

                visitor.visitFieldInsn(opcode, "com/example/Other", "count", "I")

                visitor.fieldAccesses shouldBe setOf(FieldRef("com/example/Other", "count"))
            }
        }

        test("does not record access to the own class, which LCOM4 records") {
            val visitor = DependencyVisitor("com/example/Foo", "bar()V")

            visitor.visitFieldInsn(Opcodes.GETFIELD, "com/example/Foo", "x", "I")

            visitor.fieldAccesses shouldBe emptySet()
            visitor.selfFieldAccesses shouldBe setOf("x")
        }

        test("records each field once") {
            val visitor = DependencyVisitor("com/example/Foo", "bar()V")

            visitor.visitFieldInsn(Opcodes.GETFIELD, "com/example/Other", "count", "I")
            visitor.visitFieldInsn(Opcodes.PUTFIELD, "com/example/Other", "count", "I")

            visitor.fieldAccesses shouldBe setOf(FieldRef("com/example/Other", "count"))
        }
    }

    context("body shape") {
        val intrinsics = "kotlin/jvm/internal/Intrinsics"
        val checkDescriptor = "(Ljava/lang/Object;Ljava/lang/String;)V"

        fun visitor() = DependencyVisitor("com/example/Foo", "bar()V")

        test("a method without code has an empty shape") {
            visitor().shape shouldBe BodyShape.EMPTY
        }

        test("records opcodes with their operands") {
            val v = visitor()
            v.visitVarInsn(Opcodes.ALOAD, 0)
            v.visitFieldInsn(Opcodes.GETFIELD, "com/example/Foo", "x", "I")
            v.visitInsn(Opcodes.IRETURN)

            v.shape.insns shouldBe listOf(
                ShapeInsn(Opcodes.ALOAD, varIndex = 0),
                ShapeInsn(Opcodes.GETFIELD, "com/example/Foo", "x", "I"),
                ShapeInsn(Opcodes.IRETURN)
            )
        }

        test("records method calls and type instructions") {
            val v = visitor()
            v.visitTypeInsn(Opcodes.NEW, "com/example/Bar")
            v.visitMethodInsn(Opcodes.INVOKESPECIAL, "com/example/Bar", "<init>", "()V", false)

            v.shape.insns shouldBe listOf(
                ShapeInsn(Opcodes.NEW, "com/example/Bar"),
                ShapeInsn(Opcodes.INVOKESPECIAL, "com/example/Bar", "<init>", "()V")
            )
        }

        test("records jumps, as the lateinit shape needs them") {
            val v = visitor()
            v.visitJumpInsn(Opcodes.IFNULL, Label())

            v.shape.insns shouldBe listOf(ShapeInsn(Opcodes.IFNULL))
        }

        listOf("checkNotNullParameter", "checkParameterIsNotNull").forEach { check ->
            test("drops the Kotlin parameter check $check but still counts its instructions") {
                val v = visitor()
                v.visitVarInsn(Opcodes.ALOAD, 1)
                v.visitLdcInsn("<set-?>")
                v.visitMethodInsn(Opcodes.INVOKESTATIC, intrinsics, check, checkDescriptor, false)
                v.visitInsn(Opcodes.RETURN)

                v.shape.insns shouldBe listOf(ShapeInsn(Opcodes.RETURN))
                v.complexity.instructionCount shouldBe 4
            }
        }

        test("other Intrinsics calls are kept") {
            val v = visitor()
            v.visitLdcInsn("x")
            v.visitMethodInsn(
                Opcodes.INVOKESTATIC,
                intrinsics,
                "throwUninitializedPropertyAccessException",
                "(Ljava/lang/String;)V",
                false
            )

            v.shape.insns.size shouldBe 2
        }

        test("a body of the maximum length is kept") {
            val v = visitor()
            repeat(BodyShape.MAX_INSNS) { v.visitInsn(Opcodes.NOP) }

            v.shape.isSimple shouldBe true
            v.shape.insns.size shouldBe BodyShape.MAX_INSNS
        }

        test("a longer body overflows and keeps no instructions") {
            val v = visitor()
            repeat(BodyShape.MAX_INSNS + 1) { v.visitInsn(Opcodes.NOP) }

            v.shape shouldBe BodyShape.NOT_SIMPLE
        }

        test("the cap counts instructions after the parameter checks are dropped") {
            val v = visitor()
            repeat(BodyShape.MAX_INSNS) { v.visitInsn(Opcodes.NOP) }
            v.visitVarInsn(Opcodes.ALOAD, 1)
            v.visitLdcInsn("p")
            v.visitMethodInsn(Opcodes.INVOKESTATIC, intrinsics, "checkNotNullParameter", checkDescriptor, false)

            v.shape.isSimple shouldBe true
        }

        test("a switch marks the shape as not simple") {
            val v = visitor()
            val label = Label()
            v.visitTableSwitchInsn(0, 1, label, label, label)

            v.shape shouldBe BodyShape.NOT_SIMPLE
        }

        test("an exception handler marks the shape as not simple") {
            val v = visitor()
            val label = Label()
            v.visitTryCatchBlock(label, label, label, "java/lang/Exception")

            v.shape shouldBe BodyShape.NOT_SIMPLE
        }
    }

    context("lambda bodies and line numbers") {
        val metafactory = Handle(
            Opcodes.H_INVOKESTATIC,
            "java/lang/invoke/LambdaMetafactory",
            "metafactory",
            "(Ljava/lang/invoke/MethodHandles\$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;" +
                "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)" +
                "Ljava/lang/invoke/CallSite;",
            false
        )

        fun DependencyVisitor.lambdaSite(owner: String, name: String) = visitInvokeDynamicInsn(
            "run",
            "()Ljava/lang/Runnable;",
            metafactory,
            Type.getType("()V"),
            Handle(Opcodes.H_INVOKESTATIC, owner, name, "()V", false),
            Type.getType("()V")
        )

        test("records the lambda bodies of its own class that an invokedynamic refers to") {
            val v = DependencyVisitor("com/example/Foo", "run()V")
            v.lambdaSite("com/example/Foo", "lambda\$run\$0")
            v.lambdaSite("com/example/Foo", "run\$lambda\$1")

            v.lambdaBodies shouldBe setOf("lambda\$run\$0()V", "run\$lambda\$1()V")
        }

        test("method references and lambdas of other classes are not recorded") {
            val v = DependencyVisitor("com/example/Foo", "run()V")
            v.lambdaSite("com/example/Foo", "helper")
            v.lambdaSite("com/example/Bar", "lambda\$go\$0")

            v.lambdaBodies shouldBe emptySet()
        }

        test("the first line is the smallest line number of the method") {
            val v = DependencyVisitor("com/example/Foo", "run()V")
            v.visitLineNumber(12, Label())
            v.visitLineNumber(10, Label())
            v.visitLineNumber(240, Label()) // inlined Kotlin code is mapped behind the end of the file

            v.firstLine shouldBe 10
        }

        test("no line numbers without debug info") {
            DependencyVisitor("com/example/Foo", "run()V").firstLine shouldBe null
        }
    }
})
