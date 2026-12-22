package fixtures.overload;

/** HostRun.run() and the run() of the anonymous class have the same name and descriptor. */
public class HostRun implements Runnable {
    private int count;

    public Runnable task() {
        return new Runnable() {
            @Override
            public void run() {
                helper();
            }
        };
    }

    @Override
    public void run() {
        count++;
    }

    public void next() {
        count--;
    }

    static void helper() {
    }
}
