package fixtures.mergenested.model;

/** With --merge-nested, Part and everything that points to it belong to Owner. */
public class Owner {
    private Part main;

    public Part main() {
        return main;
    }

    public static class Part {
        public int size;

        public int doubled() {
            return size * 2;
        }
    }
}
