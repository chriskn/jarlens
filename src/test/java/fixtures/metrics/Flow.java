package fixtures.metrics;

/** Cyclomatic complexity probes; expected values in MethodMetricsRegressionTest. */
public class Flow {
    void a() {
    }

    void b() {
    }

    void c() {
    }

    // One catch clause = one decision; finally adds catch-any handlers, which are not decisions -> CC 2
    void tryCatchFinally() {
        try {
            a();
        } catch (RuntimeException e) {
            b();
        } finally {
            c();
        }
    }

    // One multi-catch clause = one decision (javac emits one handler entry per type) -> CC 2
    void multiCatch() {
        try {
            a();
        } catch (IllegalStateException | IllegalArgumentException e) {
            b();
        }
    }

    // synchronized emits catch-any handlers to release the monitor; no decision -> CC 1
    void syncBlock() {
        synchronized (this) {
            a();
        }
    }

    // tableswitch over 1..5 with a gap at 4: four cases -> CC 5
    int sparseSwitch(int x) {
        switch (x) {
            case 1: return 10;
            case 2: return 20;
            case 3: return 30;
            case 5: return 50;
            default: return 0;
        }
    }

    // Control: dense tableswitch, three cases -> CC 4
    int denseSwitch(int x) {
        switch (x) {
            case 1: return 10;
            case 2: return 20;
            case 3: return 30;
            default: return 0;
        }
    }

    // Control: lookupswitch, three cases -> CC 4
    int lookupSwitch(int x) {
        switch (x) {
            case 1: return 10;
            case 100: return 20;
            case 1000: return 30;
            default: return 0;
        }
    }

    // tableswitch whose last case shares the default branch: two cases -> CC 3
    int denseSharedDefault(int x) {
        switch (x) {
            case 1: return 10;
            case 2: return 20;
            case 3:
            default: return 0;
        }
    }

    // The same as a lookupswitch: two cases -> CC 3
    int lookupSharedDefault(int x) {
        switch (x) {
            case 1: return 10;
            case 100: return 20;
            case 1000:
            default: return 0;
        }
    }
}
