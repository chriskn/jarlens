package fixtures.metrics;

/** Methods with hand-counted javac bytecode instruction counts (see MethodMetricsRegressionTest). */
public class InstructionProbe {
    private int count;

    void other() {
    }

    // aload_0, invokevirtual, aload_0, invokevirtual, aload_0, invokevirtual, return = 7
    void threeCalls() {
        other();
        other();
        other();
    }

    // new, dup, invokespecial, areturn = 4
    Object create() {
        return new Object();
    }

    // aload_0, getfield, ireturn = 3
    int read() {
        return count;
    }

    // aload_1, instanceof, ireturn = 3
    boolean check(Object o) {
        return o instanceof String;
    }

    // invokedynamic, areturn = 2
    Runnable lambda() {
        return () -> { };
    }
}
