package fixtures.synthetics

/** Kotlin compiles default arguments into the synthetic stub greet$default and a private member read from the
 *  companion into an access$ accessor. */
class KSynthetics {
    private val secret = 1

    fun greet(name: String = "World"): String = "Hello $name"

    companion object {
        fun peek(of: KSynthetics): Int = of.secret
    }
}
