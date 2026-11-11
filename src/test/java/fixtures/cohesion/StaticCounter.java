package fixtures.cohesion;

/** Only the static field links incA and incB; cohesion is measured on instance fields (LCOM4 = 2, TCC = 0). */
public class StaticCounter {
    private static int created;
    private int a;
    private int b;

    public void incA() {
        a++;
        created++;
    }

    public void incB() {
        b++;
        created++;
    }
}
