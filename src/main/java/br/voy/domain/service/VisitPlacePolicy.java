package br.voy.domain.service;

import br.voy.domain.entity.Place;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class VisitPlacePolicy {

    private static final Set<String> VISIT_TYPES =
            Set.of(
                    "restaurant",
                    "cafe",
                    "bar",
                    "bakery",
                    "food",
                    "meal_takeaway",
                    "meal_delivery",
                    "night_club",
                    "nightclub",
                    "fast_food",
                    "pub",
                    "gallery",
                    "tourist_attraction",
                    "attraction",
                    "museum",
                    "park",
                    "amusement_park",
                    "theme_park",
                    "zoo",
                    "aquarium",
                    "art_gallery",
                    "viewpoint",
                    "lookout",
                    "campground",
                    "camp_site",
                    "spa",
                    "stadium",
                    "movie_theater",
                    "casino",
                    "bowling_alley");

    private static final Set<String> NON_VISIT_TYPES =
            Set.of(
                    "lodging",
                    "hotel",
                    "motel",
                    "apartment",
                    "apartments",
                    "condo",
                    "condominium",
                    "guest_house",
                    "hostel",
                    "real_estate_agency",
                    "bank",
                    "atm",
                    "school",
                    "primary_school",
                    "secondary_school",
                    "university",
                    "courthouse",
                    "local_government_office",
                    "city_hall",
                    "department_store",
                    "store",
                    "shopping_mall",
                    "supermarket",
                    "clothing_store",
                    "shoe_store",
                    "electronics_store",
                    "furniture_store",
                    "hardware_store",
                    "home_goods_store",
                    "jewelry_store",
                    "convenience_store",
                    "locality",
                    "political",
                    "colloquial_area",
                    "country",
                    "administrative_area_level_1",
                    "administrative_area_level_2",
                    "administrative_area_level_3",
                    "administrative_area_level_4",
                    "administrative_area_level_5",
                    "neighborhood",
                    "sublocality",
                    "premise",
                    "subpremise",
                    "city",
                    "town",
                    "village");

    public boolean isExcluded(Place place) {
        return isExcluded(place, null);
    }

    public boolean isExcluded(Place place, String destinationName) {
        if (place == null) {
            return true;
        }
        if (isCityName(place, destinationName)) {
            return true;
        }
        Set<String> tokens = tokens(place);
        if (tokens.isEmpty()) {
            return true;
        }
        if (hasCityType(tokens)) {
            return true;
        }
        if (hasVisitType(tokens)) {
            return false;
        }
        return true;
    }

    public boolean isAttraction(Place place) {
        if (place == null) {
            return false;
        }
        for (String token : tokens(place)) {
            if (token.equals("tourist_attraction")
                    || token.equals("attraction")
                    || token.equals("viewpoint")
                    || token.equals("lookout")
                    || token.equals("museum")
                    || token.equals("theme_park")
                    || token.equals("amusement_park")) {
                return true;
            }
        }
        return false;
    }

    private static boolean isCityName(Place place, String destinationName) {
        String name = PlaceNameNormalizer.normalize(place.getName());
        if (name.isEmpty()) {
            return false;
        }
        String city = PlaceNameNormalizer.normalize(place.getCity());
        if (!city.isEmpty() && name.equals(city)) {
            return true;
        }
        String destination = PlaceNameNormalizer.normalize(destinationName);
        return !destination.isEmpty() && name.equals(destination);
    }

    private static boolean hasCityType(Set<String> tokens) {
        return tokens.contains("locality")
                || tokens.contains("political")
                || tokens.contains("colloquial_area")
                || tokens.contains("country")
                || tokens.contains("city")
                || tokens.contains("town")
                || tokens.contains("village")
                || tokens.contains("administrative_area_level_1")
                || tokens.contains("administrative_area_level_2")
                || tokens.contains("administrative_area_level_3")
                || tokens.contains("administrative_area_level_4")
                || tokens.contains("administrative_area_level_5");
    }

    private static boolean hasVisitType(Set<String> tokens) {
        for (String token : tokens) {
            if (VISIT_TYPES.contains(token)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasNonVisitType(Set<String> tokens) {
        for (String token : tokens) {
            if (NON_VISIT_TYPES.contains(token)) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> tokens(Place place) {
        java.util.LinkedHashSet<String> tokens = new java.util.LinkedHashSet<>();
        addTokens(tokens, place.getCategory());
        addTokens(tokens, place.getGoogleTypes());
        return tokens;
    }

    private static void addTokens(Set<String> tokens, String raw) {
        if (raw == null || raw.isBlank()) {
            return;
        }
        String source = raw;
        int arrow = source.lastIndexOf('>');
        if (arrow >= 0 && arrow < source.length() - 1) {
            source = source.substring(arrow + 1);
        }
        for (String part : source.split("[,;/|]")) {
            String token = part.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
            if (!token.isEmpty()) {
                tokens.add(token);
            }
        }
    }
}
