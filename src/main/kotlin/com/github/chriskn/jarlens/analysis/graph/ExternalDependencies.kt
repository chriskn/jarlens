package com.github.chriskn.jarlens.analysis.graph

import com.github.chriskn.jarlens.model.code.ExternalDependency
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.parser.ParsedClass
import com.github.chriskn.jarlens.parser.asm.TypeConverter

/**
 * The ExternalDependencies step of the Model stage: the dependencies of the classes of the result on classes that are
 * not in the JAR, class by class in the order of the domain model. A class of the JAR that the analysis leaves out
 * (an `--exclude` class, a Kotlin artifact) is not external.
 */
internal object ExternalDependencies {

    fun build(
        packages: List<Package>,
        analysedClasses: List<ParsedClass>,
        jarClasses: List<ParsedClass>
    ): List<ExternalDependency> {
        // a merged pseudo class (`$Foo` for `$Foo$Bar`) is a class of the result but not of the JAR
        val inJar = jarClasses.mapTo(HashSet()) { it.name }.also { names -> analysedClasses.mapTo(names) { it.name } }
        val parsedByName = analysedClasses.associateBy { TypeConverter.internalToClassName(it.name) }
        return packages.flatMap { it.classes }.flatMap { cls ->
            val parsed = parsedByName.getValue(cls.name)
            parsed.typedDependencies.filterKeys { it !in inJar }.map { (internalName, type) ->
                val to = TypeConverter.internalToClassName(internalName)
                ExternalDependency(
                    from = cls.name,
                    to = to,
                    toPackage = to.substringBeforeLast('.', ""),
                    type = type,
                    weight = parsed.dependencyWeights[internalName]?.coerceAtLeast(1) ?: 1,
                    jdk = ExternalDependency.isJdk(to)
                )
            }
        }
    }
}
