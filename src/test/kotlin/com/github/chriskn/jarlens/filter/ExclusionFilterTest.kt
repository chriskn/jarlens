package com.github.chriskn.jarlens.filter

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class ExclusionFilterTest : FunSpec({

    test("empty filter excludes nothing") {
        val filter = ExclusionFilter.NONE
        filter.isEmpty shouldBe true
        filter.shouldExclude("com/example/Foo") shouldBe false
        filter.shouldExclude("com/generated/Bar") shouldBe false
    }

    test("package prefix exact match") {
        val filter = ExclusionFilter(packagePrefixes = listOf("com.generated"))

        filter.shouldExclude("com/generated") shouldBe true
        filter.shouldExclude("com/generated/Foo") shouldBe true
        filter.shouldExclude("com/generated/proto/Bar") shouldBe true

        filter.shouldExclude("com/other/Foo") shouldBe false
        filter.shouldExclude("com/Foo") shouldBe false
    }

    test("package prefix does not match partial names") {
        val filter = ExclusionFilter(packagePrefixes = listOf("com.gen"))

        filter.shouldExclude("com/gen") shouldBe true
        filter.shouldExclude("com/gen/Foo") shouldBe true

        // Should NOT match - com.generated is not a sub-package of com.gen
        filter.shouldExclude("com/generated/Foo") shouldBe false
        filter.shouldExclude("com/generator/Bar") shouldBe false
    }

    test("multiple package prefixes") {
        val filter = ExclusionFilter(
            packagePrefixes = listOf("com.generated", "org.internal", "io.proto")
        )

        filter.shouldExclude("com/generated/Foo") shouldBe true
        filter.shouldExclude("org/internal/Bar") shouldBe true
        filter.shouldExclude("io/proto/Baz") shouldBe true

        filter.shouldExclude("com/example/Foo") shouldBe false
    }

    test("class pattern with trailing wildcard") {
        val filter = ExclusionFilter(classPatterns = listOf("*\$Builder"))

        filter.shouldExclude("com/example/Foo\$Builder") shouldBe true
        filter.shouldExclude("org/other/Bar\$Builder") shouldBe true

        filter.shouldExclude("com/example/Foo") shouldBe false
        filter.shouldExclude("com/example/BuilderFactory") shouldBe false
    }

    test("class pattern with leading wildcard") {
        val filter = ExclusionFilter(classPatterns = listOf("Generated*"))

        filter.shouldExclude("GeneratedFoo") shouldBe true
        filter.shouldExclude("GeneratedProto") shouldBe true

        filter.shouldExclude("com/GeneratedFoo") shouldBe false
        filter.shouldExclude("Foo") shouldBe false
    }

    test("class pattern with middle wildcard") {
        val filter = ExclusionFilter(classPatterns = listOf("com.*.internal.Foo"))

        filter.shouldExclude("com/example/internal/Foo") shouldBe true
        filter.shouldExclude("com/other/internal/Foo") shouldBe true

        filter.shouldExclude("com/internal/Foo") shouldBe false
        filter.shouldExclude("com/example/internal/Bar") shouldBe false
    }

    test("class pattern with multiple wildcards") {
        val filter = ExclusionFilter(classPatterns = listOf("*AutoValue_*"))

        filter.shouldExclude("com/example/AutoValue_Foo") shouldBe true
        filter.shouldExclude("AutoValue_Bar") shouldBe true

        filter.shouldExclude("com/example/Foo") shouldBe false
        filter.shouldExclude("AutoValue") shouldBe false
    }

    test("class pattern with dollar sign serializer") {
        val filter = ExclusionFilter(classPatterns = listOf("*\$\$serializer"))

        filter.shouldExclude("com/example/Foo\$\$serializer") shouldBe true
        filter.shouldExclude("Bar\$\$serializer") shouldBe true

        filter.shouldExclude("com/example/Foo") shouldBe false
    }

    test("multiple class patterns") {
        val filter = ExclusionFilter(
            classPatterns = listOf("*\$Builder", "*AutoValue_*", "*\$\$serializer")
        )

        filter.shouldExclude("com/example/Foo\$Builder") shouldBe true
        filter.shouldExclude("com/example/AutoValue_Bar") shouldBe true
        filter.shouldExclude("com/example/Baz\$\$serializer") shouldBe true

        filter.shouldExclude("com/example/Foo") shouldBe false
    }

    test("combined package and class filters") {
        val filter = ExclusionFilter(
            packagePrefixes = listOf("com.generated"),
            classPatterns = listOf("*\$Builder")
        )

        // Excluded by package prefix
        filter.shouldExclude("com/generated/Foo") shouldBe true
        filter.shouldExclude("com/generated/proto/Bar") shouldBe true

        // Excluded by class pattern
        filter.shouldExclude("com/example/Foo\$Builder") shouldBe true

        // Not excluded
        filter.shouldExclude("com/example/Foo") shouldBe false
    }

    test("internal name format conversion") {
        val filter = ExclusionFilter(packagePrefixes = listOf("com.example"))

        // ASM uses forward slashes internally
        filter.shouldExclude("com/example/Foo") shouldBe true
        filter.shouldExclude("com/example/nested/Bar") shouldBe true
    }

    test("glob pattern escapes dots correctly") {
        val filter = ExclusionFilter(classPatterns = listOf("com.example.Foo"))

        filter.shouldExclude("com/example/Foo") shouldBe true

        // Should NOT match - dots should be literal, not wildcard
        filter.shouldExclude("comXexampleXFoo") shouldBe false
    }

    test("regex metacharacters in patterns are matched literally (B13)") {
        val filter = ExclusionFilter(classPatterns = listOf("Foo[Impl", "*Bar?", "Baz(1)+"))

        filter.shouldExclude("Foo[Impl") shouldBe true
        filter.shouldExclude("FooImpl") shouldBe false
        filter.shouldExclude("com/example/Bar?") shouldBe true
        filter.shouldExclude("com/example/Ba") shouldBe false
        filter.shouldExclude("Baz(1)+") shouldBe true
        filter.shouldExclude("Baz11") shouldBe false
    }
})
