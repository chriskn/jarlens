package fixtures.externals;

import java.util.Map;

/** The nested class names Map.Entry; the outer class names the nested class and Uses. */
public class Outer {
    Inner inner;
    Uses uses;

    static class Inner {
        Map.Entry<String, String> entry;
    }
}
