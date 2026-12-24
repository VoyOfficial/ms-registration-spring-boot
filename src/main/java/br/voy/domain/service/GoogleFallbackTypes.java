package br.voy.domain.service;

import br.voy.domain.entity.Place;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class GoogleFallbackTypes {

    private static final Map<String, String> OSM_TO_GOOGLE =
            Map.of("theme_park", "amusement_park", "attraction", "tourist_attraction");

    private static final Set<String> GOOGLE_TYPES =
            Set.of(
                    "accounting",
                    "airport",
                    "amusement_park",
                    "aquarium",
                    "art_gallery",
                    "atm",
                    "bakery",
                    "bank",
                    "bar",
                    "beauty_salon",
                    "bicycle_store",
                    "book_store",
                    "bowling_alley",
                    "bus_station",
                    "cafe",
                    "campground",
                    "car_dealer",
                    "car_rental",
                    "car_repair",
                    "car_wash",
                    "casino",
                    "cemetery",
                    "church",
                    "city_hall",
                    "clothing_store",
                    "convenience_store",
                    "courthouse",
                    "dentist",
                    "department_store",
                    "doctor",
                    "drugstore",
                    "electrician",
                    "electronics_store",
                    "embassy",
                    "fire_station",
                    "florist",
                    "funeral_home",
                    "furniture_store",
                    "gas_station",
                    "gym",
                    "hair_care",
                    "hardware_store",
                    "hindu_temple",
                    "home_goods_store",
                    "hospital",
                    "insurance_agency",
                    "jewelry_store",
                    "laundry",
                    "lawyer",
                    "library",
                    "light_rail_station",
                    "liquor_store",
                    "local_government_office",
                    "locksmith",
                    "lodging",
                    "meal_delivery",
                    "meal_takeaway",
                    "mosque",
                    "movie_rental",
                    "movie_theater",
                    "moving_company",
                    "museum",
                    "night_club",
                    "painter",
                    "park",
                    "parking",
                    "pet_store",
                    "pharmacy",
                    "physiotherapist",
                    "plumber",
                    "police",
                    "post_office",
                    "primary_school",
                    "real_estate_agency",
                    "restaurant",
                    "roofing_contractor",
                    "rv_park",
                    "school",
                    "secondary_school",
                    "shoe_store",
                    "shopping_mall",
                    "spa",
                    "stadium",
                    "storage",
                    "store",
                    "subway_station",
                    "supermarket",
                    "synagogue",
                    "taxi_stand",
                    "tourist_attraction",
                    "train_station",
                    "transit_station",
                    "travel_agency",
                    "university",
                    "veterinary_care",
                    "zoo");

    private GoogleFallbackTypes() {}

    public static String googleType(String placeType) {
        if (placeType == null || placeType.isBlank()) {
            return null;
        }
        String normalized = placeType.trim().toLowerCase(Locale.ROOT);
        String mapped = OSM_TO_GOOGLE.get(normalized);
        if (mapped != null) {
            return mapped;
        }
        if (GOOGLE_TYPES.contains(normalized)) {
            return normalized;
        }
        return "";
    }

    public static boolean matches(Place place, String requested) {
        if (requested == null || requested.isBlank()) {
            return true;
        }
        if (place == null) {
            return false;
        }
        String wanted = requested.trim().toLowerCase(Locale.ROOT);
        String mapped = googleType(wanted);
        if (place.getCategory() != null) {
            String category = place.getCategory().trim().toLowerCase(Locale.ROOT);
            if (wanted.equals(category)) {
                return true;
            }
            String categoryMapped = googleType(category);
            if (mapped != null && !mapped.isBlank() && mapped.equals(categoryMapped)) {
                return true;
            }
        }
        return contains(place.getGoogleTypes(), wanted)
                || (mapped != null
                        && !mapped.isBlank()
                        && contains(place.getGoogleTypes(), mapped));
    }

    private static boolean contains(String types, String needle) {
        if (types == null || types.isBlank() || needle == null || needle.isBlank()) {
            return false;
        }
        for (String type : types.split(",")) {
            if (type.trim().equalsIgnoreCase(needle.trim())) {
                return true;
            }
        }
        return false;
    }
}
