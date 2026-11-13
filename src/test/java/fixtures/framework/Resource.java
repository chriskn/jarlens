package fixtures.framework;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

/** Class annotation first: annotation:Path, not annotation:GET. */
@Path("/resource")
public class Resource {

    @GET
    public String list() {
        return "";
    }
}
