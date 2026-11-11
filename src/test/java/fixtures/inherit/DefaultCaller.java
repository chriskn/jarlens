package fixtures.inherit;

/** p.hello() compiles to invokevirtual Polite.hello(), a default method of Greeting. */
public class DefaultCaller {
    String call(Polite p) {
        return p.hello();
    }
}
