package os.karbyn.people;

import java.util.ArrayList;
import java.util.List;

/** Somebody from the address book who has a phone number. */
public final class Person {
    public final long id;
    public final String name;
    public final List<String> numbers = new ArrayList<>();

    Person(long id, String name) {
        this.id = id;
        this.name = name;
    }
}
