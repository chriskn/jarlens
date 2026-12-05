package com.github.chriskn.jarlens.model.code

import com.github.chriskn.jarlens.testdata.aClass
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

@Suppress("LargeClass")
class ClassTest : FunSpec({

    context("visibility") {
        test("class defaults to PUBLIC visibility when not specified") {
            val cls = aClass(
                name = "com.example.DefaultClass",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            cls.visibility shouldBe Visibility.PUBLIC
        }

        test("class can be created with specific visibility") {
            val cls = aClass(
                name = "com.example.PackageClass",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet(),
                visibility = Visibility.PACKAGE_PRIVATE
            )

            cls.visibility shouldBe Visibility.PACKAGE_PRIVATE
        }
    }

    context("fields") {
        test("class defaults to empty fields list when not specified") {
            val cls = aClass(
                name = "com.example.NoFields",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            cls.fields shouldBe emptyList()
        }

        test("class can be created with fields") {
            val field = Field("userId", "Ljava/lang/String;", Visibility.PRIVATE)
            val cls = aClass(
                name = "com.example.WithFields",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet(),
                fields = listOf(field)
            )

            cls.fields shouldBe listOf(field)
        }
    }
})
