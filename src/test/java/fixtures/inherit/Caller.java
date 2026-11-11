package fixtures.inherit;

/** s.foo() compiles to invokevirtual Sub.foo(), although foo is declared in Base. */
public class Caller {
    void call(Sub s) {
        s.foo();
    }
}
