package fixtures.anon;

/** A local named class (WithLocal$1Helper) is code of WithLocal and must not disappear. */
public class WithLocal {
    int compute() {
        class Helper {
            int twice(int x) {
                return x * 2;
            }
        }
        return new Helper().twice(21);
    }
}
