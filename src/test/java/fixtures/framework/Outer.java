package fixtures.framework;

/** Not listed itself; its nested class is listed by its binary name (Outer$Registered). */
public class Outer {

    public static class Registered implements Plugin {
        @Override
        public Codec codec() {
            return new JsonCodec();
        }

        public JsonPlugin delegate() {
            return new JsonPlugin();
        }
    }
}
