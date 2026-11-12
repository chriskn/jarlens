package fixtures.atfd;

import java.util.ArrayList;
import java.util.List;

/** Foreign data for {@link Statement}: instance and static state, constants, and methods that are not accessors. */
public class Account {
    public static final List<String> TYPES = new ArrayList<>();
    public static int openCount;
    private static double rate;

    private String owner;
    public int balance;
    private List<String> tags;

    public String getOwner() {
        return owner;
    }

    public void setOwner(String owner) {
        this.owner = owner;
    }

    public static double getRate() {
        return rate;
    }

    /** Not an accessor: logic. */
    public String describe() {
        return owner + balance;
    }

    /** Not an accessor: lazy initialization. */
    public List<String> getTags() {
        if (tags == null) {
            tags = new ArrayList<>();
        }
        return tags;
    }

    /** A nested class of a foreign class. */
    public static class Limit {
        private int amount;

        public int getAmount() {
            return amount;
        }
    }
}
