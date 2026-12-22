package fixtures.anon;

/** The member class of a local class stays a class of its own, while the local class is merged into WithLocalMember. */
public class WithLocalMember {
    public int run() {
        class Local {
            private final int value = hashCode();

            class Member {
                int read() {
                    return Local.this.value();
                }
            }

            int value() {
                return value;
            }
        }
        return new Local().value();
    }
}
