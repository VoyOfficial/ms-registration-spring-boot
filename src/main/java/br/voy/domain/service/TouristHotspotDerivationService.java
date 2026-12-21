package br.voy.domain.service;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.TouristHotspot;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.TouristHotspotRepository;
import br.voy.domain.utils.GeoCalculator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TouristHotspotDerivationService {

    static final Set<String> TOURISM_CATEGORIES =
            Set.of("attraction", "viewpoint", "museum", "theme_park");
    static final double LINK_METERS = 300d;
    static final int RADIUS_PAD_METERS = 200;
    static final int RADIUS_MIN_METERS = 300;
    static final int RADIUS_MAX_METERS = 1000;

    private final DestinationRepository destinationRepository;
    private final PlaceRepository placeRepository;
    private final TouristHotspotRepository touristHotspotRepository;

    public TouristHotspotDerivationService(
            DestinationRepository destinationRepository,
            PlaceRepository placeRepository,
            TouristHotspotRepository touristHotspotRepository) {
        this.destinationRepository = destinationRepository;
        this.placeRepository = placeRepository;
        this.touristHotspotRepository = touristHotspotRepository;
    }

    @Transactional
    public int deriveAll() {
        int created = 0;
        for (Destination destination : destinationRepository.findAll()) {
            created += deriveInCurrentTransaction(destination);
        }
        return created;
    }

    @Transactional
    public int derive(Destination destination) {
        return deriveInCurrentTransaction(destination);
    }

    private int deriveInCurrentTransaction(Destination destination) {
        if (destination == null || destination.getId() == null) {
            return 0;
        }
        List<Place> tourism = tourismPlaces(destination.getId());
        List<List<Place>> clusters = cluster(tourism);
        touristHotspotRepository.deleteOsmDerivedByDestinationId(destination.getId());
        int created = 0;
        for (List<Place> cluster : clusters) {
            touristHotspotRepository.save(toHotspot(destination.getId(), cluster));
            created++;
        }
        return created;
    }

    private List<Place> tourismPlaces(Long destinationId) {
        List<Place> matched = new ArrayList<>();
        for (Place place : placeRepository.findResolvablePlacesWithoutPhotos()) {
            if (!destinationId.equals(place.getDestinationId())) {
                continue;
            }
            if (place.getOrigin() != PlaceOrigin.OSM) {
                continue;
            }
            if (place.getCategory() == null) {
                continue;
            }
            if (TOURISM_CATEGORIES.contains(place.getCategory().trim().toLowerCase(Locale.ROOT))) {
                matched.add(place);
            }
        }
        return matched;
    }

    static List<List<Place>> cluster(List<Place> places) {
        int n = places.size();
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) {
            parent[i] = i;
        }
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                if (meters(places.get(i), places.get(j)) <= LINK_METERS) {
                    union(parent, i, j);
                }
            }
        }
        List<List<Place>> clusters = new ArrayList<>();
        boolean[] seen = new boolean[n];
        for (int i = 0; i < n; i++) {
            int root = find(parent, i);
            if (seen[root]) {
                continue;
            }
            seen[root] = true;
            List<Place> cluster = new ArrayList<>();
            for (int j = 0; j < n; j++) {
                if (find(parent, j) == root) {
                    cluster.add(places.get(j));
                }
            }
            clusters.add(cluster);
        }
        return clusters;
    }

    static TouristHotspot toHotspot(Long destinationId, List<Place> cluster) {
        double lat = 0d;
        double lon = 0d;
        for (Place place : cluster) {
            lat += place.getLatitude();
            lon += place.getLongitude();
        }
        lat /= cluster.size();
        lon /= cluster.size();
        Place central = cluster.get(0);
        double nearest = Double.POSITIVE_INFINITY;
        double farthest = 0d;
        for (Place place : cluster) {
            double distance = meters(lat, lon, place.getLatitude(), place.getLongitude());
            if (distance > farthest) {
                farthest = distance;
            }
            if (distance < nearest
                    || (distance == nearest
                            && place.getName() != null
                            && central.getName() != null
                            && place.getName().compareTo(central.getName()) < 0)) {
                nearest = distance;
                central = place;
            }
        }
        int radius = (int) Math.round(farthest + RADIUS_PAD_METERS);
        if (radius < RADIUS_MIN_METERS) {
            radius = RADIUS_MIN_METERS;
        }
        if (radius > RADIUS_MAX_METERS) {
            radius = RADIUS_MAX_METERS;
        }
        double weight = Math.min(1d, cluster.size() / 5d);
        String name = central.getName() == null ? "hotspot" : central.getName();
        if (name.length() > 120) {
            name = name.substring(0, 120);
        }
        return TouristHotspot.builder()
                .destinationId(destinationId)
                .name(name)
                .latitude(lat)
                .longitude(lon)
                .radiusMeters(radius)
                .weight(weight)
                .source("OSM_DERIVED")
                .build();
    }

    private static double meters(Place left, Place right) {
        return meters(
                left.getLatitude(), left.getLongitude(), right.getLatitude(), right.getLongitude());
    }

    private static double meters(double lat1, double lon1, double lat2, double lon2) {
        return GeoCalculator.haversineKm(lat1, lon1, lat2, lon2, 6371d) * 1000d;
    }

    private static int find(int[] parent, int index) {
        if (parent[index] != index) {
            parent[index] = find(parent, parent[index]);
        }
        return parent[index];
    }

    private static void union(int[] parent, int left, int right) {
        int rootLeft = find(parent, left);
        int rootRight = find(parent, right);
        if (rootLeft != rootRight) {
            parent[rootRight] = rootLeft;
        }
    }
}
