package com.github.chriskn.jarlens.architecture

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.JarFixture
import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.JavaClasses
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.ints.shouldBeGreaterThan

private const val ROOT = "com.github.chriskn.jarlens"
private const val MIN_SPECS = 50

/** The packages whose reader specs read a JAR as their input: a `XTest` there may build one. */
private const val READER_PACKAGE = "$ROOT.reader"

private val FIXTURE_JAR_HELPERS = setOf(FixtureJar::class.java.name, JarFixture::class.java.name)

private val testClasses: JavaClasses = ClassFileImporter()
    .withImportOption(ImportOption.OnlyIncludeTests())
    .importPackages(ROOT)

private val mainClasses: JavaClasses = ClassFileImporter()
    .withImportOption(ImportOption.DoNotIncludeTests())
    .importPackages(ROOT)

/** The class a nested or compiler-derived class belongs to: `a.B$1` and `a.B$c` are parts of `a.B`. */
private fun JavaClass.topLevelName(): String = name.substringBefore('$')

private fun JavaClass.isTopLevel(): Boolean = '$' !in name

/** The specs: top level classes of the tests that are Kotest specs. */
private val specs: List<JavaClass> = testClasses.filter { it.isTopLevel() && it.isAssignableTo(FunSpec::class.java) }

/** Packages of the classes of `main` by simple name; the file facades of top level functions are no classes of it. */
private val mainPackagesByName: Map<String, Set<String>> = mainClasses
    .filter { it.isTopLevel() && !it.simpleName.endsWith("Kt") }
    .groupBy({ it.simpleName }, { it.packageName })
    .mapValues { it.value.toSet() }

/** The class of `main` a spec is named after: `XTest` and `XIntegrationTest` are about `X`. */
private fun testedName(spec: JavaClass): String? = listOf("IntegrationTest", "Test")
    .firstOrNull { spec.simpleName.endsWith(it) }
    ?.let { spec.simpleName.removeSuffix(it) }

/**
 * The rules of the names and places of the specs (`CONVENTIONS.md`, `TESTING.md`): a spec named after a class lies in
 * its package, an `XTest` builds its data by hand, and the suffix `UnitTest` is not used.
 */
class ArchStructureTest : FunSpec({

    test("the import sees the specs, so that an empty import cannot pass") {
        specs.size shouldBeGreaterThan MIN_SPECS
    }

    test("a spec named after a class of main lies in the package of that class") {
        val misplaced = specs.mapNotNull { spec ->
            val packages = testedName(spec)?.let { mainPackagesByName[it] }
            if (packages != null && spec.packageName !in packages) {
                "${spec.name} is named after a class of ${packages.joinToString()}"
            } else {
                null
            }
        }

        misplaced.shouldBeEmpty()
    }

    test("a spec XTest named after a class of main builds its data by hand and reads no JAR") {
        val readers = specs.filter { spec ->
            spec.simpleName.endsWith("Test") &&
                !spec.simpleName.endsWith("IntegrationTest") &&
                !spec.simpleName.endsWith("RegressionTest") &&
                mainPackagesByName.containsKey(testedName(spec)) &&
                spec.packageName != READER_PACKAGE
        }.filter { spec ->
            testClasses
                .filter { it.topLevelName() == spec.name }
                .flatMap { it.directDependenciesFromSelf }
                .any { it.targetClass.name in FIXTURE_JAR_HELPERS }
        }

        readers.map { it.name }.shouldBeEmpty()
    }

    test("no spec is named UnitTest") {
        specs.filter { it.simpleName.endsWith("UnitTest") }.map { it.name }.shouldBeEmpty()
    }
})
