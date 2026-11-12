package fixtures.kinds;

public class Forwarder implements Svc {
    private final Svc svc;

    public Forwarder(Svc svc) {
        this.svc = svc;
    }

    /** Delegate: forwards to a field typed by an interface of the JAR. */
    @Override
    public int run(int x) {
        return svc.run(x);
    }

    /** Two calls: not a delegate. */
    @Override
    public Svc next() {
        return svc.next().next();
    }
}
