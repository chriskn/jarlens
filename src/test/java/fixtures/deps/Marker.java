package fixtures.deps;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Runtime-visible annotation. */
@Retention(RetentionPolicy.RUNTIME)
public @interface Marker {
}
