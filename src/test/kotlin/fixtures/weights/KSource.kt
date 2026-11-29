package fixtures.weights

/** Weights of Target: two fields, two getters, the constructor and one method. */
class KSource(val a: Target, val b: Target) {
    fun use() {
        a.run()
        b.run()
    }
}
