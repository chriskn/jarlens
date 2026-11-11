package fixtures.anon;

public class Outer {

    /** Named nested class: keeps its own identity unless --merge-nested is used. */
    public static class Builder {
        public Outer build() {
            return new Outer();
        }
    }

    /** Named inner class with an anonymous class: Outer$Inner$1 must merge into Outer$Inner. */
    public class Inner {
        Runnable task() {
            return new Runnable() {
                @Override
                public void run() {
                    helper();
                }
            };
        }

        void helper() {
        }
    }
}
