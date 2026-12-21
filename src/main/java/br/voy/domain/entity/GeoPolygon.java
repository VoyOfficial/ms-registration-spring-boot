package br.voy.domain.entity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;

public final class GeoPolygon {

    private static final double METERS_PER_DEGREE_LAT = 111_320d;
    private static final ObjectMapper JSON = new ObjectMapper();

    private final List<double[]> ring;

    private GeoPolygon(List<double[]> ring) {
        this.ring = ring;
    }

    public static GeoPolygon parse(String geoJson) {
        if (geoJson == null || geoJson.isBlank()) {
            return new GeoPolygon(List.of());
        }
        try {
            JsonNode root = JSON.readTree(geoJson);
            JsonNode coordinates = root.path("coordinates");
            if (!coordinates.isArray() || coordinates.size() == 0) {
                return new GeoPolygon(List.of());
            }
            JsonNode outer = coordinates.get(0);
            if (outer == null || !outer.isArray()) {
                return new GeoPolygon(List.of());
            }
            List<double[]> ring = new ArrayList<>();
            for (JsonNode pair : outer) {
                if (pair == null || !pair.isArray() || pair.size() < 2) {
                    continue;
                }
                if (!pair.get(0).isNumber() || !pair.get(1).isNumber()) {
                    continue;
                }
                ring.add(new double[] {pair.get(1).asDouble(), pair.get(0).asDouble()});
            }
            if (ring.size() > 1) {
                double[] first = ring.get(0);
                double[] last = ring.get(ring.size() - 1);
                if (first[0] == last[0] && first[1] == last[1]) {
                    ring.remove(ring.size() - 1);
                }
            }
            return new GeoPolygon(ring);
        } catch (Exception ex) {
            return new GeoPolygon(List.of());
        }
    }

    public boolean contains(double latitude, double longitude, double bufferKm) {
        if (ring.isEmpty()) {
            return false;
        }
        if (inside(latitude, longitude)) {
            return true;
        }
        if (bufferKm <= 0) {
            return false;
        }
        return distanceKm(latitude, longitude) <= bufferKm;
    }

    private boolean inside(double latitude, double longitude) {
        boolean inside = false;
        for (int index = 0, previous = ring.size() - 1; index < ring.size(); previous = index++) {
            double latI = ring.get(index)[0];
            double lonI = ring.get(index)[1];
            double latJ = ring.get(previous)[0];
            double lonJ = ring.get(previous)[1];
            boolean crosses = (latI > latitude) != (latJ > latitude);
            if (crosses) {
                double intersectLon = (lonJ - lonI) * (latitude - latI) / (latJ - latI) + lonI;
                if (longitude < intersectLon) {
                    inside = !inside;
                }
            }
        }
        return inside;
    }

    private double distanceKm(double latitude, double longitude) {
        double best = Double.MAX_VALUE;
        for (int index = 0, previous = ring.size() - 1; index < ring.size(); previous = index++) {
            best =
                    Math.min(
                            best,
                            segmentKm(
                                    latitude,
                                    longitude,
                                    ring.get(previous)[0],
                                    ring.get(previous)[1],
                                    ring.get(index)[0],
                                    ring.get(index)[1]));
        }
        return best;
    }

    private static double segmentKm(
            double latitude, double longitude, double lat1, double lon1, double lat2, double lon2) {
        double metersPerDegreeLon = METERS_PER_DEGREE_LAT * Math.cos(Math.toRadians(latitude));
        double ax = (lon1 - longitude) * metersPerDegreeLon;
        double ay = (lat1 - latitude) * METERS_PER_DEGREE_LAT;
        double bx = (lon2 - longitude) * metersPerDegreeLon;
        double by = (lat2 - latitude) * METERS_PER_DEGREE_LAT;
        double dx = bx - ax;
        double dy = by - ay;
        double lengthSq = dx * dx + dy * dy;
        double t =
                lengthSq == 0 ? 0 : Math.max(0, Math.min(1, -((ax * dx) + (ay * dy)) / lengthSq));
        double px = ax + t * dx;
        double py = ay + t * dy;
        return Math.sqrt(px * px + py * py) / 1000d;
    }
}
