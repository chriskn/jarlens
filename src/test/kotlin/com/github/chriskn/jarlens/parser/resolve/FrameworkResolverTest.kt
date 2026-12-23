package com.github.chriskn.jarlens.parser.resolve

import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.parser.InnerClassInfo
import com.github.chriskn.jarlens.parser.ParsedClass
import com.github.chriskn.jarlens.parser.ParsedField
import com.github.chriskn.jarlens.parser.ParsedMethod
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val P = "com/example/"

private const val COMPONENT = "Lorg/springframework/stereotype/Component;"
private const val CONFIGURATION = "Lorg/springframework/context/annotation/Configuration;"
private const val BEAN = "Lorg/springframework/context/annotation/Bean;"
private const val GET = "Ljakarta/ws/rs/GET;"
private const val NAMED = "Ljakarta/inject/Named;"
private const val JSON_PROPERTY = "Lcom/fasterxml/jackson/annotation/JsonProperty;"
private const val DEPRECATED = "Ljava/lang/Deprecated;"

private fun cls(
    name: String,
    annotations: List<String> = emptyList(),
    methods: List<ParsedMethod> = emptyList(),
    fields: List<ParsedField> = emptyList()
) = ParsedClass(
    name = P + name,
    superName = "java/lang/Object",
    interfaces = emptyList(),
    methods = methods,
    dependencies = emptySet(),
    typedDependencies = emptyMap(),
    innerClassInfo = null,
    fields = fields,
    annotations = annotations
)

/**
 * A method returning [returns]: a primitive or array descriptor, an internal name, or a class of the example
 * package. Static methods are not modelled: the resolver treats them like instance methods.
 */
private fun method(
    name: String,
    returns: String = "V",
    visibility: Visibility = Visibility.PUBLIC,
    annotations: List<String> = emptyList(),
    isSynthetic: Boolean = false
) = ParsedMethod(
    name = name,
    descriptor = "()" + when {
        returns.length == 1 || returns.startsWith("[") -> returns
        returns.contains('/') -> "L$returns;"
        else -> "L$P$returns;"
    },
    dependencies = emptySet(),
    visibility = visibility,
    isSynthetic = isSynthetic,
    annotations = annotations
)

/** A class with framework reasons, for the merge; anonymous classes are enclosed by their name's prefix. */
private fun withReasons(name: String, reasons: List<String>, isAnonymous: Boolean = false) = ParsedClass(
    name = P + name,
    superName = "java/lang/Object",
    interfaces = emptyList(),
    methods = emptyList(),
    dependencies = emptySet(),
    typedDependencies = emptyMap(),
    innerClassInfo = InnerClassInfo(outerName = null, innerName = null, isAnonymous = true, isLocal = false)
        .takeIf { isAnonymous },
    enclosingClass = (P + name.substringBefore('$')).takeIf { isAnonymous },
    frameworkReasons = reasons
)

private fun field(name: String, annotations: List<String>) =
    ParsedField(name = name, descriptor = "Ljava/lang/String;", annotations = annotations)

private fun resolve(
    classes: List<ParsedClass>,
    services: Set<String> = emptySet(),
    annotations: FrameworkAnnotations = FrameworkAnnotations.DEFAULT,
    isExcluded: (String) -> Boolean = { false }
): Map<String, List<String>> =
    FrameworkResolver.resolve(classes, services.map { P + it }.toSet(), annotations, isExcluded)
        .associate { it.name.removePrefix(P) to it.frameworkReasons }

