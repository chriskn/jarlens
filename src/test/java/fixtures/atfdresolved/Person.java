package fixtures.atfdresolved;

public class Person implements Named {
    private String first;
    private String last;

    @Override
    public String getName() {
        return first + " " + last;
    }
}
