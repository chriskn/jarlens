package fixtures.overload;

/**
 * Two anonymous classes, each with {@code run()V} (18-01 step 3, bug 4). Anonymous classes are
 * merged into their host, so {@code AnonymousRuns} ends up with two methods named {@code run} with
 * the same descriptor: the one of {@code AnonymousRuns$1} has cyclomatic complexity 17, the one of
 * {@code AnonymousRuns$2} has 1. Name and descriptor cannot tell them apart; the declaring class can.
 */
public class AnonymousRuns {

    public Runnable complex(int x) {
        return new Runnable() {
            @Override
            public void run() {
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
                if (x == 12) r += 12;
                if (x == 13) r += 13;
                if (x == 14) r += 14;
                if (x == 15) r += 15;
                if (x == 16) r += 16;
                System.out.println(r);
            }
        };
    }

    public Runnable simple() {
        return new Runnable() {
            @Override
            public void run() {
                System.out.println("simple");
            }
        };
    }
}
