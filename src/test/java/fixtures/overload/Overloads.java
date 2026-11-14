package fixtures.overload;

/**
 * Two overloads of one method name with very different complexity (18-01 step 3, bug 4):
 * {@code m(int)} has cyclomatic complexity 12 (eleven {@code if}s), {@code m(String)} has 1.
 * Only {@code m(int)} exceeds the default threshold of 10, so only it may carry the
 * HIGH_COMPLEXITY_METHOD violation in the LLM report.
 */
public class Overloads {

    public int m(int x) {
        int r = 0;
        if (x == 1) r += 1;
        if (x == 2) r += 2;
        if (x == 3) r += 3;
        if (x == 4) r += 4;
        if (x == 5) r += 5;
        if (x == 6) r += 6;
        if (x == 7) r += 7;
        if (x == 8) r += 8;
        if (x == 9) r += 9;
        if (x == 10) r += 10;
        if (x == 11) r += 11;
        return r;
    }

    public int m(String s) {
        return s.length();
    }
}
