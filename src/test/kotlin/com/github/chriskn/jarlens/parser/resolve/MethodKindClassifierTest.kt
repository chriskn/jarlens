package com.github.chriskn.jarlens.parser.resolve

import com.github.chriskn.jarlens.model.code.FieldRef
import com.github.chriskn.jarlens.model.code.MethodKind
import com.github.chriskn.jarlens.parser.BodyShape
import com.github.chriskn.jarlens.parser.ShapeInsn
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.objectweb.asm.Opcodes.ACONST_NULL
import org.objectweb.asm.Opcodes.ALOAD
import org.objectweb.asm.Opcodes.ARETURN
import org.objectweb.asm.Opcodes.CHECKCAST
import org.objectweb.asm.Opcodes.DUP
import org.objectweb.asm.Opcodes.GETFIELD
import org.objectweb.asm.Opcodes.GETSTATIC
import org.objectweb.asm.Opcodes.IFNULL
import org.objectweb.asm.Opcodes.ILOAD
import org.objectweb.asm.Opcodes.INVOKEINTERFACE
import org.objectweb.asm.Opcodes.INVOKESPECIAL
import org.objectweb.asm.Opcodes.INVOKESTATIC
import org.objectweb.asm.Opcodes.INVOKEVIRTUAL
import org.objectweb.asm.Opcodes.IRETURN
import org.objectweb.asm.Opcodes.LDC
import org.objectweb.asm.Opcodes.NEW
import org.objectweb.asm.Opcodes.POP
import org.objectweb.asm.Opcodes.PUTFIELD
import org.objectweb.asm.Opcodes.PUTSTATIC
import org.objectweb.asm.Opcodes.RETURN

private const val FOO = "p/Foo"
private const val COMPANION = "p/Foo\$Companion"
private const val SVC = "p/Svc"
private const val INTRINSICS = "kotlin/jvm/internal/Intrinsics"
private const val STR = "Ljava/lang/String;"

private fun insn(opcode: Int, owner: String = "", name: String = "", descriptor: String = "", varIndex: Int = -1) =
    ShapeInsn(opcode, owner, name, descriptor, varIndex)

private fun aload(n: Int) = insn(ALOAD, varIndex = n)
private fun iload(n: Int) = insn(ILOAD, varIndex = n)
private fun getfield(owner: String, name: String, desc: String) = insn(GETFIELD, owner, name, desc)
private fun putfield(owner: String, name: String, desc: String) = insn(PUTFIELD, owner, name, desc)
private fun getstatic(owner: String, name: String, desc: String) = insn(GETSTATIC, owner, name, desc)
private fun putstatic(owner: String, name: String, desc: String) = insn(PUTSTATIC, owner, name, desc)
private fun invokestatic(owner: String, name: String, desc: String) = insn(INVOKESTATIC, owner, name, desc)
private fun invokevirtual(owner: String, name: String, desc: String) = insn(INVOKEVIRTUAL, owner, name, desc)
private fun invokeinterface(owner: String, name: String, desc: String) = insn(INVOKEINTERFACE, owner, name, desc)
private fun invokespecial(owner: String, name: String, desc: String) = insn(INVOKESPECIAL, owner, name, desc)
private val areturn = insn(ARETURN)
private val ireturn = insn(IRETURN)
private val vreturn = insn(RETURN)
private val dup = insn(DUP)
private val pop = insn(POP)
private val aconstNull = insn(ACONST_NULL)
private val ldc = insn(LDC, name = "x")
private fun new(type: String) = insn(NEW, type)
private fun checkcast(type: String) = insn(CHECKCAST, type)
private val ifnull = insn(IFNULL)
private val lateinitThrow = invokestatic(
    INTRINSICS,
    "throwUninitializedPropertyAccessException",
    "(Ljava/lang/String;)V"
)

private fun shape(vararg insns: ShapeInsn, simple: Boolean = true) = BodyShape(insns.toList(), simple)

private class TestContext(
    override val ownTypes: Set<String> = setOf(FOO),
    private val jarTypes: Set<String> = setOf(FOO, SVC),
    private val accessors: Map<String, FieldRef> = emptyMap()
) : KindContext {
    override fun isInJar(owner: String) = owner in jarTypes
    override fun syntheticFieldAccessor(owner: String, method: String) = accessors["$owner.$method"]
}

private data class Case(
    val label: String,
    val name: String,
    val descriptor: String,
    val shape: BodyShape,
    val kind: MethodKind,
    val field: FieldRef? = null,
    val isStatic: Boolean = false,
    val context: KindContext = TestContext()
)

