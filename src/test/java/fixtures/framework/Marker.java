package fixtures.framework;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** A project annotation that only a user list (--framework-annotations) knows. */
@Retention(RetentionPolicy.RUNTIME)
public @interface Marker {
}