class FrameworkResolverTest : FunSpec({

    context("injection") {
        test("@Inject on a constructor marks the class") {
            val constructor = method("<init>", annotations = listOf("Ljakarta/inject/Inject;"))

            resolve(listOf(cls("Service", methods = listOf(constructor)))) shouldBe
                mapOf("Service" to listOf("annotation:Inject"))
        }
    }

    context("services") {
        test("a class listed in META-INF/services is framework-instantiated") {
            resolve(listOf(cls("JsonPlugin"), cls("Other")), services = setOf("JsonPlugin")) shouldBe mapOf(
                "JsonPlugin" to listOf("services"),
                "Other" to emptyList()
            )
        }

        test("a listed class that is excluded is not reported") {
            val reasons = resolve(
                listOf(cls("JsonPlugin")),
                services = setOf("JsonPlugin"),
                isExcluded = { it == P + "JsonPlugin" }
            )
            reasons["JsonPlugin"] shouldBe emptyList()
        }
    }

    context("spi-factory") {
        val codec = cls("Codec")
        val settings = cls("Settings")
        val helper = cls("Helper")

        test("public methods of a services class create the classes they return") {
            val plugin = cls(
                "JsonPlugin",
                methods = listOf(
                    method("codec", returns = "Codec"),
                    method("settings", returns = "Settings")
                )
            )
            val reasons = resolve(listOf(plugin, codec, settings), services = setOf("JsonPlugin"))

            reasons["Codec"] shouldBe listOf("spi-factory")
            reasons["Settings"] shouldBe listOf("spi-factory")
        }

        test("own type, non-public methods, constructors and outside types do not count") {
            val plugin = cls(
                "JsonPlugin",
                methods = listOf(
                    method("self", returns = "JsonPlugin"),
                    method("helper", returns = "Helper", visibility = Visibility.PRIVATE),
                    method("<init>"),
                    method("name", returns = "java/lang/String"),
                    method("ids", returns = "[I")
                )
            )
            val reasons = resolve(listOf(plugin, helper), services = setOf("JsonPlugin"))

            reasons["JsonPlugin"] shouldBe listOf("services")
            reasons["Helper"] shouldBe emptyList()
        }

        test("a services entry that is not in the JAR or excluded creates nothing") {
            val excluded = cls("Excluded", methods = listOf(method("codec", returns = "Codec")))
            val reasons = resolve(
                listOf(excluded, codec),
                services = setOf("Excluded", "Missing"),
                isExcluded = { it == P + "Excluded" }
            )

            reasons["Codec"] shouldBe emptyList()
        }

        test("a class that is both listed and created gets both reasons in order") {
            val registry = cls("Registry", methods = listOf(method("plugin", returns = "JsonPlugin")))
            val plugin = cls("JsonPlugin")
            val reasons = resolve(listOf(registry, plugin), services = setOf("Registry", "JsonPlugin"))

            reasons["JsonPlugin"] shouldBe listOf("services", "spi-factory")
        }
    }

    context("bean") {
        test("the return type of a @Bean method is created by the framework; the declaring class is not") {
            val config =
                cls("AppConfig", methods = listOf(method("clock", returns = "Clock", annotations = listOf(BEAN))))
            val reasons = resolve(listOf(config, cls("Clock")))

            reasons["Clock"] shouldBe listOf("bean")
            // The declaring class gets the method annotation, not the bean reason
            reasons["AppConfig"] shouldBe listOf("annotation:Bean")
        }

        test("a synthetic method's annotations are ignored") {
            val config = cls(
                "AppConfig",
                methods = listOf(method("clock", returns = "Clock", annotations = listOf(BEAN), isSynthetic = true))
            )
            resolve(listOf(config, cls("Clock"))) shouldBe mapOf("AppConfig" to emptyList(), "Clock" to emptyList())
        }
    }

    context("annotations") {
        test("class, method and field annotations each have their own list") {
            val reasons = resolve(
                listOf(
                    cls("Greeter", annotations = listOf(COMPONENT)),
                    cls("Endpoint", methods = listOf(method("list", annotations = listOf(GET)))),
                    cls("Order", fields = listOf(field("id", listOf(JSON_PROPERTY)))),
                    cls("Line", methods = listOf(method("getId", annotations = listOf(JSON_PROPERTY))))
                )
            )

            reasons shouldBe mapOf(
                "Greeter" to listOf("annotation:Component"),
                "Endpoint" to listOf("annotation:GET"),
                "Order" to listOf("annotation:JsonProperty"),
                "Line" to emptyList()
            )
        }

        test("only the first match is reported: class, then methods, then fields") {
            val config = cls(
                "AppConfig",
                annotations = listOf(DEPRECATED, CONFIGURATION, COMPONENT),
                methods = listOf(method("clock", annotations = listOf(BEAN))),
                fields = listOf(field("name", listOf(JSON_PROPERTY)))
            )
            val endpoint = cls(
                "Endpoint",
                methods = listOf(method("list", annotations = listOf(GET))),
                fields = listOf(field("name", listOf(JSON_PROPERTY)))
            )
            val reasons = resolve(listOf(config, endpoint))

            reasons["AppConfig"] shouldBe listOf("annotation:Configuration")
            reasons["Endpoint"] shouldBe listOf("annotation:GET")
        }

        test("CLASS-retention annotations count like RUNTIME ones") {
            // The parser records visible and invisible annotations alike; Named is CLASS retention in some APIs
            val reasons = resolve(listOf(cls("Injected", annotations = listOf(NAMED))))

            reasons["Injected"] shouldBe listOf("annotation:Named")
        }

        test("annotations on lambda bodies and synthetic methods are ignored") {
            val host = cls(
                "Host",
                methods = listOf(
                    method("lambda\$run\$0", annotations = listOf(GET), isSynthetic = true),
                    method("run\$lambda\$1", annotations = listOf(GET)),
                    method("bridge", annotations = listOf(GET), isSynthetic = true)
                )
            )
            resolve(listOf(host))["Host"] shouldBe emptyList()
        }

        test("a nested class inherits nothing from its outer class") {
            val reasons = resolve(listOf(cls("Greeter", annotations = listOf(COMPONENT)), cls("Greeter\$Builder")))
            reasons["Greeter\$Builder"] shouldBe emptyList()
        }

        test("a user list adds prefixes") {
            val custom = FrameworkAnnotations.DEFAULT + FrameworkAnnotations.parse("class com/acme/Wired", "custom.txt")
            resolve(listOf(cls("Wired", annotations = listOf("Lcom/acme/Wired;"))), annotations = custom) shouldBe
                mapOf("Wired" to listOf("annotation:Wired"))
        }
    }

    test("all reasons in their fixed order") {
        val registry = cls("Registry", methods = listOf(method("plugin", returns = "JsonPlugin")))
        val config =
            cls("AppConfig", methods = listOf(method("plugin", returns = "JsonPlugin", annotations = listOf(BEAN))))
        val plugin = cls("JsonPlugin", annotations = listOf(NAMED))
        val reasons = resolve(listOf(registry, config, plugin), services = setOf("Registry", "JsonPlugin"))

        reasons["JsonPlugin"] shouldBe listOf("services", "spi-factory", "bean", "annotation:Named")
    }

    test("annotations are dropped once resolved") {
        val resolved = FrameworkResolver.resolve(
            listOf(
                cls(
                    "AppConfig",
                    annotations = listOf(CONFIGURATION),
                    methods = listOf(method("clock", annotations = listOf(BEAN))),
                    fields = listOf(field("name", listOf(JSON_PROPERTY)))
                )
            ),
            emptySet(),
            FrameworkAnnotations.DEFAULT
        ) { false }.single()

        resolved.annotations shouldBe emptyList()
        resolved.methods.single().annotations shouldBe emptyList()
        resolved.fields.single().annotations shouldBe emptyList()
    }

    context("merging reasons") {
        test("reasons are united in their fixed order; the first annotation reason wins") {
            FrameworkResolver.merge(
                listOf(
                    listOf("annotation:Component"),
                    listOf("spi-factory", "annotation:JsonProperty"),
                    listOf("services")
                )
            ) shouldBe listOf("services", "spi-factory", "annotation:Component")
        }

        test("no reasons stay empty") {
            FrameworkResolver.merge(listOf(emptyList(), emptyList())) shouldBe emptyList()
        }

        test("--merge-nested unites the reasons of nested classes into the top-level class") {
            val merged = ClassMerger.mergeNestedClasses(
                listOf(
                    withReasons("Outer", listOf("annotation:Component")),
                    withReasons("Outer\$Registered", listOf("services", "annotation:Named")),
                    withReasons("Outer\$Plain", emptyList())
                )
            ).single()

            merged.frameworkReasons shouldBe listOf("services", "annotation:Component")
        }

        test("anonymous classes add nothing to their host") {
            val merged = ClassMerger.mergeAnonymousClasses(
                listOf(
                    withReasons("Host", emptyList()),
                    withReasons("Host\$1", listOf("annotation:Component"), isAnonymous = true)
                )
            ).single()

            merged.frameworkReasons shouldBe emptyList()
        }
    }
})
