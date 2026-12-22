package fixtures.anon;

/**
 * javac puts the switch map of the member class into a synthetic anonymous class, WithSwitch$1, with a static
 * initializer. The member class has an anonymous class of its own, so it is merged itself.
 */
public class WithSwitch {
    public static class Reader {
        public int read(Unit unit) {
            switch (unit) {
                case SECOND:
                    return 1;
                case MINUTE:
                    return 2;
                default:
                    return 0;
            }
        }

        public Runnable task() {
            return new Runnable() {
                @Override
                public void run() {
                }
            };
        }
    }
}
