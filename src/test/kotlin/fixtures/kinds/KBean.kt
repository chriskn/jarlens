package fixtures.kinds

/** Kotlin properties: non-null, nullable, primitive, lateinit, and the look-alikes. */
class KBean {
    var name: String = ""
    var nick: String? = null
    var age: Int = 0
    lateinit var title: String
    private val items: List<String> = emptyList()

    // Look-alikes: all OTHER
    var x: Int = 0
        get() = field * 2
        set(value) {
            field = value.coerceAtLeast(0)
        }
    val lazyName: String by lazy { "lazy" }
    fun copyOfItems(): List<String> = items.toList()
}
