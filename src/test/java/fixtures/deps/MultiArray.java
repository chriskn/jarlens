package fixtures.deps;

/** Order appears only as an array-typed anewarray operand ([Lfixtures/deps/Order;). */
public class MultiArray {
    Object make() {
        return new Order[2][];
    }
}
