package fixtures.framework;

import com.fasterxml.jackson.annotation.JsonProperty;

/** A field annotation: annotation:JsonProperty. */
public class Order {
    @JsonProperty
    private String id;

    public String getId() {
        return id;
    }
}
