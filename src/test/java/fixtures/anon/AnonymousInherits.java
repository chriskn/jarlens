package fixtures.anon;

/** The anonymous class calls a method it inherits from its own supertype, which is not one of its host. */
public class AnonymousInherits {
    static class Base {
        void inherited() {
        }
    }

    public Runnable task() {
        class Runner extends Base implements Runnable {
            @Override
            public void run() {
                inherited();
            }
        }
        return new Runner();
    }

    public Base anonymous() {
        return new Base() {
            void go() {
                inherited();
            }
        };
    }
}
