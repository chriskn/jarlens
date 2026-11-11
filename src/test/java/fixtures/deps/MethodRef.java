package fixtures.deps;

import java.util.function.Supplier;

/** Order appears only as a method reference target (invokedynamic bootstrap argument). */
public class MethodRef {
    Supplier<Object> factory() {
        return Order::new;
    }
}
