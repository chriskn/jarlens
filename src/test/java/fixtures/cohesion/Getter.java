package fixtures.cohesion;

/** doubled() reads x only through getX(), so all methods form one component (LCOM4 = 1). */
public class Getter {
    private int x;

    public int getX() {
        return x;
    }

    public void setX(int value) {
        x = value;
    }

    public int doubled() {
        return getX() * 2;
    }
}
