package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.model.code.Field
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.nonPrivateClassCount
import com.github.chriskn.jarlens.testdata.nonPrivateMethodCount
import com.github.chriskn.jarlens.testdata.publicClassCount
import com.github.chriskn.jarlens.testdata.publicMethodCount
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class VisibilityMetricsTest : FunSpec({

    context("nonPrivateMethodCount") {
        test("counts methods that are not private") {
            val cls = aClass(
                name = "com.example.MixedVisibility",
                methods = listOf(
                    Method("publicMethod", "()V", visibility = Visibility.PUBLIC),
                    Method("protectedMethod", "()V", visibility = Visibility.PROTECTED),
                    Method("packageMethod", "()V", visibility = Visibility.PACKAGE_PRIVATE),
                    Method("privateMethod", "()V", visibility = Visibility.PRIVATE),
                    Method("anotherPrivate", "()V", visibility = Visibility.PRIVATE)
                ),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            cls.nonPrivateMethodCount shouldBe 3
        }

        test("returns 0 when all methods are private") {
            val cls = aClass(
                name = "com.example.AllPrivate",
                methods = listOf(
                    Method("private1", "()V", visibility = Visibility.PRIVATE),
                    Method("private2", "()V", visibility = Visibility.PRIVATE)
                ),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            cls.nonPrivateMethodCount shouldBe 0
        }

        test("returns count when no methods are private") {
            val cls = aClass(
                name = "com.example.AllPublic",
                methods = listOf(
                    Method("public1", "()V", visibility = Visibility.PUBLIC),
                    Method("public2", "()V", visibility = Visibility.PUBLIC),
                    Method("protected1", "()V", visibility = Visibility.PROTECTED)
                ),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            cls.nonPrivateMethodCount shouldBe 3
        }
    }

    context("publicMethodCount") {
        test("counts only public methods") {
            val cls = aClass(
                name = "com.example.MixedVisibility",
                methods = listOf(
                    Method("publicMethod1", "()V", visibility = Visibility.PUBLIC),
                    Method("protectedMethod", "()V", visibility = Visibility.PROTECTED),
                    Method("packageMethod", "()V", visibility = Visibility.PACKAGE_PRIVATE),
                    Method("publicMethod2", "()V", visibility = Visibility.PUBLIC),
                    Method("privateMethod", "()V", visibility = Visibility.PRIVATE)
                ),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            cls.publicMethodCount shouldBe 2
        }

        test("returns 0 when no public methods") {
            val cls = aClass(
                name = "com.example.NoPublic",
                methods = listOf(
                    Method("private1", "()V", visibility = Visibility.PRIVATE),
                    Method("protected1", "()V", visibility = Visibility.PROTECTED)
                ),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            cls.publicMethodCount shouldBe 0
        }
    }

    context("publicMethodCount includes non-synthetic constructors") {
        test("public constructor counted in publicMethodCount") {
            val cls = classWithMethods(
                "com.example.MyClass",
                fields = emptyList(),
                methods = listOf(
                    Method("<init>", "()V", visibility = Visibility.PUBLIC),
                    Method("work", "()V", visibility = Visibility.PRIVATE)
                )
            )
            cls.publicMethodCount shouldBe 1
        }

        test("private constructor not counted in publicMethodCount") {
            val cls = classWithMethods(
                "com.example.MyClass",
                fields = emptyList(),
                methods = listOf(
                    Method("<init>", "()V", visibility = Visibility.PRIVATE),
                    Method("work", "()V", visibility = Visibility.PUBLIC)
                )
            )
            cls.publicMethodCount shouldBe 1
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
