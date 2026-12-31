package br.voy.domain.service;

public final class PlaceRowDefaults {

    public static final int NAME_LIMIT = 255;
    static final int ADDRESS_LIMIT = 255;
    static final int HISTORICAL_NAME_CLIP = 50;
    static final int CITY_LIMIT = 255;
    static final int CONTACT_LIMIT = 255;

    private PlaceRowDefaults() {}

    public static String name(String name) {
        return clip(name == null ? "" : name, NAME_LIMIT);
    }

    public static String address(String address) {
        return clip(address == null ? "" : address, ADDRESS_LIMIT);
    }

    public static String city(String city) {
        if (city == null) {
            return null;
        }
        return clip(city, CITY_LIMIT);
    }

    public static String contact(String contact) {
        if (contact == null) {
            return null;
        }
        return clip(contact, CONTACT_LIMIT);
    }

    private static String clip(String value, int limit) {
        if (value.length() <= limit) {
            return value;
        }
        return value.substring(0, limit);
    }
}
