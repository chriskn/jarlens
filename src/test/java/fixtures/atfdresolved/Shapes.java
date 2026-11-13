package fixtures.atfdresolved;

/** Holds a nested implementation, so its fields belong to Shapes with --merge-nested. */
public final class Shapes {

    public static class Triangle implements Shape {
        private String label;
        private int corners;
        private double base;
        private double height;

        @Override
        public String getName() {
            return label;
        }

        @Override
        public int getSides() {
            return corners;
        }

        @Override
        public void setSides(int sides) {
            this.corners = sides;
        }

        @Override
        public double area() {
            return base * height / 2;
        }
    }
}
