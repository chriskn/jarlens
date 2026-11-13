package fixtures.classkinds;

/** A Java singleton with INSTANCE: no kotlin.Metadata, so it stays a Class. */
public final class JSingleton {
    public static final JSingleton INSTANCE = new JSingleton();

    private JSingleton() {
    }

    public int ping() {
        return 1;
    }
}
