package fixtures.atfd

/** Reads foreign data in one way per method. */
class KStatement(
    private val account: KAccount,
    private val card: KAccount.Card,
    private val money: KMoney,
    private val named: KNamed
) {
    private var lines = 0

    /** A getter, a lateinit getter and a `@JvmField`. */
    fun render(): String = account.owner + account.note + account.iban

    /** The getter and the setter of one property: counted once. */
    fun rename(suffix: String) {
        account.owner = account.owner + suffix
    }

    /** A data class getter and `component2` of the same property: counted once. */
    fun destructure(): Int {
        val (_, cents) = money
        return cents + money.cents
    }

    /** Static state: `object var`, companion `var`, top-level `var` and `lateinit var`. */
    fun staticState(): Double = KRates.rate + KAccount.created + kOpenAccounts + kLastOwner.length

    /** A nested class of a foreign class. */
    fun nested(): String = card.number

    /** Constants: `object val`, companion `val`, `const val`, top-level `val`. Not counted. */
    fun constants(): Int = KRates.bases.size + KAccount.banks.size + KAccount.MAX + kBanks.size

    /** Not accessors: `by lazy`, a custom getter, an interface property. Not counted. */
    fun notAccessors(): Int = account.tags.size + account.limit + named.name.length

    /** A lambda reading a property of its host. Not counted. */
    fun own(): () -> Int = { lines }

    /** Classes outside the JAR. Not counted. */
    fun outside(list: List<String>): Int = list.size

    companion object {
        /** A companion reading a property of its outer class. Not counted. */
        fun linesOf(statement: KStatement): Int = statement.lines
    }
}
