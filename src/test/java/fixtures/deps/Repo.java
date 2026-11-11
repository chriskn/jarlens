package fixtures.deps;

/** Abstract method: parameter, return and throws types are the only references. */
public interface Repo {
    Order find(OrderId id) throws NotFound;
}
