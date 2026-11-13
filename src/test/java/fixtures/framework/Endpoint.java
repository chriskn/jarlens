package fixtures.framework;

import jakarta.ws.rs.GET;

/** Only a method annotation: annotation:GET. */
public class Endpoint {

    @GET
    public String list() {
        return "";
    }
}
