package br.voy.domain.service;

import br.voy.domain.entity.Place;
import br.voy.domain.utils.GeoCalculator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class SearchDuplicateCollapser {

    public Collapse collapse(List<Place> places, int radiusMeters) {
        if (places == null || places.isEmpty()) {
            return Collapse.empty();
        }
        List<Place> remaining = new ArrayList<>(places);
        remaining.sort(survivorOrder());
        List<Place> survivors = new ArrayList<>();
        Map<Place, Set<String>> membersBySurvivor = new IdentityHashMap<>();
        Set<Place> absorbed = new HashSet<>();
        for (Place candidate : remaining) {
            if (absorbed.contains(candidate)) {
                continue;
            }
            survivors.add(candidate);
            Set<String> memberIds = new LinkedHashSet<>();
            addShownKeys(memberIds, candidate);
            for (Place other : remaining) {
                if (other == candidate || absorbed.contains(other)) {
                    continue;
                }
                if (belongsToSurvivor(other, candidate, radiusMeters)) {
                    absorbed.add(other);
                    addShownKeys(memberIds, other);
                }
            }
            membersBySurvivor.put(candidate, memberIds);
        }
        return new Collapse(survivors, membersBySurvivor);
    }

    public boolean belongsToSurvivor(Place candidate, Place survivor, int radiusMeters) {
        if (candidate == null || survivor == null) {
            return false;
        }
        if (!PlaceNameNormalizer.sameName(candidate.getName(), survivor.getName())) {
            return false;
        }
        double kilometers =
                GeoCalculator.haversineKm(
                        candidate.getLatitude(),
                        candidate.getLongitude(),
                        survivor.getLatitude(),
                        survivor.getLongitude(),
                        6371d);
        return kilometers * 1000d <= radiusMeters;
    }

    private static Comparator<Place> survivorOrder() {
        return Comparator.comparingInt(SearchDuplicateCollapser::volume)
                .reversed()
                .thenComparing(Place::getRating, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(Place::getId, Comparator.nullsLast(Comparator.naturalOrder()));
    }

    private static int volume(Place place) {
        return place.getUserRatingsTotal() == null ? 0 : place.getUserRatingsTotal();
    }

    private static void addShownKeys(Set<String> memberIds, Place place) {
        if (place.getGooglePlaceId() != null && !place.getGooglePlaceId().isBlank()) {
            memberIds.add(place.getGooglePlaceId());
        }
        if (place.getId() != null) {
            memberIds.add(internalShownId(place.getId()));
        }
    }

    static String internalShownId(Long id) {
        return "local-" + id;
    }

    public static final class Collapse {
        private final List<Place> survivors;
        private final Map<Place, Set<String>> membersBySurvivor;

        private Collapse(List<Place> survivors, Map<Place, Set<String>> membersBySurvivor) {
            this.survivors = survivors;
            this.membersBySurvivor = membersBySurvivor;
        }

        static Collapse empty() {
            return new Collapse(List.of(), Map.of());
        }

        public List<Place> survivors() {
            return survivors;
        }

        public boolean isSurvivor(Place place) {
            return membersBySurvivor.containsKey(place);
        }

        public Set<String> memberGooglePlaceIds(Place survivor) {
            Set<String> members = membersBySurvivor.get(survivor);
            if (members == null) {
                return Set.of();
            }
            Set<String> googleIds = new LinkedHashSet<>();
            for (String member : members) {
                if (!member.startsWith("local-")) {
                    googleIds.add(member);
                }
            }
            return googleIds;
        }

        public Set<String> memberShownIds(Place survivor) {
            Set<String> members = membersBySurvivor.get(survivor);
            return members == null ? Set.of() : members;
        }

        public Place survivorOf(Place place, SearchDuplicateCollapser collapser, int radiusMeters) {
            if (place == null) {
                return null;
            }
            if (isSurvivor(place)) {
                return place;
            }
            for (Place survivor : survivors) {
                if (collapser.belongsToSurvivor(place, survivor, radiusMeters)) {
                    return survivor;
                }
            }
            return place;
        }
    }
}
