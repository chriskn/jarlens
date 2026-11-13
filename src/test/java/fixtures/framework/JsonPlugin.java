package fixtures.framework;

import jakarta.inject.Named;

/** Listed in META-INF/services, returned by Outer.Registered and annotated: services;spi-factory;annotation:Named. */
@Named
public class JsonPlugin implements Plugin {

    @Override
    public Codec codec() {
        return new JsonCodec();
    }

    /** Its own type: no spi-factory reason for itself. */
    public JsonPlugin self() {
        return this;
    }

    /** Static methods of a services class create their return type too. */
    public static Settings settings() {
        return new Settings();
    }

    /** Not public: Helper is not created by the framework. */
    private Helper helper() {
        return new Helper();
    }

    public String describe() {
        return helper().toString();
    }
}
