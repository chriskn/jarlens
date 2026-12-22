package fixtures.mergenested.inherited;

public class Caller {
    /** javac names Child as the owner of the inherited method. */
    public int call(Child child) {
        return child.id();
    }
}
