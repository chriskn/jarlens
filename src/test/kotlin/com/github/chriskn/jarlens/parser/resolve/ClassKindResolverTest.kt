package com.github.chriskn.jarlens.parser.resolve

import com.github.chriskn.jarlens.model.code.ClassKind
import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.parser.ParsedClass
import com.github.chriskn.jarlens.parser.ParsedField
import com.github.chriskn.jarlens.parser.ParsedMethod
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val P = "com/example/"

/** A plain Java class; tests derive every other shape with `copy`. */
private fun cls(name: String, kotlinKind: Int? = null) = ParsedClass(
    name = P + name,
    superName = "java/lang/Object",
    interfaces = emptyList(),
    methods = emptyList(),
    dependencies = emptySet(),
    typedDependencies = emptyMap(),
    innerClassInfo = null,
    kotlinKind = kotlinKind
)

private fun ParsedClass.withMethods(vararg signatures: String) = copy(
    methods = signatures.map { ParsedMethod(it.substringBefore('('), "(" + it.substringAfter('('), emptySet()) }
)

/** A `static final` field of type [type] (a class of the example package). */
private fun staticField(name: String, type: String, visibility: Visibility = Visibility.PUBLIC) =
    ParsedField(name = name, descriptor = "L$P$type;", visibility = visibility, isStatic = true, isFinal = true)

private fun kinds(vararg classes: ParsedClass): Map<String, ClassKind> =
    ClassKindResolver.resolve(classes.toList()).associate { it.name.removePrefix(P) to it.kind }

private fun kindOf(cls: ParsedClass): ClassKind = kinds(cls).getValue(cls.name.removePrefix(P))

