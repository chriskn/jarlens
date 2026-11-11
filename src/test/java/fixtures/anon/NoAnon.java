package fixtures.anon;

public class NoAnon {
    Outer.Builder builder;

    Outer go() {
        return builder.build();
    }
}
