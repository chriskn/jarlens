package fixtures.coupling.pkga;

/** One intra-package dependency (A1 -> A2) and one inter-package dependency (A1 -> pkgb.B). */
public class A1 {
    A2 sibling;
    fixtures.coupling.pkgb.B other;
}
