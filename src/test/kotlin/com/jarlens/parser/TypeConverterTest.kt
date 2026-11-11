package com.jarlens.parser

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.objectweb.asm.Type

class TypeConverterTest : StringSpec({

    "internalToClassName converts internal name to binary class name" {
        TypeConverter.internalToClassName("java/lang/String") shouldBe "java.lang.String"
        TypeConverter.internalToClassName("com/example/MyClass") shouldBe "com.example.MyClass"
        TypeConverter.internalToClassName("SimpleClass") shouldBe "SimpleClass"
    }

    "descriptorToClassName converts object descriptor to class name" {
        TypeConverter.descriptorToClassName("Ljava/lang/String;") shouldBe "java.lang.String"
        TypeConverter.descriptorToClassName("Lcom/example/MyClass;") shouldBe "com.example.MyClass"
    }

    "descriptorToClassName converts primitive array descriptor to readable name" {
        TypeConverter.descriptorToClassName("[I") shouldBe "int[]"
        TypeConverter.descriptorToClassName("[J") shouldBe "long[]"
        TypeConverter.descriptorToClassName("[Z") shouldBe "boolean[]"
    }

    "descriptorToClassName converts multi-dimensional object array" {
        TypeConverter.descriptorToClassName("[[Ljava/lang/Object;") shouldBe "java.lang.Object[][]"
        TypeConverter.descriptorToClassName("[[[Ljava/lang/String;") shouldBe "java.lang.String[][][]"
    }

    "descriptorToClassName converts primitive descriptor to name" {
        TypeConverter.descriptorToClassName("I") shouldBe "int"
        TypeConverter.descriptorToClassName("J") shouldBe "long"
        TypeConverter.descriptorToClassName("D") shouldBe "double"
        TypeConverter.descriptorToClassName("F") shouldBe "float"
        TypeConverter.descriptorToClassName("Z") shouldBe "boolean"
        TypeConverter.descriptorToClassName("B") shouldBe "byte"
        TypeConverter.descriptorToClassName("C") shouldBe "char"
        TypeConverter.descriptorToClassName("S") shouldBe "short"
        TypeConverter.descriptorToClassName("V") shouldBe "void"
    }

    "extractInternalNames returns internal name for OBJECT type" {
        val type = Type.getType("Ljava/lang/String;")
        TypeConverter.extractInternalNames(type) shouldContainExactly listOf("java/lang/String")
    }

    "extractInternalNames returns empty list for primitive types" {
        TypeConverter.extractInternalNames(Type.INT_TYPE).shouldBeEmpty()
        TypeConverter.extractInternalNames(Type.LONG_TYPE).shouldBeEmpty()
        TypeConverter.extractInternalNames(Type.BOOLEAN_TYPE).shouldBeEmpty()
        TypeConverter.extractInternalNames(Type.VOID_TYPE).shouldBeEmpty()
    }

    "extractInternalNames returns element type internal name for object array" {
        val type = Type.getType("[Ljava/lang/String;")
        TypeConverter.extractInternalNames(type) shouldContainExactly listOf("java/lang/String")
    }

    "extractInternalNames returns empty list for primitive array" {
        val type = Type.getType("[I")
        TypeConverter.extractInternalNames(type).shouldBeEmpty()
    }

    "extractInternalNames handles multi-dimensional object arrays" {
        val type = Type.getType("[[Ljava/util/List;")
        TypeConverter.extractInternalNames(type) shouldContainExactly listOf("java/util/List")
    }

    "extractInternalNames handles multi-dimensional primitive arrays" {
        val type = Type.getType("[[I")
        TypeConverter.extractInternalNames(type).shouldBeEmpty()
    }
})
