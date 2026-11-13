package fixtures.atfdresolved

/** Interface properties compile to abstract getters and setters. */
interface KShape {
    val name: String
    var sides: Int
}

class KSquare(override val name: String, override var sides: Int) : KShape

class KCircle(override val name: String) : KShape {
    override var sides: Int = 0
}

/** Its only implementation has a custom getter: calls through it are not resolved. */
interface KNamed {
    val title: String
}

class KBook(private val words: List<String>) : KNamed {
    override val title: String
        get() = words.joinToString(" ")
}

class KReport {
    fun render(shape: KShape) = shape.name + shape.sides

    fun title(named: KNamed) = named.title
}
