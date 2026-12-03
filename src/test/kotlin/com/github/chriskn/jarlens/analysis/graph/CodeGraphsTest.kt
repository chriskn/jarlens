package com.github.chriskn.jarlens.analysis.graph

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.analysis.run.AnalysisPipeline
import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.graph.JarInfo
import com.github.chriskn.jarlens.parser.InnerClassInfo
import com.github.chriskn.jarlens.parser.ParsedClass
import com.github.chriskn.jarlens.parser.ResolveAndFilterStages
import com.github.chriskn.jarlens.parser.asm.TypeConverter
import com.github.chriskn.jarlens.pipeline.PipelineRun
import com.github.chriskn.jarlens.pipeline.PipelineRunner
import com.github.chriskn.jarlens.tools.FRAMEWORK_SERVICES
import com.github.chriskn.jarlens.tools.JAVA_FIXTURE_PACKAGES
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

/**
 * The code graph of the Java fixture JAR equals the data of 0.7.1 it is built next to (18-03 step 1): the dependency
 * sets of every class, the package dependencies, nesting and inheritance.
 */
class CodeGraphsTest : FunSpec({

    val jar = FixtureJar.build(JAVA_FIXTURE_PACKAGES, FRAMEWORK_SERVICES)
    val results = PipelineRunner().run(AnalysisPipeline().pipeline(jar.path))
        .shouldBeInstanceOf<PipelineRun.Completed>().results
    val graph = results[GraphStages.CODE_GRAPH]
    val packages = results[GraphStages.PACKAGES]

    test("packages and classes are the nodes, in the order of the domain model") {
        graph.packages().map { it.name } shouldBe packages.map { it.name }
        graph.classes().map { it.element } shouldBe packages.flatMap { it.classes }
    }

    test("every class depends on the classes of its typed dependencies inside the JAR, with their strength") {
        val analysedClasses = results[ResolveAndFilterStages.ANALYSED_CLASSES]
        val dependents = HashMap<String, MutableSet<Pair<String, DependencyType>>>()
        analysedClasses.forEach { parsed ->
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

        val analysedClasses = listOf(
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
        val packages = DomainModel.build(analysedClasses)
        val handMade = CodeGraphs.build(packages, analysedClasses, JarInfo("hand.jar", emptySet()))

        test("a nested class is nested in its outer class, also when the outer class was an anonymous class") {
            fun nested(name: String, outer: String?) = ParsedClass(
                name,
                null,
                emptyList(),
                emptyList(),
                emptySet(),
                emptyMap(),
                InnerClassInfo(outer, name.substringAfterLast('$'), isAnonymous = false, isLocal = outer == null)
            )

            val classes = listOf(
                parsed("com/a/Outer"),
                nested("com/a/Outer\$Inner", "com/a/Outer"),
                nested("com/a/Outer\$Inner\$Deep", "com/a/Outer\$Inner"),
                // The anonymous class Outer$1 is merged into Outer, so its member class has no outer node of its own.
                nested("com/a/Outer\$1\$Member", "com/a/Outer\$1"),
                parsed("com/a/Other")
            )
            val nesting = CodeGraphs.build(DomainModel.build(classes), classes, JarInfo("nest.jar", emptySet()))

            nesting.outermostClassName("com.a.Outer\$Inner") shouldBe "com.a.Outer"
            nesting.outermostClassName("com.a.Outer\$Inner\$Deep") shouldBe "com.a.Outer"
            nesting.outermostClassName("com.a.Outer\$1\$Member") shouldBe "com.a.Outer"
            nesting.outermostClassName("com.a.Other") shouldBe "com.a.Other"
        }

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
