package fixtures.kotlindefaults

/** Kotlin compiles default arguments into a synthetic static stub greet$default. */
class Greeter {
    fun greet(name: String = "World", punctuation: String = "!"): String = "Hello $name$punctuation"
}

/** Calls greet() with default arguments, i.e. calls the stub greet$default. */
class GreeterClient {
    fun call(greeter: Greeter): String = greeter.greet()
}
