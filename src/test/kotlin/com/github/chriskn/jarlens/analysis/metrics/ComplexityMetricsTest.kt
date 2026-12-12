package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.model.code.Field
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.totalInstructionCount
import com.github.chriskn.jarlens.testdata.weightedMethodsPerClass
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class ComplexityMetricsTest : FunSpec({

    context("weightedMethodsPerClass and totalInstructionCount include constructors") {
        test("constructor CC counted in WMC") {
            val cls = classWithMethods(
                "com.example.MyClass",
                fields = emptyList(),
                methods = listOf(
                    Method("<init>", "()V", cyclomaticComplexity = 2),
                    Method("work", "()V", cyclomaticComplexity = 3)
                )
            )
            cls.weightedMethodsPerClass shouldBe 5
        }

        test("constructor instruction count included in totalInstructionCount") {
            val cls = classWithMethods(
                "com.example.MyClass",
                fields = emptyList(),
                methods = listOf(
                    Method("<init>", "()V", instructionCount = 10),
                    Method("work", "()V", instructionCount = 20)
                )
            )
            cls.totalInstructionCount shouldBe 30
        }
    }
})

private fun classWithMethods(
    name: String,
    fields: List<Field>,
    methods: List<Method>
) = aClass(
    name = name,
    methods = methods,
    incomingDependencies = emptySet(),
    outgoingDependencies = emptySet(),
    fields = fields
)
