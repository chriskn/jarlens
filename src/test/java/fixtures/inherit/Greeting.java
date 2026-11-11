package fixtures.inherit;

public interface Greeting {
    default String hello() {
        return "hello";
    }
}
