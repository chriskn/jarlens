package fixtures.classkinds;

/** Holds a nested class in a static final field named like it: no kotlin.Metadata, so both are Classes. */
public class JHolder {
    public static final Companion Companion = new Companion();

    public static class Companion {
        public int ping() {
            return 1;
        }
    }
}