class ClassKindResolverTest : FunSpec({

    context("Java and Kotlin shapes") {
        test("annotation, interface, enum, record, abstract and plain class") {
            kindOf(cls("Marker").copy(isInterface = true, isAnnotation = true)) shouldBe ClassKind.ANNOTATION
            kindOf(cls("Service").copy(isInterface = true)) shouldBe ClassKind.INTERFACE
            kindOf(cls("Color").copy(isEnum = true, superName = "java/lang/Enum")) shouldBe ClassKind.ENUM
            kindOf(cls("Point").copy(superName = "java/lang/Record")) shouldBe ClassKind.RECORD
            kindOf(cls("Base").copy(isAbstract = true)) shouldBe ClassKind.ABSTRACT
            kindOf(cls("Plain")) shouldBe ClassKind.CLASS
        }

        test("Kotlin interfaces, enums, annotations and sealed classes keep their Java kind") {
            kindOf(cls("KService", 1).copy(isInterface = true)) shouldBe ClassKind.INTERFACE
            kindOf(cls("KColor", 1).copy(isEnum = true)) shouldBe ClassKind.ENUM
            kindOf(cls("KMarker", 1).copy(isInterface = true, isAnnotation = true)) shouldBe ClassKind.ANNOTATION
            kindOf(cls("KSealed", 1).copy(isAbstract = true)) shouldBe ClassKind.ABSTRACT
        }

        test("a synthetic class flag makes any class Synthetic") {
            kindOf(cls("Outer\$1").copy(isSynthetic = true)) shouldBe ClassKind.SYNTHETIC
        }
    }

    context("kotlin.Metadata kinds") {
        test("file facades: k = 2 (file), 4 (multi-file facade), 5 (multi-file part)") {
            kindOf(cls("ApplicationKt", 2)) shouldBe ClassKind.FILE_FACADE
            kindOf(cls("Utils", 4)) shouldBe ClassKind.FILE_FACADE
            kindOf(cls("Utils__StringsKt", 5)) shouldBe ClassKind.FILE_FACADE
        }

        test("k = 3 is a synthetic class (lambda, \$WhenMappings, SAM wrapper)") {
            kindOf(cls("Routing\$install\$1", 3)) shouldBe ClassKind.SYNTHETIC
        }

        test("a Java class named like a facade stays a Class") {
            kindOf(cls("HelperKt")) shouldBe ClassKind.CLASS
        }
    }

    context("companion") {
        val outer = cls("Outer", 1).copy(fields = listOf(staticField("Companion", "Outer\$Companion")))
        val companion = cls("Outer\$Companion", 1)

        test("the outer class holds a static final field of the companion's type, named like it") {
            kinds(outer, companion)["Outer\$Companion"] shouldBe ClassKind.COMPANION
            kinds(outer, companion)["Outer"] shouldBe ClassKind.CLASS
        }

        test("a named companion is found by its field too, not by its name") {
            val named = cls("Repo", 1).copy(fields = listOf(staticField("Factory", "Repo\$Factory")))
            kinds(named, cls("Repo\$Factory", 1))["Repo\$Factory"] shouldBe ClassKind.COMPANION
        }

        test("a companion has no INSTANCE field; new compilers add a package-private \$\$INSTANCE") {
            val withInstance = companion.copy(
                fields = listOf(staticField("\$\$INSTANCE", "Outer\$Companion", Visibility.PACKAGE_PRIVATE))
            )
            kinds(outer, withInstance)["Outer\$Companion"] shouldBe ClassKind.COMPANION
        }

        test("a nested class stored in a companion val is no companion: the field has another name") {
            // companion object { val DEFAULT = Config() } puts DEFAULT into the outer class
            val holder = cls("Holder", 1).copy(fields = listOf(staticField("DEFAULT", "Holder\$Config")))
            kinds(holder, cls("Holder\$Config", 1))["Holder\$Config"] shouldBe ClassKind.CLASS
        }

        test("without kotlin.Metadata a nested class held by its outer class stays a Class") {
            val javaOuter = cls("JOuter").copy(fields = listOf(staticField("Companion", "JOuter\$Companion")))
            kinds(javaOuter, cls("JOuter\$Companion"))["JOuter\$Companion"] shouldBe ClassKind.CLASS
        }

        test("the outer class must be in the JAR") {
            kindOf(cls("Missing\$Companion", 1)) shouldBe ClassKind.CLASS
        }
    }

    context("object") {
        test("k = 1 with a public static final INSTANCE of its own type") {
            kindOf(cls("Registry", 1).copy(fields = listOf(staticField("INSTANCE", "Registry")))) shouldBe
                ClassKind.OBJECT
        }

        test("a Java singleton with INSTANCE stays a Class") {
            kindOf(cls("JSingleton").copy(fields = listOf(staticField("INSTANCE", "JSingleton")))) shouldBe
                ClassKind.CLASS
        }

        test("INSTANCE of another type or not public does not count") {
            kindOf(cls("A", 1).copy(fields = listOf(staticField("INSTANCE", "B")))) shouldBe ClassKind.CLASS
            kindOf(cls("C", 1).copy(fields = listOf(staticField("INSTANCE", "C", Visibility.PRIVATE)))) shouldBe
                ClassKind.CLASS
        }
    }

    context("data class") {
        test("k = 1 with component1() and copy returning its own type") {
            kindOf(cls("Point", 1).withMethods("component1()I", "copy(I)L${P}Point;")) shouldBe ClassKind.DATA_CLASS
        }

        test("component1 alone, or copy returning another type, is no data class") {
            kindOf(cls("Pair", 1).withMethods("component1()I")) shouldBe ClassKind.CLASS
            kindOf(cls("Box", 1).withMethods("component1()I", "copy(I)Ljava/lang/Object;")) shouldBe ClassKind.CLASS
            kindOf(cls("Odd", 1).withMethods("component1(I)I", "copy(I)L${P}Odd;")) shouldBe ClassKind.CLASS
        }

        test("a Java class with the same methods stays a Class") {
            kindOf(cls("JPoint").withMethods("component1()I", "copy(I)L${P}JPoint;")) shouldBe ClassKind.CLASS
        }
    }

    context("generated methods") {
        /** Names of the generated methods after resolving [cls]; [synthetic] methods are added as synthetic. */
        fun generated(cls: ParsedClass, vararg synthetic: String): Set<String> {
            val withSynthetic = cls.copy(
                methods = cls.methods + synthetic.map {
                    ParsedMethod(it.substringBefore('('), "(" + it.substringAfter('('), emptySet(), isSynthetic = true)
                }
            )
            return ClassKindResolver.resolve(listOf(withSynthetic)).single()
                .methods.filter { it.isGenerated }.mapTo(HashSet()) { it.name }
        }

        val objectMethods = arrayOf("equals(Ljava/lang/Object;)Z", "hashCode()I", "toString()Ljava/lang/String;")

        test("data class: componentN, copy, copy\$default, equals, hashCode and toString") {
            val point = cls("Point", 1).withMethods(
                "getX()I",
                "getLabel()Ljava/lang/String;",
                "component1()I",
                "component2()Ljava/lang/String;",
                "copy(ILjava/lang/String;)L${P}Point;",
                *objectMethods,
                "describe()Ljava/lang/String;"
            )
            val copyDefault = "copy\$default(L${P}Point;ILjava/lang/String;ILjava/lang/Object;)L${P}Point;"

            generated(point, copyDefault) shouldBe setOf(
                "component1", "component2", "copy", "copy\$default", "equals", "hashCode", "toString"
            )
        }

        test("record: equals, hashCode and toString; the accessors are declared members") {
            val record = cls("JPoint").copy(superName = "java/lang/Record")
                .withMethods("x()I", "label()Ljava/lang/String;", *objectMethods)

            generated(record) shouldBe setOf("equals", "hashCode", "toString")
        }

        test("enum: the static values() and valueOf(String) of its own type") {
            val color = cls("Color").copy(isEnum = true, superName = "java/lang/Enum").withMethods(
                "values()[L${P}Color;",
                "valueOf(Ljava/lang/String;)L${P}Color;",
                "label()Ljava/lang/String;"
            )
            val staticColor = color.copy(methods = color.methods.map { it.copy(isStatic = it.name != "label") })

            generated(staticColor) shouldBe setOf("values", "valueOf")
            generated(color) shouldBe emptySet() // not static: user methods with these names
        }

        test("any class: synthetic and bridge methods, but not lambda bodies") {
            val plain = cls("Plain").withMethods(*objectMethods, "component1()I", "copy()L${P}Plain;")

            generated(
                plain,
                "access\$000(L${P}Plain;)I",
                "lambda\$run\$0()V",
                "run\$lambda\$1()V",
                "get()Ljava/lang/Object;"
            )
                .shouldBe(setOf("access\$000", "get"))
        }
    }
})
