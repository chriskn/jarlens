package com.github.chriskn.jarlens.model.code

import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.afferentCoupling
import com.github.chriskn.jarlens.testdata.efferentCoupling
import com.github.chriskn.jarlens.testdata.instability
import com.github.chriskn.jarlens.testdata.nonPrivateClassCount
import com.github.chriskn.jarlens.testdata.publicClassCount
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.shouldBeNaN
import io.kotest.matchers.shouldBe
import kotlin.math.abs

class PackageTest : FunSpec({

    test("empty package has zero coupling") {
        val pkg = Package(
            name = "com.example.empty",
            classes = emptyList()
        )

        pkg.afferentCoupling shouldBe 0
        pkg.efferentCoupling shouldBe 0
    }

    test("package with no dependencies has NaN instability") {
        val pkg = Package(
            name = "com.example.isolated",
            classes = listOf(
                aClass(
                    name = "com.example.isolated.Utility",
                    methods = emptyList(),
                    incomingDependencies = emptySet(),
                    outgoingDependencies = emptySet()
                )
            )
        )

        pkg.instability.shouldBeNaN()
    }

    test("package with only outgoing dependencies has instability 1.0") {
        val pkg = Package(
            name = "com.example.unstable",
            classes = listOf(
                aClass(
                    name = "com.example.unstable.Consumer",
                    methods = emptyList(),
                    incomingDependencies = emptySet(),
                    outgoingDependencies = setOf(
                        Dependency("com.example.unstable.Consumer", "com.other.Provider", DependencyType.DEPENDENCY)
                    )
                )
            )
        )

        pkg.afferentCoupling shouldBe 0
        pkg.efferentCoupling shouldBe 1
        pkg.instability shouldBe 1.0
    }

    test("package with only incoming dependencies has instability 0.0") {
        val pkg = Package(
            name = "com.example.stable",
            classes = listOf(
                aClass(
                    name = "com.example.stable.Foundation",
                    methods = emptyList(),
                    incomingDependencies = setOf(
                        Dependency("com.other.Consumer", "com.example.stable.Foundation", DependencyType.INHERITANCE)
                    ),
                    outgoingDependencies = emptySet()
                )
            )
        )

        pkg.afferentCoupling shouldBe 1
        pkg.efferentCoupling shouldBe 0
        pkg.instability shouldBe 0.0
    }

    test("package with balanced coupling has instability around 0.5") {
        val pkg = Package(
            name = "com.example.balanced",
            classes = listOf(
                aClass(
                    name = "com.example.balanced.Service",
                    methods = emptyList(),
                    incomingDependencies = setOf(
                        Dependency("com.other.Controller", "com.example.balanced.Service", DependencyType.DEPENDENCY),
                        Dependency("com.other.Handler", "com.example.balanced.Service", DependencyType.DEPENDENCY)
                    ),
                    outgoingDependencies = setOf(
                        Dependency("com.example.balanced.Service", "com.other.Repository", DependencyType.DEPENDENCY),
                        Dependency("com.example.balanced.Service", "com.other.Cache", DependencyType.DEPENDENCY)
                    )
                )
            )
        )

        pkg.afferentCoupling shouldBe 2
        pkg.efferentCoupling shouldBe 2
        pkg.instability shouldBe 0.5
    }

    context("package with multiple classes") {
        val multiClassPkg = Package(
            name = "com.example.multi",
            classes = listOf(
                aClass(
                    name = "com.example.multi.ClassA",
                    methods = listOf(Method("doWork", "()V")),
                    incomingDependencies = setOf(
                        Dependency("com.external.Caller", "com.example.multi.ClassA", DependencyType.DEPENDENCY)
                    ),
                    outgoingDependencies = emptySet()
                ),
                aClass(
                    name = "com.example.multi.ClassB",
                    methods = listOf(Method("process", "(I)I")),
                    incomingDependencies = emptySet(),
                    outgoingDependencies = setOf(
                        Dependency("com.example.multi.ClassB", "com.external.Helper", DependencyType.DEPENDENCY),
                        Dependency("com.example.multi.ClassB", "com.external.Logger", DependencyType.DEPENDENCY)
                    )
                )
            )
        )

        test("sums afferent coupling across all classes") {
            multiClassPkg.afferentCoupling shouldBe 1
        }

        test("sums efferent coupling across all classes") {
            multiClassPkg.efferentCoupling shouldBe 2
        }

        test("calculates instability from aggregate coupling") {
            // I = Ce / (Ca + Ce) = 2 / (1 + 2) = 0.666...
            val expected = 2.0 / 3.0
            abs(multiClassPkg.instability - expected) shouldBe 0.0
        }
    }

    context("nonPrivateClassCount") {
        test("counts classes that are not private") {
            val pkg = Package(
                name = "com.example.mixed",
                classes = listOf(
                    aClass(
                        name = "com.example.mixed.PublicClass",
                        methods = emptyList(),
                        incomingDependencies = emptySet(),
                        outgoingDependencies = emptySet(),
                        visibility = Visibility.PUBLIC
                    ),
                    aClass(
                        name = "com.example.mixed.ProtectedClass",
                        methods = emptyList(),
                        incomingDependencies = emptySet(),
                        outgoingDependencies = emptySet(),
                        visibility = Visibility.PROTECTED
                    ),
                    aClass(
                        name = "com.example.mixed.PackageClass",
                        methods = emptyList(),
                        incomingDependencies = emptySet(),
                        outgoingDependencies = emptySet(),
                        visibility = Visibility.PACKAGE_PRIVATE
                    ),
                    aClass(
                        name = "com.example.mixed.PrivateClass",
                        methods = emptyList(),
                        incomingDependencies = emptySet(),
                        outgoingDependencies = emptySet(),
                        visibility = Visibility.PRIVATE
                    ),
                    aClass(
                        name = "com.example.mixed.AnotherPrivate",
                        methods = emptyList(),
                        incomingDependencies = emptySet(),
                        outgoingDependencies = emptySet(),
                        visibility = Visibility.PRIVATE
                    )
                )
            )

            pkg.nonPrivateClassCount shouldBe 3
        }

        test("returns 0 when all classes are private") {
            val pkg = Package(
                name = "com.example.allprivate",
                classes = listOf(
                    aClass(
                        name = "com.example.allprivate.Private1",
                        methods = emptyList(),
                        incomingDependencies = emptySet(),
                        outgoingDependencies = emptySet(),
                        visibility = Visibility.PRIVATE
                    ),
                    aClass(
                        name = "com.example.allprivate.Private2",
                        methods = emptyList(),
                        incomingDependencies = emptySet(),
                        outgoingDependencies = emptySet(),
                        visibility = Visibility.PRIVATE
                    )
                )
            )

            pkg.nonPrivateClassCount shouldBe 0
        }

        test("returns total count when no classes are private") {
            val pkg = Package(
                name = "com.example.allpublic",
                classes = listOf(
                    aClass(
                        name = "com.example.allpublic.Public1",
                        methods = emptyList(),
                        incomingDependencies = emptySet(),
                        outgoingDependencies = emptySet(),
                        visibility = Visibility.PUBLIC
                    ),
                    aClass(
                        name = "com.example.allpublic.Public2",
                        methods = emptyList(),
                        incomingDependencies = emptySet(),
                        outgoingDependencies = emptySet(),
                        visibility = Visibility.PUBLIC
                    ),
                    aClass(
                        name = "com.example.allpublic.Protected1",
                        methods = emptyList(),
                        incomingDependencies = emptySet(),
                        outgoingDependencies = emptySet(),
                        visibility = Visibility.PROTECTED
                    )
                )
            )

            pkg.nonPrivateClassCount shouldBe 3
        }

        test("returns 0 for empty package") {
            val pkg = Package(
                name = "com.example.empty",
                classes = emptyList()
            )

            pkg.nonPrivateClassCount shouldBe 0
        }
    }

    context("publicClassCount") {
        test("counts only public classes") {
            val pkg = Package(
                name = "com.example.mixed",
                classes = listOf(
                    aClass(
                        name = "com.example.mixed.PublicClass1",
                        methods = emptyList(),
                        incomingDependencies = emptySet(),
                        outgoingDependencies = emptySet(),
                        visibility = Visibility.PUBLIC
                    ),
                    aClass(
                        name = "com.example.mixed.ProtectedClass",
                        methods = emptyList(),
                        incomingDependencies = emptySet(),
                        outgoingDependencies = emptySet(),
                        visibility = Visibility.PROTECTED
                    ),
                    aClass(
                        name = "com.example.mixed.PackageClass",
                        methods = emptyList(),
                        incomingDependencies = emptySet(),
                        outgoingDependencies = emptySet(),
                        visibility = Visibility.PACKAGE_PRIVATE
                    ),
                    aClass(
                        name = "com.example.mixed.PublicClass2",
                        methods = emptyList(),
                        incomingDependencies = emptySet(),
                        outgoingDependencies = emptySet(),
                        visibility = Visibility.PUBLIC
                    ),
                    aClass(
                        name = "com.example.mixed.PrivateClass",
                        methods = emptyList(),
                        incomingDependencies = emptySet(),
                        outgoingDependencies = emptySet(),
                        visibility = Visibility.PRIVATE
                    )
                )
            )

            pkg.publicClassCount shouldBe 2
        }

        test("returns 0 when no public classes") {
            val pkg = Package(
                name = "com.example.nopublic",
                classes = listOf(
                    aClass(
                        name = "com.example.nopublic.Private1",
                        methods = emptyList(),
                        incomingDependencies = emptySet(),
                        outgoingDependencies = emptySet(),
                        visibility = Visibility.PRIVATE
                    ),
                    aClass(
                        name = "com.example.nopublic.Protected1",
                        methods = emptyList(),
                        incomingDependencies = emptySet(),
                        outgoingDependencies = emptySet(),
                        visibility = Visibility.PROTECTED
                    )
                )
            )

            pkg.publicClassCount shouldBe 0
        }

        test("returns 0 for empty package") {
            val pkg = Package(
                name = "com.example.empty",
                classes = emptyList()
            )

            pkg.publicClassCount shouldBe 0
        }
    }
})
