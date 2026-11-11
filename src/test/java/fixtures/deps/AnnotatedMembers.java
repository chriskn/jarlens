package fixtures.deps;

/** Annotations on a field (visible) and on a method parameter (invisible, CLASS retention). */
public class AnnotatedMembers {
    @Marker
    Object field;

    void handle(@Tag int value) {
    }
}
