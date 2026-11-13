package fixtures.methodcols;

import java.util.List;
import java.util.function.Supplier;

/** Methods without a body, a static method, and lambdas: one nested in another, one in a stream. */
public abstract class Lambdas {

    public abstract int size();

    public native long nativeTime();

    public static int twice(int x) {
        return x * 2;
    }

    public Runnable outer() {
        return () -> {
            Supplier<String> inner = () -> "x";
            inner.get();
        };
    }

    public int sum(List<Integer> xs) {
        return xs.stream().mapToInt(i -> i + 1).sum();
    }
}
