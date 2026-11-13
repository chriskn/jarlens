package fixtures.mergenested.other;

import fixtures.mergenested.model.Owner;

/** Refers to Owner.Part from a nested class, so Host is merged itself. */
public class Host {
    public static class Inner {
        public int read(Owner.Part part) {
            return part.size + part.doubled();
        }
    }
}
