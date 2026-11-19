package com.jarlens.model.graph

import com.jarlens.model.DependencyType
import com.jarlens.model.PackageDependency
import com.jarlens.testdata.aClass
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class CodeGraphTest : FunSpec({

    val app = PackageNode("app")
    val lib = PackageNode("lib")
    val service = ClassNode(aClass("app.Service"))
    val inner = ClassNode(aClass("app.Service\$Inner"))
    val base = ClassNode(aClass("lib.Base"))
    val api = ClassNode(aClass("lib.Api"))
    val graph = CodeGraph.Builder()
        .addPackage(app).addPackage(lib)
        .addClass(app, service).addClass(app, inner).addClass(lib, base).addClass(lib, api)
        .nests(service, inner)
        .inherits(service, base, InheritanceKind.EXTENDS)
        .inherits(service, api, InheritanceKind.IMPLEMENTS)
        .dependsOn(service, base, DependencyType.INHERITANCE)
        .dependsOn(service, api, DependencyType.INHERITANCE)
        .dependsOn(inner, base, DependencyType.DEPENDENCY)
        .packageDependsOn(app, lib, 3)
        .build(JarInfo("app.jar", setOf("app/Service")))

    test("packages and classes in the order they were added") {
        graph.packages() shouldBe listOf(app, lib)
        graph.classes().map { it.name } shouldBe listOf("app.Service", "app.Service\$Inner", "lib.Base", "lib.Api")
        graph.classesOf(lib).map { it.name } shouldBe listOf("lib.Base", "lib.Api")
        graph.classNamed("lib.Api") shouldBe api
        graph.classNamed("lib.Missing") shouldBe null
    }

    test("dependencies and dependents with their strength") {
        val inheritance = DependencyType.INHERITANCE
        graph.dependenciesOf(service) shouldBe mapOf(base to inheritance, api to inheritance)
        graph.dependentsOf(base) shouldBe mapOf(service to inheritance, inner to DependencyType.DEPENDENCY)
        graph.dependenciesOf(base) shouldBe emptyMap()
    }

    test("nesting, inheritance and package dependencies") {
        graph.nestedClassesOf(service) shouldBe listOf(inner)
        graph.supertypesOf(service) shouldBe mapOf(base to InheritanceKind.EXTENDS, api to InheritanceKind.IMPLEMENTS)
        graph.packageDependencies() shouldBe listOf(PackageDependency("app", "lib", 3))
        graph.jar shouldBe JarInfo("app.jar", setOf("app/Service"))
    }

    test("the views show one kind of node and edge each") {
        val classView = graph.classDependencyGraph()
        classView.vertexSet() shouldBe setOf(service, inner, base, api)
        classView.edgeSet().size shouldBe 3

        val packageView = graph.packageGraph()
        packageView.vertexSet() shouldBe setOf(app, lib)
        packageView.edgeSet().map { (it as PackageDependsOn).count } shouldBe listOf(3)
    }

    test("the graph is read-only") {
        shouldThrow<UnsupportedOperationException> { graph.classDependencyGraph().addVertex(PackageNode("other")) }
    }

    test("a class node is equal by the class name") {
        ClassNode(aClass("app.Service", isAbstract = true)) shouldBe service
        ClassNode(aClass("app.Service")).hashCode() shouldBe service.hashCode()
        service.toString() shouldBe "ClassNode(app.Service)"
    }
})
