package os.karbyn.common;

/** Persistent storage for keys and sessions. Writes must be atomic with the surrounding operation. */
public interface KeyValueStore {
    /** Returns null when there is no value. */
    byte[] get(String key);

    void put(String key, byte[] value);

    void delete(String key);
}
