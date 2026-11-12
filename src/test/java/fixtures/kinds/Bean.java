package fixtures.kinds;

/** Plain getters and setters, instance and static, plus the look-alikes that are not. */
public class Bean {
    private String name;
    private int age;
    private boolean active;
    private static int counter;
    private int x;
    private java.util.List<String> items = new java.util.ArrayList<>();

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getAge() {
        return age;
    }

    public void setAge(int age) {
        this.age = age;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public static int getCounter() {
        return counter;
    }

    public static void setCounter(int value) {
        counter = value;
    }

    // Look-alikes: all OTHER

    public int getX() {
        return x > 0 ? x : 0;
    }

    public void setX(int x) {
        if (x < 0) {
            throw new IllegalArgumentException("x");
        }
        this.x = x;
    }

    public Bean withAge(int age) {
        this.age = age;
        return this;
    }

    public String trimmedName() {
        return name.trim();
    }

    public java.util.List<String> getItems() {
        return java.util.Collections.unmodifiableList(items);
    }

    public int getAgeLogged() {
        System.out.println("read");
        return age;
    }
}
