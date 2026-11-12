package fixtures.atfd;

/** Superclass of {@link Statement}: its fields are not foreign to it. */
public abstract class Entity {
    protected long id;

    public long getId() {
        return id;
    }
}
