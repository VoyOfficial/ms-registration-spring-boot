package br.voy.domain.service;

/** Values required by {@code registration.place} since V7. */
public final class PlaceRowDefaults {

    static final int NAME_LIMIT = 50;
    static final int ADDRESS_LIMIT = 100;

    private PlaceRowDefaults() {}

    public static String name(String name) {
        return clip(name == null ? "" : name, NAME_LIMIT);
    }

    /** V1 stores a missing address as an empty string, never NULL. */
    public static String address(String address) {
        return clip(address == null ? "" : address, ADDRESS_LIMIT);
    }

    private static String clip(String value, int limit) {
        if (value.length() <= limit) {
            return value;
        }
        return value.substring(0, limit);
    }
}
