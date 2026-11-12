package fixtures.kinds;

public class Shapes {
    /** Factory: creates an instance of another type. */
    public static Shape circle() {
        return new Circle();
    }

    /** Creates its own type: not a factory. */
    public static Shapes of() {
        return new Shapes();
    }
}
