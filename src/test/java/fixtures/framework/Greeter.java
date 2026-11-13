package fixtures.framework;

import org.springframework.stereotype.Component;

/** A Spring bean; its nested builder inherits nothing. */
@Component
public class Greeter {

    public static class Builder {
        public Greeter build() {
            return new Greeter();
        }
    }
}
