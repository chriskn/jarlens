package fixtures.datashare.service;

import fixtures.datashare.model.Half;

/** No data: a package of logic only. */
public class Calculator {
    public int run(Half half, int x) {
        return half.scale(x) + 2;
    }
}
