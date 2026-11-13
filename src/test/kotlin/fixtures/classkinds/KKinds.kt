package fixtures.classkinds

/** Object: kotlin.Metadata k = 1 and a public static final INSTANCE. */
object KObject {
    fun ping(x: Int) = x + 1
}

/** Class; its companion is a Companion (the outer class holds it in the static final field "Companion"). */
class KWithCompanion {
    fun ping(x: Int) = x + 1

    companion object {
        fun create() = KWithCompanion()
    }
}

/** Class; its named companion KNamedCompanion$Factory is a Companion too. */
class KNamedCompanion {
    fun ping(x: Int) = x + 1

    companion object Factory {
        fun create() = KNamedCompanion()
    }
}

/** DataClass: component1() and copy returning its own type. */
data class KData(val x: Int, val label: String)

/** Object: a data object has INSTANCE and no component1. */
data object KDataObject

/** Abstract; the subclass is a Class. */
sealed class KSealed {
    class Leaf : KSealed()
}

/** Class: an inline value class has none of the Kotlin singleton or data class shapes. */
@JvmInline
value class KValue(val v: Int)

/** The companion's val DEFAULT is stored in KHolder as a static final field of type KHolder$Config. */
class KHolder {
    fun ping(x: Int) = x + 1

    /** Class, not Companion: the field holding it is named DEFAULT, not Config. */
    class Config

    companion object {
        val DEFAULT = Config()
    }
}

enum class KEnum { A, B }

interface KInterface {
    fun run()
}

annotation class KAnnotation

abstract class KAbstract {
    abstract fun size(): Int
}
