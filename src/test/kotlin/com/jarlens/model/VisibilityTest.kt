package com.jarlens.model

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class VisibilityTest : FunSpec({

    context("isExternallyAccessible") {
        test("PUBLIC is externally accessible") {
            Visibility.PUBLIC.isExternallyAccessible shouldBe true
        }

        test("PROTECTED is not externally accessible") {
            Visibility.PROTECTED.isExternallyAccessible shouldBe false
        }

        test("PACKAGE_PRIVATE is not externally accessible") {
            Visibility.PACKAGE_PRIVATE.isExternallyAccessible shouldBe false
        }

        test("PRIVATE is not externally accessible") {
            Visibility.PRIVATE.isExternallyAccessible shouldBe false
        }
    }

    context("isInheritableAccess") {
        test("PUBLIC is inheritable") {
            Visibility.PUBLIC.isInheritableAccess shouldBe true
        }

        test("PROTECTED is inheritable") {
            Visibility.PROTECTED.isInheritableAccess shouldBe true
        }

        test("PACKAGE_PRIVATE is not inheritable") {
            Visibility.PACKAGE_PRIVATE.isInheritableAccess shouldBe false
        }

        test("PRIVATE is not inheritable") {
            Visibility.PRIVATE.isInheritableAccess shouldBe false
        }
    }

    context("enum values") {
        test("has exactly four visibility levels") {
            Visibility.entries.size shouldBe 4
        }

        test("values in expected order") {
            Visibility.entries shouldBe listOf(
                Visibility.PUBLIC,
                Visibility.PROTECTED,
                Visibility.PACKAGE_PRIVATE,
                Visibility.PRIVATE
            )
        }
    }
})
