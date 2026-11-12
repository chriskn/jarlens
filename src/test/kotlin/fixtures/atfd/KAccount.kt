package fixtures.atfd

/** Foreign data for [KStatement]: Kotlin property forms, constants, and properties that are not plain accessors. */
class KAccount(var owner: String) {
    lateinit var note: String

    @JvmField val iban: String = ""

    // Not accessors: a delegated property and a custom getter
    val tags: List<String> by lazy { emptyList() }
    var limit: Int = 0
        get() = field.coerceAtLeast(0)

    /** A nested class of a foreign class. */
    class Card {
        var number: String = ""
    }

    companion object {
        var created: Int = 0
        val banks: List<String> = listOf("B")
        const val MAX = 10
    }
}

object KRates {
    var rate: Double = 1.0
    val bases: List<String> = listOf("EUR")
}

data class KMoney(val currency: String, val cents: Int)

interface KNamed {
    val name: String
}
