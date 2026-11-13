package fixtures.datashare.model;

/** No data: an interface has no behavioural methods (Accessor Ratio N/A), but counts in the denominator. */
public interface Repository {
    Customer find(String name);
}
