package fixtures.atfdresolved;

/** Abstract accessors; every implementation in the JAR has plain getters and setters, but area has logic. */
public interface Shape {
    String getName();

    int getSides();

    void setSides(int sides);

    double area();
}
