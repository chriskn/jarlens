package fixtures.kinds

var topLevel: Int = 0

lateinit var topLate: String

/** Factory: creates an instance of another type. */
fun circle(): KShape = KCircle()

interface KShape

class KCircle : KShape
