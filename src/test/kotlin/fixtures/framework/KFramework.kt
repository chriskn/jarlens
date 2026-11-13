package fixtures.framework

import com.fasterxml.jackson.annotation.JsonProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.stereotype.Component

/** A Kotlin Spring bean: annotation:Component. Its companion inherits nothing. */
@Component
class KGreeter {
    fun greet(name: String) = "Hello, $name"

    companion object {
        fun create() = KGreeter()
    }
}

/** A field annotation through a use-site target: annotation:JsonProperty. */
class KOrder(@field:JsonProperty val id: String)

/** Returned by a @Bean function: bean. */
class KClock

/** annotation:Configuration; the @Bean function's annotation comes after the class annotation. */
@Configuration
class KConfig {
    @Bean
    fun clock(): KClock = KClock()
}
