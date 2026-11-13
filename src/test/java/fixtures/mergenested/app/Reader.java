package fixtures.mergenested.app;

import fixtures.mergenested.model.Owner;

/** Has no nested classes and refers only to Owner.Part, never to Owner itself. */
public class Reader {
    public int read(Owner.Part part) {
        return part.size + part.doubled();
    }
}
