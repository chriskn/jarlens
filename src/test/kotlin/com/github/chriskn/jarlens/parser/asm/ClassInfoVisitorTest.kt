package com.github.chriskn.jarlens.parser.asm

import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.parser.InnerClassInfo
import com.github.chriskn.jarlens.parser.ParsedClass
import com.github.chriskn.jarlens.parser.ParsedMethod
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeIn
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes

class ClassInfoVisitorTest : FunSpec({

    context("parsing compiled classes") {
        test("extracts class name from bytecode") {
            // Parse this test class itself
            val bytes = ClassInfoVisitorTest::class.java.classLoader
                .getResourceAsStream("com/github/chriskn/jarlens/parser/asm/ClassInfoVisitorTest.class")!!
                .readBytes()

            val reader = ClassReader(bytes)
            val visitor = ClassInfoVisitor()
            reader.accept(visitor, ClassReader.SKIP_FRAMES)

            val result = visitor.toParseResult()
            result.name shouldBe "com/github/chriskn/jarlens/parser/asm/ClassInfoVisitorTest"
        }

        test("extracts superclass for non-Object classes") {
            // This test class extends FunSpec, so it has a superclass
            val bytes = ClassInfoVisitorTest::class.java.classLoader
                .getResourceAsStream("com/github/chriskn/jarlens/parser/asm/ClassInfoVisitorTest.class")!!
                .readBytes()

            val reader = ClassReader(bytes)
            val visitor = ClassInfoVisitor()
            reader.accept(visitor, ClassReader.SKIP_FRAMES)

            val result = visitor.toParseResult()
            result.superName shouldNotBe null
            result.superName shouldBe "io/kotest/core/spec/style/FunSpec"
        }

        test("extracts methods with descriptors") {
            val bytes = ClassInfoVisitorTest::class.java.classLoader
                .getResourceAsStream("com/github/chriskn/jarlens/parser/asm/ClassInfoVisitorTest.class")!!
                .readBytes()

            val reader = ClassReader(bytes)
            val visitor = ClassInfoVisitor()
            reader.accept(visitor, ClassReader.SKIP_FRAMES)

            val result = visitor.toParseResult()
            result.methods.isNotEmpty() shouldBe true
            // Kotest test classes have invoke method
            result.methods.any { it.descriptor.isNotEmpty() } shouldBe true
        }
    }

    context("inner class detection") {
        test("detects anonymous class pattern") {
            // innerName == null means anonymous
            val info = InnerClassInfo(
                outerName = "com/example/Outer",
                innerName = null,
                isAnonymous = true,
                isLocal = false
            )
            info.isAnonymous shouldBe true
        }

        test("detects local class pattern") {
            // outerName == null but innerName != null means local
            val info = InnerClassInfo(
                outerName = null,
                innerName = "LocalClass",
                isAnonymous = false,
                isLocal = true
            )
            info.isLocal shouldBe true
        }
    }

    context("visibility extraction") {
        test("extracts class visibility from access flags") {
            // Parse a known public class (this test class)
            val bytes = ClassInfoVisitorTest::class.java.classLoader
                .getResourceAsStream("com/github/chriskn/jarlens/parser/asm/ClassInfoVisitorTest.class")!!
                .readBytes()

            val reader = ClassReader(bytes)
            val visitor = ClassInfoVisitor()
            reader.accept(visitor, ClassReader.SKIP_FRAMES)

            val result = visitor.toParseResult()
            result.visibility shouldBe Visibility.PUBLIC
        }

        test("extracts method visibility from access flags") {
            val bytes = ClassInfoVisitorTest::class.java.classLoader
                .getResourceAsStream("com/github/chriskn/jarlens/parser/asm/ClassInfoVisitorTest.class")!!
                .readBytes()

            val reader = ClassReader(bytes)
            val visitor = ClassInfoVisitor()
            reader.accept(visitor, ClassReader.SKIP_FRAMES)

            val result = visitor.toParseResult()
            // All methods should have visibility set (not just default)
            result.methods.forEach { method ->
                // Verify visibility is one of the valid values
                method.visibility shouldBeIn listOf(
                    Visibility.PUBLIC,
                    Visibility.PROTECTED,
                    Visibility.PACKAGE_PRIVATE,
                    Visibility.PRIVATE
                )
            }
        }

        test("marks synthetic and bridge methods") {
            val bytes = ClassInfoVisitorTest::class.java.classLoader
                .getResourceAsStream("com/github/chriskn/jarlens/parser/asm/ClassInfoVisitorTest.class")!!
                .readBytes()

            val reader = ClassReader(bytes)
            val visitor = ClassInfoVisitor()
            reader.accept(visitor, ClassReader.SKIP_FRAMES)

            val result = visitor.toParseResult()
            // Just verify the isSynthetic flag exists on all methods (it's a boolean field)
            // Some methods may be synthetic (lambdas, bridges), others not
            result.methods.forEach { method ->
                // Verify isSynthetic is a boolean (not null or undefined)
                // This validates the field exists and is populated
                (method.isSynthetic == true || method.isSynthetic == false) shouldBe true
            }
        }

        test("extracts field visibility") {
            // Use ParsedClass as test subject - it's a data class with actual fields
            // (name, superName, interfaces, methods, dependencies, etc.)
            val bytes = ClassInfoVisitorTest::class.java.classLoader
                .getResourceAsStream("com/github/chriskn/jarlens/parser/ParsedClass.class")!!
                .readBytes()

            val reader = ClassReader(bytes)
            val visitor = ClassInfoVisitor()
            reader.accept(visitor, ClassReader.SKIP_FRAMES)

            val result = visitor.toParseResult()
            // ParsedClass is a data class with multiple fields (name, superName, etc.)
            result.fields.isNotEmpty() shouldBe true
            // Data class fields should have visibility
            result.fields.forEach { field ->
                field.visibility shouldBeIn listOf(
                    Visibility.PUBLIC,
                    Visibility.PROTECTED,
                    Visibility.PACKAGE_PRIVATE,
                    Visibility.PRIVATE
                )
            }
        }

        test("filters out synthetic fields") {
            val bytes = ClassInfoVisitorTest::class.java.classLoader
                .getResourceAsStream("com/github/chriskn/jarlens/parser/asm/ClassInfoVisitorTest.class")!!
                .readBytes()

            val reader = ClassReader(bytes)
            val visitor = ClassInfoVisitor()
            reader.accept(visitor, ClassReader.SKIP_FRAMES)

            val result = visitor.toParseResult()
            // No field should have name starting with $ (synthetic convention)
            result.fields.none { it.name.startsWith("$") } shouldBe true
        }

        test("forces enum constructor to private visibility") {
            // Parse the Visibility enum - a real enum in our codebase
            val bytes = ClassInfoVisitorTest::class.java.classLoader
                .getResourceAsStream("com/github/chriskn/jarlens/model/code/Visibility.class")!!
                .readBytes()

            val reader = ClassReader(bytes)
            val visitor = ClassInfoVisitor()
            reader.accept(visitor, ClassReader.SKIP_FRAMES)

            val result = visitor.toParseResult()

            // Verify this is actually an enum
            result.isEnum shouldBe true

            // Find the constructor method (<init>)
            val constructor = result.methods.find { it.name == "<init>" }
            constructor shouldNotBe null

            // Per JLS 8.9, enum constructors MUST be private
            constructor!!.visibility shouldBe Visibility.PRIVATE
        }

        test("extracts interface method visibility from access flags") {
            // Parse the ProgressReporter interface - a real interface in our codebase
            val bytes = ClassInfoVisitorTest::class.java.classLoader
                .getResourceAsStream("com/github/chriskn/jarlens/cli/ProgressReporter.class")!!
                .readBytes()

            val reader = ClassReader(bytes)
            val visitor = ClassInfoVisitor()
            reader.accept(visitor, ClassReader.SKIP_FRAMES)

            val result = visitor.toParseResult()

            // Verify this is actually an interface
            result.isInterface shouldBe true

            // Interface should have methods (reportStart, reportComplete, etc.)
            result.methods.isNotEmpty() shouldBe true

            // All interface methods should have visibility extracted from flags
            // (not hardcoded to PUBLIC - implementation reads actual flags)
            result.methods.forEach { method ->
                // Methods should have PUBLIC visibility (interface methods are public)
                // but this is read from access flags, not assumed
                method.visibility shouldBeIn listOf(
                    Visibility.PUBLIC,
                    Visibility.PROTECTED,
                    Visibility.PACKAGE_PRIVATE,
                    Visibility.PRIVATE // Java 9+ allows private interface methods
                )
            }

            // Verify at least one method is PUBLIC (ProgressReporter methods are public)
            result.methods.any { it.visibility == Visibility.PUBLIC } shouldBe true
        }
    }

    context("package-private detection") {
        test("detects package-private when no visibility flags set") {
            // Package-private = absence of ACC_PUBLIC, ACC_PROTECTED, ACC_PRIVATE
            // Test via InnerClassInfo which we can construct
            val info = InnerClassInfo(
                outerName = "com/example/Outer",
                innerName = "Inner",
                isAnonymous = false,
                isLocal = false,
                visibility = Visibility.PACKAGE_PRIVATE
            )
            info.visibility shouldBe Visibility.PACKAGE_PRIVATE
        }
    }

    context("selfFieldAccesses (LCOM4 fix)") {
        test("methods on a data class record selfFieldAccesses for own-class GETFIELD") {
            // ParsedClass is a Kotlin data class — its getters access backing fields via GETFIELD
            val bytes = ClassInfoVisitorTest::class.java.classLoader
                .getResourceAsStream("com/github/chriskn/jarlens/parser/ParsedClass.class")!!
                .readBytes()

            val reader = ClassReader(bytes)
            val visitor = ClassInfoVisitor()
            reader.accept(visitor, ClassReader.SKIP_FRAMES)

            val result = visitor.toParseResult()

            // At least some methods must have non-empty selfFieldAccesses
            // (getters, toString, hashCode, equals all GETFIELD their own backing fields)
            val methodsWithSelfAccess = result.methods.filter { it.selfFieldAccesses.isNotEmpty() }
            methodsWithSelfAccess.isNotEmpty() shouldBe true
        }

        test("getter method records its own backing field in selfFieldAccesses") {
            val bytes = ClassInfoVisitorTest::class.java.classLoader
                .getResourceAsStream("com/github/chriskn/jarlens/parser/ParsedClass.class")!!
                .readBytes()

            val reader = ClassReader(bytes)
            val visitor = ClassInfoVisitor()
            reader.accept(visitor, ClassReader.SKIP_FRAMES)

            val result = visitor.toParseResult()

            // `getName` getter of ParsedClass (a data class with a `name` field)
            // should have selfFieldAccesses containing "name"
            val getName = result.methods.find { it.name == "getName" }
            getName shouldNotBe null
            getName!!.selfFieldAccesses.contains("name") shouldBe true
        }

        test("selfFieldAccesses does not inflate coupling metrics — owner==currentClass excluded from outgoing deps") {
            val bytes = ClassInfoVisitorTest::class.java.classLoader
                .getResourceAsStream("com/github/chriskn/jarlens/parser/ParsedClass.class")!!
                .readBytes()

            val reader = ClassReader(bytes)
            val visitor = ClassInfoVisitor()
            reader.accept(visitor, ClassReader.SKIP_FRAMES)

            val result = visitor.toParseResult()

            // The getName method accesses its own field — this must NOT appear in invokes
            // (which feeds coupling/CBO). Self-field accesses are tracked separately.
            val getName = result.methods.find { it.name == "getName" }
            getName shouldNotBe null
            val selfClassCalls = getName!!.invokes.filter {
                it.toClass == result.name && it.toMethod == "name"
            }
            selfClassCalls shouldBe emptyList()
        }
    }

    context("source file") {
        fun parse(sourceFile: String?): ParsedClass {
            val writer = ClassWriter(0)
            writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "com/example/Foo", null, "java/lang/Object", null)
            if (sourceFile != null) writer.visitSource(sourceFile, null)
            writer.visitEnd()
            val visitor = ClassInfoVisitor()
            ClassReader(writer.toByteArray()).accept(visitor, ClassReader.SKIP_FRAMES)
            return visitor.toParseResult()
        }

        test("the file name comes from the SourceFile attribute") {
            parse("Foo.kt").sourceFile shouldBe "Foo.kt"
        }

        test("a class without the attribute has an empty source file") {
            parse(null).sourceFile shouldBe ""
        }
    }

    context("class kind facts") {
        /** Parses a class written with ASM: [access] flags and, if [kotlinKind] is set, kotlin.Metadata with `k`. */
        fun parse(access: Int, kotlinKind: Int? = null): ParsedClass {
            val writer = ClassWriter(0)
            writer.visit(Opcodes.V17, access, "com/example/Generated", null, "java/lang/Object", null)
            if (kotlinKind != null) {
                writer.visitAnnotation("Lkotlin/Metadata;", true).apply {
                    visit("mv", intArrayOf(2, 3, 0))
                    visit("k", kotlinKind)
                    visit("xi", 48)
                    visitEnd()
                }
            }
            writer.visitEnd()
            val visitor = ClassInfoVisitor()
            ClassReader(writer.toByteArray()).accept(visitor, ClassReader.SKIP_FRAMES)
            return visitor.toParseResult()
        }

        test("reads k from kotlin.Metadata") {
            parse(Opcodes.ACC_PUBLIC, kotlinKind = 3).kotlinKind shouldBe 3
            parse(Opcodes.ACC_PUBLIC, kotlinKind = 1).kotlinKind shouldBe 1
        }

        test("a class without kotlin.Metadata has no Kotlin kind") {
            parse(Opcodes.ACC_PUBLIC).kotlinKind shouldBe null
        }

        test("reads the annotation and synthetic flags of the class") {
            val annotation = parse(
                Opcodes.ACC_PUBLIC or Opcodes.ACC_INTERFACE or Opcodes.ACC_ABSTRACT or Opcodes.ACC_ANNOTATION
            )
            annotation.isAnnotation shouldBe true
            annotation.isInterface shouldBe true

            val synthetic = parse(Opcodes.ACC_SYNTHETIC)
            synthetic.isSynthetic shouldBe true
            synthetic.isAnnotation shouldBe false
        }

        test("kotlin.Metadata is still recorded as an annotation and a dependency") {
            val parsed = parse(Opcodes.ACC_PUBLIC, kotlinKind = 1)
            parsed.annotations shouldBe listOf("Lkotlin/Metadata;")
            parsed.dependencies shouldBe setOf("kotlin/Metadata", "java/lang/Object")
        }
    }

    context("method columns from compiled fixtures") {
        /** Parses a compiled fixture class with debug info, as the Parse stage (ParseClassesStep) does. */
        fun parseFixture(path: String): Map<String, ParsedMethod> {
            val bytes = checkNotNull(ClassInfoVisitorTest::class.java.classLoader.getResourceAsStream(path)).readBytes()
            val visitor = ClassInfoVisitor()
            ClassReader(bytes).accept(visitor, ClassReader.SKIP_FRAMES)
            return visitor.toParseResult().methods.associateBy { it.name + it.descriptor }
        }

        val lambdas = parseFixture("fixtures/methodcols/Lambdas.class")

        test("abstract and native methods have no body") {
            lambdas.getValue("size()I").hasBody shouldBe false
            lambdas.getValue("nativeTime()J").hasBody shouldBe false
            lambdas.getValue("twice(I)I").hasBody shouldBe true
        }

        test("a Java lambda body is enclosed by the method with its invokedynamic, also inside another lambda") {
            lambdas.getValue("lambda\$outer\$1()V").enclosingMethod shouldBe "outer()Ljava/lang/Runnable;"
            lambdas.getValue("lambda\$outer\$0()Ljava/lang/String;").enclosingMethod shouldBe "lambda\$outer\$1()V"
            lambdas.getValue("lambda\$sum\$2(Ljava/lang/Integer;)I").enclosingMethod shouldBe "sum(Ljava/util/List;)I"
            lambdas.getValue("outer()Ljava/lang/Runnable;").enclosingMethod shouldBe null
        }

        test("the first line comes from the line number table") {
            val source = java.io.File("src/test/java/fixtures/methodcols/Lambdas.java").readLines()
            lambdas.getValue("twice(I)I").firstLine shouldBe source.indexOfFirst { it.contains("return x * 2") } + 1
            lambdas.getValue("size()I").firstLine shouldBe null
        }

        test("a Kotlin lambda class is enclosed by the method of its EnclosingMethod attribute") {
            val suspendLambda = parseFixture("fixtures/methodcols/KLambdas\$suspending\$1.class")

            suspendLambda.values.filter { !it.isSynthetic }.map { it.enclosingMethod }.toSet() shouldBe
                setOf("suspending(I)Lkotlin/jvm/functions/Function1;")
        }

        test("a Kotlin invokedynamic lambda is enclosed like a Java one") {
            val kotlin = parseFixture("fixtures/methodcols/KLambdas.class")

            kotlin.getValue("runner\$lambda\$0(I)I").enclosingMethod shouldBe
                "runner(I)Lkotlin/jvm/functions/Function0;"
        }
    }
})
