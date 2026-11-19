package com.jarlens.analyzer

import com.jarlens.FixtureJar
import com.jarlens.model.DependencyType
import com.jarlens.model.graph.InheritanceKind
import com.jarlens.model.graph.JarInfo
import com.jarlens.parser.ParsedClass
import com.jarlens.parser.ResolveAndShape
import com.jarlens.parser.TypeConverter
import com.jarlens.pipeline.PipelineRun
import com.jarlens.pipeline.PipelineRunner
import com.jarlens.tools.FRAMEWORK_SERVICES
import com.jarlens.tools.JAVA_FIXTURE_PACKAGES
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

/**
 * The code graph of the Java fixture JAR equals the data of 0.7.1 it is built next to (18-03 step 1): the dependency
 * sets of every class, the package dependencies, nesting and inheritance.
 */
class CodeGraphsTest : FunSpec({

    val jar = FixtureJar.build(JAVA_FIXTURE_PACKAGES, FRAMEWORK_SERVICES)
    val results = PipelineRunner().run(PackageAnalyzer().pipeline(jar.path))
        .shouldBeInstanceOf<PipelineRun.Completed>().results
    val graph = results[ModelAndStructure.CODE_GRAPH]
    val packages = results[ModelAndStructure.PACKAGES]

    test("packages and classes are the nodes, in the order of the domain model") {
        graph.packages().map { it.name } shouldBe packages.map { it.name }
        graph.packages().map { pkg -> graph.classesOf(pkg).map { it.name } } shouldBe
            packages.map { pkg -> pkg.classes.map { it.name } }
        graph.classes().map { it.element } shouldBe packages.flatMap { it.classes }
    }

    test("every class depends on the classes of its typed dependencies inside the JAR, with their strength") {
        val shaped = results[ResolveAndShape.SHAPED]
        val dependents = HashMap<String, MutableSet<Pair<String, DependencyType>>>()
        shaped.forEach { parsed ->
            val name = TypeConverter.internalToClassName(parsed.name)
            val expected = parsed.typedDependencies
                .map { (to, type) -> TypeConverter.internalToClassName(to) to type }
                .filter { (to, _) -> to != name && graph.classNamed(to) != null }
            graph.dependenciesOf(name).map { (to, strength) -> to to strength } shouldBe expected
            expected.forEach { (to, type) -> dependents.getOrPut(to) { mutableSetOf() }.add(name to type) }
        }
        packages.flatMap { it.classes }.forEach { cls ->
            val node = checkNotNull(graph.classNamed(cls.name))
            graph.dependentsOf(node).map { (from, strength) -> from.name to strength }.toSet() shouldBe
                dependents[cls.name].orEmpty()
        }
    }

    test("the package edges count the class edges between two packages, in the order of the classes") {
        val expected = LinkedHashMap<Pair<String, String>, Int>()
        graph.classes().forEach { from ->
            graph.dependenciesOf(from).keys.forEach { to ->
                val key = from.name.substringBeforeLast('.', "") to to.name.substringBeforeLast('.', "")
                if (key.first != key.second) expected.merge(key, 1, Int::plus)
            }
        }
        graph.packageDependencies().map { Triple(it.from, it.to, it.classCount) } shouldBe
            expected.map { (key, count) -> Triple(key.first, key.second, count) }
    }

    test("nested classes hang off their outer class, supertypes inside the JAR are linked") {
        fun node(name: String) = checkNotNull(graph.classNamed(name))

        graph.nestedClassesOf(node("fixtures.framework.Outer")).map { it.name } shouldBe
            listOf("fixtures.framework.Outer\$Registered")
        graph.supertypesOf(node("fixtures.inherit.Sub")).mapKeys { it.key.name } shouldBe
            mapOf("fixtures.inherit.Base" to InheritanceKind.EXTENDS)
        graph.supertypesOf(node("fixtures.inherit.Polite")).mapKeys { it.key.name } shouldBe
            mapOf("fixtures.inherit.Greeting" to InheritanceKind.IMPLEMENTS)
        graph.supertypesOf(node("fixtures.framework.Outer\$Registered")).mapKeys { it.key.name } shouldBe
            mapOf("fixtures.framework.Plugin" to InheritanceKind.IMPLEMENTS)
    }

    test("the JAR is the graph: its file name and service entries") {
        graph.jar.name shouldBe jar.name
        graph.jar.serviceEntries shouldBe setOf(
            "fixtures/framework/JsonPlugin",
            "fixtures/framework/Outer\$Registered",
            "fixtures/framework/Missing"
        )
    }

    context("hand-made parsed classes") {
        fun parsed(name: String, vararg dependencies: Pair<String, DependencyType>) =
            ParsedClass(name, null, emptyList(), emptyList(), emptySet(), mapOf(*dependencies), null)

        val shaped = listOf(
            parsed(
                "com/a/A",
                "com/a/A" to DependencyType.DEPENDENCY,
                "com/b/B" to DependencyType.COMPOSITION,
                "Top" to DependencyType.DEPENDENCY,
                "java/lang/String" to DependencyType.DEPENDENCY
            ),
            parsed("com/b/B"),
            parsed("Top")
        )
        val packages = DomainModel.build(shaped)
        val handMade = CodeGraphs.build(packages, shaped, JarInfo("hand.jar", emptySet()))

        test("a class depends on classes of the JAR other than itself, not on classes outside the JAR") {
            handMade.dependenciesOf("com.a.A") shouldBe
                mapOf("com.b.B" to DependencyType.COMPOSITION, "Top" to DependencyType.DEPENDENCY)
        }

        test("the package edges leave out dependencies on the default package and inside a package") {
            handMade.packageDependencies().map { Triple(it.from, it.to, it.classCount) } shouldBe
                listOf(Triple("com.a", "com.b", 1))
        }
    }
})
