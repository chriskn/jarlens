package fixtures.framework;

/** Returned by the plugins' public methods: spi-factory, although it is an interface. */
public interface Codec {
    String encode(String text);
}
