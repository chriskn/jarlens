package fixtures.atfd;

import java.awt.Point;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/** Reads foreign data in one way per method. */
public class Statement extends Entity {
    private final Account account;
    private final Account.Limit limit;
    private final Money money;
    private final Named named;
    private int lines;

    /** Writes own fields only. */
    public Statement(Account account, Account.Limit limit, Money money, Named named) {
        this.account = account;
        this.limit = limit;
        this.money = money;
        this.named = named;
    }

    /** Reads two fields of Account: one through its getter, one directly. */
    public String render() {
        return account.getOwner() + ": " + account.balance;
    }

    /** The getter and the setter of one field: counted once. */
    public void rename(String suffix) {
        account.setOwner(account.getOwner() + suffix);
    }

    /** A record accessor. */
    public int cents() {
        return money.cents();
    }

    /** Static state: a public static field and a static getter. */
    public double rates() {
        return Account.openCount * Account.getRate();
    }

    /** A nested class of a foreign class. */
    public int limit() {
        return limit.getAmount();
    }

    /** A method reference to a foreign getter. */
    public List<String> owners(List<Account> accounts) {
        return accounts.stream().map(Account::getOwner).collect(Collectors.toList());
    }

    /** Constants: a static final list and an enum constant. Not counted. */
    public int constants() {
        return Account.TYPES.size() + Currency.EUR.ordinal();
    }

    /** Fields of a superclass, read through another instance. Not counted. */
    public long sameAs(Entity other) {
        return other.getId() - other.id;
    }

    /** An anonymous class writing a field of its host. Not counted. */
    public Runnable counter() {
        return new Runnable() {
            @Override
            public void run() {
                lines++;
            }
        };
    }

    /** A lambda reading a field of its host. Not counted. */
    public Supplier<Integer> lineSupplier() {
        return () -> lines;
    }

    /** Not accessors: logic, lazy initialization, a call through an interface. Not counted. */
    public String notAccessors() {
        return account.describe() + account.getTags() + named.getName();
    }

    /** Classes outside the JAR. Not counted. */
    public int outside(Point point, List<String> list) {
        return point.x + list.size();
    }

    /** An inner class reading a field of its outer class. Not counted. */
    public class Line {
        public int number() {
            return lines;
        }
    }
}