private val companionContext = TestContext(
    ownTypes = setOf(COMPANION, FOO),
    accessors = mapOf(
        "$FOO.access\$getX\$cp()I" to FieldRef(FOO, "x"),
        "$FOO.access\$setX\$cp(I)V" to FieldRef(FOO, "x")
    )
)

private val xField = FieldRef(FOO, "x")

private val cases = listOf(
    // Constructor
    Case(
        "constructor",
        "<init>",
        "()V",
        shape(aload(0), invokespecial("java/lang/Object", "<init>", "()V"), vreturn),
        MethodKind.CONSTRUCTOR
    ),

    // Getter
    Case("java getter", "getX", "()I", shape(aload(0), getfield(FOO, "x", "I"), ireturn), MethodKind.GETTER, xField),
    Case(
        "java reference getter",
        "getName",
        "()$STR",
        shape(aload(0), getfield(FOO, "name", STR), areturn),
        MethodKind.GETTER,
        FieldRef(FOO, "name")
    ),
    Case("kotlin object getter", "getX", "()I", shape(getstatic(FOO, "x", "I"), ireturn), MethodKind.GETTER, xField),
    Case(
        "java static getter",
        "getX",
        "()I",
        shape(getstatic(FOO, "x", "I"), ireturn),
        MethodKind.GETTER,
        xField,
        isStatic = true
    ),
    Case(
        "kotlin companion getter",
        "getX",
        "()I",
        shape(invokestatic(FOO, "access\$getX\$cp", "()I"), ireturn),
        MethodKind.GETTER,
        xField,
        context = companionContext
    ),
    Case(
        "kotlin lateinit getter",
        "getName",
        "()$STR",
        shape(aload(0), getfield(FOO, "name", STR), dup, ifnull, areturn, pop, ldc, lateinitThrow, aconstNull, areturn),
        MethodKind.GETTER,
        FieldRef(FOO, "name")
    ),
    Case(
        "kotlin top-level lateinit getter",
        "getName",
        "()$STR",
        shape(getstatic(FOO, "name", STR), dup, ifnull, areturn, pop, ldc, lateinitThrow, aconstNull, areturn),
        MethodKind.GETTER,
        FieldRef(FOO, "name"),
        isStatic = true
    ),
    Case(
        "getter of a foreign field",
        "getX",
        "()I",
        shape(aload(0), getfield("p/Other", "x", "I"), ireturn),
        MethodKind.OTHER
    ),
    Case(
        "getter with a side effect",
        "getX",
        "()I",
        shape(aload(0), getfield(FOO, "x", "I"), invokestatic("p/Log", "log", "()V"), ireturn),
        MethodKind.OTHER
    ),
    Case(
        "getter with logic (jump, not lateinit)",
        "getX",
        "()I",
        shape(aload(0), getfield(FOO, "x", "I"), ifnull, ireturn),
        MethodKind.OTHER
    ),
    Case(
        "getter with a parameter",
        "getX",
        "(I)I",
        shape(aload(0), getfield(FOO, "x", "I"), ireturn),
        MethodKind.OTHER
    ),
    Case(
        "getter with an unknown accessor",
        "getX",
        "()I",
        shape(invokestatic(FOO, "access\$getX\$cp", "()I"), ireturn),
        MethodKind.OTHER
    ),
    Case(
        "overflowed body is never a getter",
        "getX",
        "()I",
        BodyShape(emptyList(), isSimple = false),
        MethodKind.OTHER
    ),
    Case(
        "kotlin by-lazy getter",
        "getX",
        "()I",
        shape(
            aload(0),
            getfield(FOO, "x\$delegate", "Lkotlin/Lazy;"),
            insn(Int.MIN_VALUE),
            invokeinterface("kotlin/Lazy", "getValue", "()Ljava/lang/Object;"),
            checkcast("java/lang/Integer"),
            areturn
        ),
        MethodKind.OTHER
    ),

    // Setter
    Case(
        "java setter",
        "setX",
        "(I)V",
        shape(aload(0), iload(1), putfield(FOO, "x", "I"), vreturn),
        MethodKind.SETTER,
        xField
    ),
    Case(
        "kotlin setter, parameter check already dropped",
        "setName",
        "($STR)V",
        shape(aload(0), aload(1), putfield(FOO, "name", STR), vreturn),
        MethodKind.SETTER,
        FieldRef(FOO, "name")
    ),
    Case(
        "kotlin object setter",
        "setX",
        "(I)V",
        shape(iload(1), putstatic(FOO, "x", "I"), vreturn),
        MethodKind.SETTER,
        xField
    ),
    Case(
        "java static setter",
        "setX",
        "(I)V",
        shape(iload(0), putstatic(FOO, "x", "I"), vreturn),
        MethodKind.SETTER,
        xField,
        isStatic = true
    ),
    Case(
        "kotlin companion setter",
        "setX",
        "(I)V",
        shape(iload(1), invokestatic(FOO, "access\$setX\$cp", "(I)V"), vreturn),
        MethodKind.SETTER,
        xField,
        context = companionContext
    ),
    Case(
        "fluent setter",
        "setX",
        "(I)LFoo;",
        shape(aload(0), iload(1), putfield(FOO, "x", "I"), aload(0), areturn),
        MethodKind.OTHER
    ),
    Case(
        "validating setter",
        "setX",
        "(I)V",
        shape(iload(1), ifnull, aload(0), iload(1), putfield(FOO, "x", "I"), vreturn),
        MethodKind.OTHER
    ),
    Case(
        "setter storing another parameter slot",
        "setX",
        "(II)V",
        shape(aload(0), iload(2), putfield(FOO, "x", "I"), vreturn),
        MethodKind.OTHER
    ),
    Case(
        "setter of a foreign field",
        "setX",
        "(I)V",
        shape(aload(0), iload(1), putfield("p/Other", "x", "I"), vreturn),
        MethodKind.OTHER
    ),

    // Factory
    Case(
        "java factory",
        "circle",
        "()Lp/Shape;",
        shape(new("p/Circle"), dup, invokespecial("p/Circle", "<init>", "()V"), areturn),
        MethodKind.FACTORY,
        isStatic = true
    ),
    Case(
        "factory with arguments and checkcast",
        "circle",
        "(I)Lp/Shape;",
        shape(
            new("p/Circle"),
            dup,
            iload(0),
            getstatic(FOO, "x", "I"),
            invokespecial("p/Circle", "<init>", "(II)V"),
            checkcast("p/Shape"),
            areturn
        ),
        MethodKind.FACTORY,
        isStatic = true
    ),
    Case(
        "java static Foo of() creates an own type",
        "of",
        "()Lp/Foo;",
        shape(new(FOO), dup, invokespecial(FOO, "<init>", "()V"), areturn),
        MethodKind.OTHER,
        isStatic = true
    ),
    Case(
        "kotlin companion create() creates the outer class",
        "create",
        "()Lp/Foo;",
        shape(new(FOO), dup, invokespecial(FOO, "<init>", "()V"), areturn),
        MethodKind.OTHER,
        context = companionContext
    ),
    Case(
        "creation with a call in the arguments",
        "make",
        "()Lp/Shape;",
        shape(
            new("p/Circle"),
            dup,
            invokestatic("p/Util", "radius", "()I"),
            invokespecial("p/Circle", "<init>", "(I)V"),
            areturn
        ),
        MethodKind.OTHER,
        isStatic = true
    ),

    // Delegate
    Case(
        "java forwarding method",
        "run",
        "(I)I",
        shape(aload(0), getfield(FOO, "svc", "Lp/Svc;"), iload(1), invokeinterface(SVC, "run", "(I)I"), ireturn),
        MethodKind.DELEGATE
    ),
    Case(
        "kotlin class delegation",
        "run",
        "($STR)$STR",
        shape(aload(0), getfield(FOO, "svc", "Lp/Svc;"), aload(1), invokeinterface(SVC, "run", "($STR)$STR"), areturn),
        MethodKind.DELEGATE
    ),
    Case(
        "delegate on a parameter receiver",
        "run",
        "(Lp/Svc;)V",
        shape(aload(1), invokeinterface(SVC, "go", "()V"), vreturn),
        MethodKind.DELEGATE
    ),
    Case(
        "delegate with checkcast",
        "get",
        "()Lp/Other;",
        shape(
            aload(0),
            getfield(FOO, "svc", "Lp/Svc;"),
            invokeinterface(SVC, "get", "()Ljava/lang/Object;"),
            checkcast("p/Other"),
            areturn
        ),
        MethodKind.DELEGATE
    ),
    Case(
        "delegate with a dropped result",
        "go",
        "()V",
        shape(aload(0), getfield(FOO, "svc", "Lp/Svc;"), invokevirtual(SVC, "go", "()I"), pop, vreturn),
        MethodKind.DELEGATE
    ),
    Case(
        "delegate on a static field",
        "run",
        "()I",
        shape(getstatic(FOO, "svc", "Lp/Svc;"), invokevirtual(SVC, "run", "()I"), ireturn),
        MethodKind.DELEGATE,
        isStatic = true
    ),
    Case(
        "call into the JDK is not a delegate",
        "trimmed",
        "()$STR",
        shape(aload(0), getfield(FOO, "name", STR), invokevirtual("java/lang/String", "trim", "()$STR"), areturn),
        MethodKind.OTHER
    ),
    Case(
        "static utility call is not a delegate",
        "items",
        "()Ljava/util/List;",
        shape(
            getstatic(FOO, "items", "Ljava/util/List;"),
            invokestatic("java/util/Collections", "unmodifiableList", "(Ljava/util/List;)Ljava/util/List;"),
            areturn
        ),
        MethodKind.OTHER,
        isStatic = true
    ),
    Case(
        "static call into the JAR is not a delegate",
        "run",
        "()I",
        shape(invokestatic(SVC, "run", "()I"), ireturn),
        MethodKind.OTHER,
        isStatic = true
    ),
    Case(
        "call on this is not a delegate",
        "run",
        "()I",
        shape(aload(0), invokevirtual(SVC, "run", "()I"), ireturn),
        MethodKind.OTHER
    ),
    Case(
        "call on an own type is not a delegate",
        "run",
        "()I",
        shape(aload(0), getfield(FOO, "self", "Lp/Foo;"), invokevirtual(FOO, "run", "()I"), ireturn),
        MethodKind.OTHER
    ),
    Case(
        "two calls are not a delegate",
        "run",
        "()I",
        shape(
            aload(0),
            getfield(FOO, "svc", "Lp/Svc;"),
            invokeinterface(SVC, "a", "()Lp/Svc;"),
            invokeinterface(SVC, "b", "()I"),
            ireturn
        ),
        MethodKind.OTHER
    ),

    // Precedence
    Case(
        "lambda body shaped like a getter",
        "lambda\$getX\$0",
        "()I",
        shape(getstatic(FOO, "x", "I"), ireturn),
        MethodKind.OTHER,
        isStatic = true
    ),
    Case(
        "kotlin lambda body shaped like a getter",
        "getX\$lambda\$0",
        "()I",
        shape(getstatic(FOO, "x", "I"), ireturn),
        MethodKind.OTHER,
        isStatic = true
    ),
    Case(
        "static initializer",
        "<clinit>",
        "()V",
        shape(getstatic(FOO, "x", "I"), putstatic(FOO, "y", "I"), vreturn),
        MethodKind.OTHER,
        isStatic = true
    ),
    Case("method without a body", "getX", "()I", BodyShape.EMPTY, MethodKind.OTHER)
)

