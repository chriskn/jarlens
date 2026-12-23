package com.github.chriskn.jarlens.parser.resolve

import com.github.chriskn.jarlens.parser.resolve.FrameworkAnnotations.Level
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

class FrameworkAnnotationsTest : FunSpec({

    context("bundled list") {
        val bundled = FrameworkAnnotations.DEFAULT

        test("matches by prefix and returns the simple name") {
            bundled.match(Level.CLASS, "Lorg/springframework/stereotype/Service;") shouldBe "Service"
            bundled.match(Level.CLASS, "Ljakarta/ws/rs/Path;") shouldBe "Path"
            bundled.match(Level.METHOD, "Ljakarta/ws/rs/GET;") shouldBe "GET"
            bundled.match(Level.METHOD, "Lorg/springframework/web/bind/annotation/ExceptionHandler;") shouldBe
                "ExceptionHandler"
            bundled.match(Level.FIELD, "Lcom/fasterxml/jackson/annotation/JsonProperty;") shouldBe "JsonProperty"
            bundled.match(Level.BEAN, "Lorg/springframework/context/annotation/Bean;") shouldBe "Bean"
        }

        test("injection into constructors and methods, Guice fields and PreDestroy") {
            bundled.match(Level.METHOD, "Ljakarta/inject/Inject;") shouldBe "Inject"
            bundled.match(Level.METHOD, "Ljavax/inject/Inject;") shouldBe "Inject"
            bundled.match(Level.METHOD, "Lcom/google/inject/Inject;") shouldBe "Inject"
            bundled.match(Level.FIELD, "Lcom/google/inject/Inject;") shouldBe "Inject"
            bundled.match(Level.METHOD, "Ljakarta/annotation/PreDestroy;") shouldBe "PreDestroy"
            bundled.match(Level.METHOD, "Ljavax/annotation/PreDestroy;") shouldBe "PreDestroy"
        }

        test("each level has its own list") {
            // JsonProperty is a field annotation only, Inject is no class annotation
            bundled.match(Level.METHOD, "Lcom/fasterxml/jackson/annotation/JsonProperty;") shouldBe null
            bundled.match(Level.CLASS, "Ljakarta/inject/Inject;") shouldBe null
            // Bean is a method annotation and a bean factory
            bundled.match(Level.METHOD, "Lorg/springframework/context/annotation/Bean;") shouldBe "Bean"
        }

        test("test annotations are not in the list") {
            bundled.match(Level.METHOD, "Lorg/junit/jupiter/api/Test;") shouldBe null
            bundled.match(Level.CLASS, "Lorg/springframework/boot/test/context/SpringBootTest;") shouldBe null
        }

        test("unrelated annotations do not match") {
            bundled.match(Level.CLASS, "Ljava/lang/Deprecated;") shouldBe null
            bundled.match(Level.METHOD, "Lorg/jetbrains/annotations/NotNull;") shouldBe null
        }
    }

    context("file format") {
        test("one level and prefix per line; comments and blank lines are ignored") {
            val parsed = FrameworkAnnotations.parse(
                """
                # Custom wiring
                class com/acme/Wired

                method  com/acme/OnEvent   # trailing comment
                field com/acme/Setting
                bean com/acme/Produces
                """.trimIndent(),
                "custom.txt"
            )

            parsed.match(Level.CLASS, "Lcom/acme/Wired;") shouldBe "Wired"
            parsed.match(Level.METHOD, "Lcom/acme/OnEvent;") shouldBe "OnEvent"
            parsed.match(Level.FIELD, "Lcom/acme/Setting;") shouldBe "Setting"
            parsed.match(Level.BEAN, "Lcom/acme/Produces;") shouldBe "Produces"
            parsed.match(Level.CLASS, "Lorg/springframework/stereotype/Component;") shouldBe null
        }

        test("an unknown level is an error naming the file and line") {
            val error = shouldThrow<IllegalArgumentException> {
                FrameworkAnnotations.parse("class com/acme/Wired\ntype com/acme/Other", "custom.txt")
            }
            error.message shouldContain "custom.txt:2"
            error.message shouldContain "type"
        }

        test("a line without prefix is an error") {
            shouldThrow<IllegalArgumentException> { FrameworkAnnotations.parse("class", "custom.txt") }
        }

        test("a user list adds to the bundled list") {
            val user = FrameworkAnnotations.parse("class com/acme/Wired", "custom.txt")
            val combined = FrameworkAnnotations.DEFAULT + user

            combined.match(Level.CLASS, "Lcom/acme/Wired;") shouldBe "Wired"
            combined.match(Level.CLASS, "Lorg/springframework/stereotype/Component;") shouldBe "Component"
        }
    }
})
