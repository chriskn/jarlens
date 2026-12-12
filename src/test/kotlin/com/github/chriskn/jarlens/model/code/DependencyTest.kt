package com.github.chriskn.jarlens.model.code

import com.github.chriskn.jarlens.testdata.Dependency
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.incomingDependencies
import com.github.chriskn.jarlens.testdata.outgoingDependencies
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

class DependencyTest : StringSpec({

    "dependency connects two classes with a type" {
        val dep = Dependency(
            from = "com.example.Service",
            to = "com.example.Repository",
            type = DependencyType.DEPENDENCY
        )

        dep.from shouldBe "com.example.Service"
        dep.to shouldBe "com.example.Repository"
        dep.type shouldBe DependencyType.DEPENDENCY
    }

    "dependencies with same properties are equal" {
        val dep1 = Dependency("A", "B", DependencyType.INHERITANCE)
        val dep2 = Dependency("A", "B", DependencyType.INHERITANCE)

        dep1 shouldBe dep2
        dep1.hashCode() shouldBe dep2.hashCode()
    }

    "dependencies with different types are not equal" {
        val inheritance = Dependency("A", "B", DependencyType.INHERITANCE)
        val methodCall = Dependency("A", "B", DependencyType.DEPENDENCY)

        inheritance shouldNotBe methodCall
    }

    "all dependency types are represented" {
        DependencyType.values().size shouldBe 4
        DependencyType.values().toSet() shouldBe setOf(
            DependencyType.INHERITANCE,
            DependencyType.COMPOSITION,
            DependencyType.DEPENDENCY,
            DependencyType.ANNOTATION
        )
    }

    "method has name and descriptor" {
        val method = Method(
            name = "calculateTotal",
            descriptor = "(II)I"
        )

        method.name shouldBe "calculateTotal"
        method.descriptor shouldBe "(II)I"
    }

    "class contains methods and dependencies" {
        val clazz = aClass(
            name = "com.example.Calculator",
            methods = listOf(
                Method("add", "(II)I"),
                Method("subtract", "(II)I")
            ),
            incomingDependencies = setOf(
                Dependency("com.example.Controller", "com.example.Calculator", DependencyType.DEPENDENCY)
            ),
            outgoingDependencies = setOf(
                Dependency("com.example.Calculator", "com.example.Logger", DependencyType.DEPENDENCY)
            )
        )

        clazz.name shouldBe "com.example.Calculator"
        clazz.methods.size shouldBe 2
        clazz.incomingDependencies.size shouldBe 1
        clazz.outgoingDependencies.size shouldBe 1
    }
})
