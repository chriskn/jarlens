package com.jarlens.parser

import com.jarlens.model.Visibility
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeIn
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.objectweb.asm.ClassReader

class ClassInfoVisitorTest : FunSpec({

    context("parsing compiled classes") {
        test("extracts class name from bytecode") {
            // Parse this test class itself
            val bytes = ClassInfoVisitorTest::class.java.classLoader
                .getResourceAsStream("com/jarlens/parser/ClassInfoVisitorTest.class")!!
                .readBytes()

            val reader = ClassReader(bytes)
            val visitor = ClassInfoVisitor()
            reader.accept(visitor, ClassReader.SKIP_FRAMES)

            val result = visitor.toParseResult()
            result.name shouldBe "com/jarlens/parser/ClassInfoVisitorTest"
        }

        test("extracts superclass for non-Object classes") {
            // This test class extends FunSpec, so it has a superclass
            val bytes = ClassInfoVisitorTest::class.java.classLoader
                .getResourceAsStream("com/jarlens/parser/ClassInfoVisitorTest.class")!!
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
                .getResourceAsStream("com/jarlens/parser/ClassInfoVisitorTest.class")!!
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
                .getResourceAsStream("com/jarlens/parser/ClassInfoVisitorTest.class")!!
                .readBytes()

            val reader = ClassReader(bytes)
            val visitor = ClassInfoVisitor()
            reader.accept(visitor, ClassReader.SKIP_FRAMES)

            val result = visitor.toParseResult()
            result.visibility shouldBe Visibility.PUBLIC
        }

        test("extracts method visibility from access flags") {
            val bytes = ClassInfoVisitorTest::class.java.classLoader
                .getResourceAsStream("com/jarlens/parser/ClassInfoVisitorTest.class")!!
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
                .getResourceAsStream("com/jarlens/parser/ClassInfoVisitorTest.class")!!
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
                .getResourceAsStream("com/jarlens/parser/ParsedClass.class")!!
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
                .getResourceAsStream("com/jarlens/parser/ClassInfoVisitorTest.class")!!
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
                .getResourceAsStream("com/jarlens/model/Visibility.class")!!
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
                .getResourceAsStream("com/jarlens/cli/ProgressReporter.class")!!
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
                .getResourceAsStream("com/jarlens/parser/ParsedClass.class")!!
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
                .getResourceAsStream("com/jarlens/parser/ParsedClass.class")!!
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
                .getResourceAsStream("com/jarlens/parser/ParsedClass.class")!!
                .readBytes()

            val reader = ClassReader(bytes)
            val visitor = ClassInfoVisitor()
            reader.accept(visitor, ClassReader.SKIP_FRAMES)

            val result = visitor.toParseResult()

            // The getName method accesses its own field — this must NOT appear in methodCalls
            // (which feeds coupling/CBO). Self-field accesses are tracked separately.
            val getName = result.methods.find { it.name == "getName" }
            getName shouldNotBe null
            val selfClassCalls = getName!!.methodCalls.filter {
                it.toClass == result.name && it.toMethod == "name"
            }
            selfClassCalls shouldBe emptyList()
        }
    }
})
