package fixtures.atfdresolved;

import java.util.List;

/** Reads data only through abstract accessors: ATFD 0, ATFD Resolved counts the fields behind them. */
public class Report {

    public String render(Shape shape) {
        return shape.getName() + shape.getSides() + shape.area();
    }

    public void reset(Shape shape) {
        shape.setSides(0);
    }

    public String id(Base base) {
        return base.getId();
    }

    public String name(Named named) {
        return named.getName();
    }

    public List<String> names(List<Shape> shapes) {
        return shapes.stream().map(Shape::getName).toList();
    }

    public String code(Coded coded) {
        return coded.getCode();
    }
}
