package fixtures.weights;

/** Weights of Target: two fields, a method naming it five times, a method creating it twice, a lambda body. */
public class Source extends Base implements Marker {
    Target first;
    Target second;

    public Target call(Target a, Target b) {
        a.run();
        b.run();
        return a;
    }

    public void twice() {
        new Target().run();
        new Target().run();
    }

    public Runnable lambda() {
        return () -> new Target().run();
    }
}
