package fixtures.cycles.p1;

/** Packages p1 -> p2, p1 -> p3, p2 -> p3, p3 -> p1 contain two cycles: p1-p2-p3-p1 and p1-p3-p1. */
public class P1 {
    fixtures.cycles.p2.P2 two;
    fixtures.cycles.p3.P3 three;
}
