package fixtures.externals;

import java.util.List;

/** One field and one method name java.util.List (weight 2), one field names an ASM class, one an excluded class. */
public class Uses {
    List<String>[] lists;
    org.objectweb.asm.Type asmType;
    Excluded excluded;

    public void take(List<String> items) {
    }
}