class MethodKindClassifierTest : FunSpec({

    context("classification by bytecode shape") {
        cases.forEach { case ->
            test(case.label) {
                val result = MethodKindClassifier.classify(
                    name = case.name,
                    descriptor = case.descriptor,
                    isStatic = case.isStatic,
                    isSynthetic = false,
                    shape = case.shape,
                    context = case.context
                )
                result.kind shouldBe case.kind
                result.accessedField shouldBe case.field
            }
        }
    }

    context("synthetic methods") {
        test("a synthetic method is never classified") {
            val result = MethodKindClassifier.classify(
                "getX",
                "()I",
                isStatic = true,
                isSynthetic = true,
                shape = shape(getstatic(FOO, "x", "I"), ireturn),
                context = TestContext()
            )
            result.kind shouldBe MethodKind.OTHER
        }

        test("a synthetic static getter accessor reveals its field") {
            val field = MethodKindClassifier.syntheticAccessorField(
                "()I",
                isStatic = true,
                shape = shape(getstatic(FOO, "x", "I"), ireturn)
            )
            field shouldBe xField
        }

        test("a synthetic static setter accessor reveals its field") {
            val field = MethodKindClassifier.syntheticAccessorField(
                "(I)V",
                isStatic = true,
                shape = shape(iload(0), putstatic(FOO, "x", "I"), vreturn)
            )
            field shouldBe xField
        }

        test("a synthetic method with another body is not an accessor") {
            val field = MethodKindClassifier.syntheticAccessorField(
                "()I",
                isStatic = true,
                shape = shape(aload(0), getfield(FOO, "x", "I"), ireturn)
            )
            field shouldBe null
        }
    }
})
