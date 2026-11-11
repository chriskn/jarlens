package fixtures.deps;

/** Order appears only as a class literal (ldc). */
public class ClassLiteral {
    Object type() {
        return Order.class;
    }
}
