package fixtures.metrics;

import java.util.Comparator;

/** javac adds a bridge method compare(Object, Object) next to compare(String, String). */
public class StrCmp implements Comparator<String> {
    @Override
    public int compare(String a, String b) {
        return a.length() - b.length();
    }
}
