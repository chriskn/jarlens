package fixtures.visibility;

/** One method of each visibility, so that the access flags of the bytecode have known values. */
public class Visibilities {

    public void open() {
    }

    protected void family() {
    }

    void packageLocal() {
    }

    private void hidden() {
    }
}
