package jakarta.inject;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Test stub of the Jakarta annotation, used by the framework fixtures. The real one is RUNTIME; this stub is
 * CLASS retention, so the fixtures also cover annotations that are only in the invisible annotation list.
 */
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.TYPE)
public @interface Named {
}
