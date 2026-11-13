package fixtures.datashare.model;

/** Data at the threshold: one getter and one method with logic, Accessor Ratio 0.5. */
public class Half {
    private int factor;

    public int getFactor() {
        return factor;
    }

    public int scale(int x) {
        return x * factor + 1;
    }
}
