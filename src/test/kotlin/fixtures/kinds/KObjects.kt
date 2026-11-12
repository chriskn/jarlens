package fixtures.kinds

object Registry {
    var count: Int = 0
    var label: String = ""
}

@Suppress("UtilityClassWithPublicConstructor")
class WithCompanion {
    companion object {
        var shared: Int = 0

        /** Creates the outer class: not a factory. */
        fun create(): WithCompanion = WithCompanion()
    }
}
