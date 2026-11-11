package fixtures.metrics;

/** Loop probes; expected values in MethodMetricsRegressionTest (B12). */
public class Loops {
    void a() {
    }

    // Five sequential, non-nested ifs: no loops
    void fiveIfs(int x) {
        if (x > 0) a();
        if (x > 1) a();
        if (x > 2) a();
        if (x > 3) a();
        if (x > 4) a();
    }

    // Two nested loops: 2 loops, nesting depth 2
    void nestedFor(int n) {
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                a();
            }
        }
    }

    // Two sequential loops: 2 loops, nesting depth 1
    void twoWhile(int n) {
        int i = 0;
        while (i < n) {
            i++;
        }
        while (i > 0) {
            i--;
        }
    }

    // continue jumps within the same loop: still 1 loop
    void forWithContinue(int n) {
        for (int i = 0; i < n; i++) {
            if (i % 2 == 0) {
                continue;
            }
            a();
        }
    }
}
