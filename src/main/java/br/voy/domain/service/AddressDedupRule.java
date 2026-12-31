package br.voy.domain.service;

import br.voy.domain.entity.Place;
import br.voy.domain.utils.GeoCalculator;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

public final class AddressDedupRule {

    static final Set<String> GENERIC_TYPES =
            Set.of(
                    "establishment",
                    "point_of_interest",
                    "premise",
                    "geocode",
                    "political",
                    "route",
                    "street_address",
                    "plus_code",
                    "subpremise",
                    "neighborhood",
                    "locality");

    private AddressDedupRule() {}

    public static boolean closes(Place left, Place right, int maxMeters) {
        if (left == null || right == null) {
            return false;
        }
        if (!PlaceAddressNormalizer.sameStreetAndDoor(left.getAddress(), right.getAddress())) {
            return false;
        }
        if (!withinMeters(left, right, maxMeters)) {
            return false;
        }
        return compatible(left, right);
    }

    static boolean compatible(Place left, Place right) {
        String leftCategory = PlaceNameNormalizer.normalize(left.getCategory());
        String rightCategory = PlaceNameNormalizer.normalize(right.getCategory());
        if (!leftCategory.isEmpty()
                && !rightCategory.isEmpty()
                && !leftCategory.equals(rightCategory)) {
            return false;
        }
        Set<String> leftTypes = specificTypes(left.getGoogleTypes());
        Set<String> rightTypes = specificTypes(right.getGoogleTypes());
        if (!leftTypes.isEmpty() && !rightTypes.isEmpty() && !intersects(leftTypes, rightTypes)) {
            return false;
        }
        if (leftCategory.isEmpty()
                && rightCategory.isEmpty()
                && leftTypes.isEmpty()
                && rightTypes.isEmpty()) {
            return false;
        }
        return true;
    }

    static Set<String> specificTypes(String googleTypes) {
        Set<String> types = new LinkedHashSet<>();
        if (googleTypes == null || googleTypes.isBlank()) {
            return types;
        }
        for (String raw : googleTypes.split(",")) {
            String type = raw.trim().toLowerCase(Locale.ROOT);
            if (type.isEmpty() || GENERIC_TYPES.contains(type)) {
                continue;
            }
            types.add(type);
        }
        return types;
    }

    private static boolean intersects(Set<String> left, Set<String> right) {
        for (String type : left) {
            if (right.contains(type)) {
                return true;
            }
        }
        return false;
    }

    private static boolean withinMeters(Place left, Place right, int maxMeters) {
        if (!valid(left) || !valid(right)) {
            return false;
        }
        double kilometers =
                GeoCalculator.haversineKm(
                        left.getLatitude(),
                        left.getLongitude(),
                        right.getLatitude(),
                        right.getLongitude(),
                        6371d);
        return kilometers * 1000d <= maxMeters;
    }

    private static boolean valid(Place place) {
        double latitude = place.getLatitude();
        double longitude = place.getLongitude();
        if (Double.isNaN(latitude) || Double.isNaN(longitude)) {
            return false;
        }
        if (latitude == 0d && longitude == 0d) {
            return false;
        }
        return latitude >= -90d && latitude <= 90d && longitude >= -180d && longitude <= 180d;
    }
}
