package fixtures.anon;

import java.util.concurrent.TimeUnit;

/** javac puts the switch map of the member class into a synthetic anonymous class, WithSwitch$1. */
public class WithSwitch {
    public static class Reader {
        public int read(TimeUnit unit) {
            switch (unit) {
                case SECONDS:
                    return 1;
                case MINUTES:
                    return 2;
                default:
                    return 0;
            }
        }
    }
}
