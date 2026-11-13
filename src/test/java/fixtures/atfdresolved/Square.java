package fixtures.atfdresolved;

public class Square implements Shape {
    private String name;
    private int sides;
    private double length;

    @Override
    public String getName() {
        return name;
    }

    @Override
    public int getSides() {
        return sides;
    }

    @Override
    public void setSides(int sides) {
        this.sides = sides;
    }

    @Override
    public double area() {
        return length * length;
    }
}
