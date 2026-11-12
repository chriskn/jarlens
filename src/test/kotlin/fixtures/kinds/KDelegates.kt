package fixtures.kinds

interface KSvc {
    fun run(x: String): String
}

/** Class delegation: the compiler generates forwarding methods. */
class KForwarder(svc: KSvc) : KSvc by svc

/** A hand-written forwarding method. */
class KWrapper(private val svc: KSvc) {
    fun run(x: String): String = svc.run(x)
}
