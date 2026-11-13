package fixtures.framework;

/** Created with new by the plugins, never returned as its own type: not framework-instantiated. */
public class JsonCodec implements Codec {
    @Override
    public String encode(String text) {
        return "\"" + text + "\"";
    }
}
