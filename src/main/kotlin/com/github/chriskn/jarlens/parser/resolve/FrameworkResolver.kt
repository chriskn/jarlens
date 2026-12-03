package com.github.chriskn.jarlens.parser.resolve

import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.parser.ParsedClass
import com.github.chriskn.jarlens.parser.ParsedMethod
import com.github.chriskn.jarlens.parser.resolve.FrameworkAnnotations.Level
import org.objectweb.asm.Type

/**
 * Sets how each class is created by a framework rather than by code of the JAR (Framework Instantiated),
 * then drops the recorded annotations. Reasons, in this order:
 * - `services`: listed in a `META-INF/services` file;
 * - `spi-factory`: returned by a public method of a `services` class (interfaces and abstract classes too);
 * - `bean`: returned by a bean-factory method (`@Bean`, `@Produces`);
 * - `annotation:<Name>`: the first framework annotation on the class, then its methods, then its fields.
 *
 * Runs before any class is merged, so nested classes inherit nothing from their outer class.
 */
object FrameworkResolver {
    const val SERVICES = "services"
    const val SPI_FACTORY = "spi-factory"
    const val BEAN = "bean"
    private const val ANNOTATION = "annotation:"

    /**
     * @param serviceEntries internal names listed in the JAR's `META-INF/services` files
     * @param isExcluded classes removed by `--exclude`; they are not reported and create nothing
     */
    fun resolve(
        classes: List<ParsedClass>,
        serviceEntries: Set<String>,
        annotations: FrameworkAnnotations,
        isExcluded: (String) -> Boolean
    ): List<ParsedClass> {
        val included = classes.filterNot { isExcluded(it.name) }
        val inJar = included.mapTo(HashSet()) { it.name }
        val services = serviceEntries.filterTo(HashSet()) { it in inJar }
        val spiCreated = HashSet<String>()
        val beans = HashSet<String>()

        included.forEach { cls ->
            cls.methods.forEach { method ->
                val returned = returnedClass(method.descriptor) ?: return@forEach
                val returnsOtherJarClass = returned != cls.name && returned in inJar
                if (cls.name in services && isFactoryMethod(method) && returnsOtherJarClass) {
                    spiCreated.add(returned)
                }
                if (isDeclared(method) && method.annotations.any { annotations.match(Level.BEAN, it) != null }) {
                    beans.add(returned)
                }
            }
        }

        return classes.map { cls ->
            val reasons = if (cls.name in inJar) {
                listOfNotNull(
                    SERVICES.takeIf { cls.name in services },
                    SPI_FACTORY.takeIf { cls.name in spiCreated },
                    BEAN.takeIf { cls.name in beans },
                    annotationReason(cls, annotations)
                )
            } else {
                emptyList()
            }
            cls.copy(
                frameworkReasons = reasons,
                annotations = emptyList(),
                methods = cls.methods.map { it.copy(annotations = emptyList()) },
                fields = cls.fields.map { it.copy(annotations = emptyList()) }
            )
        }
    }

    /**
     * The reasons of classes merged into one (`--merge-nested`), the top-level class first: all reasons
     * in their fixed order, with the first member's annotation reason.
     */
    fun merge(memberReasons: List<List<String>>): List<String> {
        val all = memberReasons.flatten()
        return listOfNotNull(
            SERVICES.takeIf { it in all },
            SPI_FACTORY.takeIf { it in all },
            BEAN.takeIf { it in all },
            all.firstOrNull { it.startsWith(ANNOTATION) }
        )
    }

    /** First match: class annotations, then method annotations, then field annotations. */
    private fun annotationReason(cls: ParsedClass, annotations: FrameworkAnnotations): String? {
        val name = cls.annotations.firstNotNullOfOrNull { annotations.match(Level.CLASS, it) }
            ?: cls.methods.filter(::isDeclared).firstNotNullOfOrNull { method ->
                method.annotations.firstNotNullOfOrNull { annotations.match(Level.METHOD, it) }
            }
            ?: cls.fields.firstNotNullOfOrNull { field ->
                field.annotations.firstNotNullOfOrNull { annotations.match(Level.FIELD, it) }
            }
        return name?.let { ANNOTATION + it }
    }

    /** Public, not a constructor. Static, synthetic and bridge methods count, as in the prototype. */
    private fun isFactoryMethod(method: ParsedMethod) =
        method.visibility == Visibility.PUBLIC && method.name != "<init>"

    /** Annotations of lambda bodies and synthetic methods are ignored. */
    private fun isDeclared(method: ParsedMethod) = !method.isSynthetic && !Method.isLambdaName(method.name)

    /** The class a method returns (internal name), null for void, primitives and arrays. */
    private fun returnedClass(descriptor: String): String? =
        Type.getReturnType(descriptor).takeIf { it.sort == Type.OBJECT }?.internalName
}
