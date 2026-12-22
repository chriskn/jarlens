package fixtures.cohesion;

/** equals, hashCode and toString read every component, through field handles of an invokedynamic. */
public record Range(int from, int to) {
}
