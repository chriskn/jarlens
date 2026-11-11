package fixtures.anon;

/** Same code as NoAnon plus an anonymous class; coupling to Outer.Builder must be identical. */
public class WithAnon {
    Outer.Builder builder;

    Runnable task = new Runnable() {
        @Override
        public void run() {
        }
    };

    Outer go() {
        return builder.build();
    }
}
