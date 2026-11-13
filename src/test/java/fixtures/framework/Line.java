package fixtures.framework;

import com.fasterxml.jackson.annotation.JsonProperty;

/** JsonProperty is only a field annotation in the list; on a method it does not count. */
public class Line {
    private String id;

    @JsonProperty
    public String getId() {
        return id;
    }
}
