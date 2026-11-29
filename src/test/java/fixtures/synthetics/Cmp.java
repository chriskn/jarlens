package fixtures.synthetics;

/** javac adds the bridge method compareTo(Object) next to compareTo(Cmp). */
public class Cmp implements Comparable<Cmp> {
    private final int rank;

    public Cmp(int rank) {
        this.rank = rank;
    }

    @Override
    public int compareTo(Cmp other) {
        return Integer.compare(rank, other.rank);
    }

    public Runnable task() {
        return () -> System.out.println(rank);
    }
}
