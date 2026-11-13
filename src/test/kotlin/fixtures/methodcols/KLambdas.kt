package fixtures.methodcols

/** A Kotlin lambda compiled with invokedynamic, and a suspend lambda compiled to a class (kotlin.Metadata k = 3). */
class KLambdas {
    fun runner(seed: Int): () -> Int = { seed + 42 }

    fun suspending(seed: Int): suspend () -> Int = { seed + 7 }
}
