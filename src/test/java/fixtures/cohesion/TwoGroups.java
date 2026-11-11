package fixtures.cohesion;

/** Two unrelated responsibilities: {useA, alsoA} on a and {useB} on b (LCOM4 = 2). */
public class TwoGroups {
    private int a;
    private int b;

    public int useA() {
        return a;
    }

    public int alsoA() {
        return a + 1;
    }

    public int useB() {
        return b;
    }
}
