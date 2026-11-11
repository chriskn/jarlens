package fixtures.deps;

import java.util.List;

/** Order appears only as a generic type argument of a field. */
public class Holder {
    private List<Order> orders;

    public int size() {
        return orders.size();
    }
}
