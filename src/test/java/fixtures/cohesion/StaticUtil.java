package fixtures.cohesion;

/** No instance fields: TCC is undefined (N/A), not "perfectly cohesive". */
public final class StaticUtil {
    private StaticUtil() {
    }

    public static int inc(int x) {
        return x + 1;
    }

    public static int twice(int x) {
        return x * 2;
    }
}
