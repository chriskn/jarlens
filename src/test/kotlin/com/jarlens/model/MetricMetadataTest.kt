package com.jarlens.model

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

class MetricMetadataTest : FunSpec({

    test("every metric has a unique id, and a unique column header on its level") {
        MetricMetadata.entries.groupBy { it.id }.filterValues { it.size > 1 }.keys.shouldBeEmpty()
        MetricMetadata.entries.groupBy { it.level to it.csvHeader }.filterValues { it.size > 1 }.keys.shouldBeEmpty()
    }

    test("value descriptors have unique ids and column headers on their level, and no metric shares an id") {
        ValueDescriptor.entries.groupBy { it.level to it.csvHeader }.filterValues { it.size > 1 }.keys.shouldBeEmpty()
        val ids = (MetricMetadata.entries.map { it.id } + ValueDescriptor.entries.map { it.id })
        ids.groupBy { it }.filterValues { it.size > 1 }.keys.shouldBeEmpty()
    }

    test("a metric and a descriptor never carry the same column header on one level") {
        MetricMetadata.entries.forEach { metric ->
            ValueDescriptor.entries.filter { it.level == metric.level }.map { it.csvHeader }
                .contains(metric.csvHeader) shouldBe false
        }
    }

    test("every entry has a legend text") {
        MetricMetadata.entries.filter { it.description.isBlank() }.shouldBeEmpty()
        ValueDescriptor.entries.filter { it.description.isBlank() }.shouldBeEmpty()
    }

    test("the registry holds metrics on all four levels and in all categories but HEALTH (18-05)") {
        MetricMetadata.entries.map { it.level }.toSet() shouldBe MetricLevel.entries.toSet()
        MetricMetadata.entries.map { it.category }.toSet() shouldBe
            MetricCategory.entries.toSet() - MetricCategory.HEALTH
    }

    test("forLevel and forCategory select by the one level and the one category") {
        MetricMetadata.forLevel(MetricLevel.JAR).all { it.level == MetricLevel.JAR } shouldBe true
        MetricMetadata.forLevel(MetricLevel.JAR).size shouldBe 36
        MetricMetadata.forCategory(MetricCategory.ROLE).map { it.csvHeader } shouldBe
            listOf(
                "Constructors", "Getters", "Setters", "Factories", "Delegates", "Accessor Ratio", "Delegation Ratio",
                "Data Class Share"
            )
        MetricMetadata.findById("lcom4") shouldBe MetricMetadata.LCOM4
    }

    test("the split of the visibility metrics: the counts by visibility are VISIBILITY, the other counts SIZE") {
        MetricMetadata.PUBLIC_METHOD_COUNT.category shouldBe MetricCategory.VISIBILITY
        MetricMetadata.NON_PRIVATE_CLASS_COUNT.category shouldBe MetricCategory.VISIBILITY
        MetricMetadata.PROTECTED_CLASS_COUNT.level shouldBe MetricLevel.PACKAGE
        MetricMetadata.PRIVATE_METHOD_COUNT.level shouldBe MetricLevel.CLASS
        MetricMetadata.METHOD_COUNT.category shouldBe MetricCategory.SIZE
    }

    test("cycle counts are STRUCTURE metrics of their own level") {
        MetricMetadata.PKG_CYCLE_COUNT.let { it.category to it.level } shouldBe
            (MetricCategory.STRUCTURE to MetricLevel.PACKAGE)
        MetricMetadata.CLASS_CYCLE_COUNT.let { it.category to it.level } shouldBe
            (MetricCategory.STRUCTURE to MetricLevel.CLASS)
    }

    test("properties, classifications and relations are descriptors, not metrics") {
        ValueDescriptor.entries.map { it.kind }.toSet() shouldBe DescriptorKind.entries.toSet()
        ValueDescriptor.IS_LAMBDA.kind shouldBe DescriptorKind.CLASSIFICATION
        ValueDescriptor.IS_STATIC.kind shouldBe DescriptorKind.PROPERTY
        ValueDescriptor.ENCLOSING_METHOD.kind shouldBe DescriptorKind.RELATION
        ValueDescriptor.entries.size shouldBe 13
    }
})
