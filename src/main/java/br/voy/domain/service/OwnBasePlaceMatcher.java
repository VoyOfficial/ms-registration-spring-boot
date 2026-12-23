package br.voy.domain.service;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class OwnBasePlaceMatcher {

    private final PlaceRepository placeRepository;
    private final PlaceSourceLinkRepository linkRepository;

    public OwnBasePlaceMatcher(PlaceRepository placeRepository) {
        this(placeRepository, null);
    }

    @Autowired
    public OwnBasePlaceMatcher(
            PlaceRepository placeRepository, PlaceSourceLinkRepository linkRepository) {
        this.placeRepository = placeRepository;
        this.linkRepository = linkRepository;
    }

    public Optional<Place> match(Place incoming) {
        if (incoming == null || incoming.getName() == null || incoming.getName().isBlank()) {
            return Optional.empty();
        }
        String clipped = PlaceRowDefaults.name(incoming.getName());
        List<Place> named = placeRepository.findPlacesByNameContaining(clipped);
        if (named == null) {
            return Optional.empty();
        }
        String wanted = PlaceNameNormalizer.normalize(clipped);
        Map<Long, List<PlaceSourceLink>> linksByPlace = googleLinksByPlace(named);
        Place closest = null;
        double closestKm = Double.POSITIVE_INFINITY;
        for (Place candidate : named) {
            if (candidate.getMergedIntoId() != null) {
                continue;
            }
            if (candidate.getOrigin() == PlaceOrigin.GOOGLE) {
                continue;
            }
            if (candidate.getVisibility() != null
                    && candidate.getVisibility() != PlaceVisibility.PUBLISHED) {
                continue;
            }
            if (linkedToDifferentGoogle(candidate, incoming.getGooglePlaceId(), linksByPlace)) {
                continue;
            }
            String candidateClipped = PlaceRowDefaults.name(candidate.getName());
            String candidateNormalized = PlaceNameNormalizer.normalize(candidateClipped);
            if (!wanted.equals(candidateNormalized)) {
                continue;
            }
            if (!clipEquals(incoming.getName(), candidate.getName())) {
                continue;
            }
            double kilometers =
                    br.voy.domain.utils.GeoCalculator.haversineKm(
                            incoming.getLatitude(),
                            incoming.getLongitude(),
                            candidate.getLatitude(),
                            candidate.getLongitude(),
                            6371d);
            if (kilometers > 0.05d) {
                continue;
            }
            if (closest == null
                    || kilometers < closestKm
                    || (kilometers == closestKm
                            && candidate.getId() != null
                            && closest.getId() != null
                            && candidate.getId() < closest.getId())) {
                closest = candidate;
                closestKm = kilometers;
            }
        }
        return canonicalPublished(closest);
    }

    public Optional<Place> canonicalPublished(Place hit) {
        if (hit == null) {
            return Optional.empty();
        }
        Place current = hit;
        Set<Long> seen = new HashSet<>();
        while (current.getMergedIntoId() != null) {
            if (current.getId() != null && !seen.add(current.getId())) {
                return Optional.empty();
            }
            Optional<Place> next = placeRepository.findPlaceById(current.getMergedIntoId());
            if (next.isEmpty()) {
                return Optional.empty();
            }
            current = next.get();
        }
        if (current.getVisibility() != null
                && current.getVisibility() != PlaceVisibility.PUBLISHED) {
            return Optional.empty();
        }
        return Optional.of(current);
    }

    private Map<Long, List<PlaceSourceLink>> googleLinksByPlace(List<Place> named) {
        Map<Long, List<PlaceSourceLink>> linksByPlace = new HashMap<>();
        if (linkRepository == null || named == null || named.isEmpty()) {
            return linksByPlace;
        }
        List<Long> ids = new ArrayList<>();
        for (Place candidate : named) {
            if (candidate.getId() != null) {
                ids.add(candidate.getId());
            }
        }
        if (ids.isEmpty()) {
            return linksByPlace;
        }
        for (PlaceSourceLink link : linkRepository.findByPlaceIds(ids)) {
            if (link.getPlaceId() == null) {
                continue;
            }
            linksByPlace.computeIfAbsent(link.getPlaceId(), key -> new ArrayList<>()).add(link);
        }
        return linksByPlace;
    }

    private boolean linkedToDifferentGoogle(
            Place candidate,
            String incomingGoogleId,
            Map<Long, List<PlaceSourceLink>> linksByPlace) {
        if (incomingGoogleId == null || incomingGoogleId.isBlank()) {
            return false;
        }
        if (candidate.getGooglePlaceId() != null
                && !candidate.getGooglePlaceId().isBlank()
                && !incomingGoogleId.equals(candidate.getGooglePlaceId())) {
            return true;
        }
        if (candidate.getId() == null) {
            return false;
        }
        List<PlaceSourceLink> links = linksByPlace.getOrDefault(candidate.getId(), List.of());
        for (PlaceSourceLink link : links) {
            if (link.getSource() == PlaceSource.GOOGLE
                    && link.getExternalId() != null
                    && !incomingGoogleId.equals(link.getExternalId())) {
                return true;
            }
        }
        return false;
    }

    private static boolean clipEquals(String left, String right) {
        String clippedLeft = PlaceRowDefaults.name(left);
        String clippedRight = PlaceRowDefaults.name(right);
        if (clippedLeft.equals(clippedRight)) {
            return true;
        }
        return (left != null
                        && left.length() > PlaceRowDefaults.NAME_LIMIT
                        && clippedLeft.equals(PlaceRowDefaults.name(right)))
                || (right != null
                        && right.length() > PlaceRowDefaults.NAME_LIMIT
                        && clippedRight.equals(PlaceRowDefaults.name(left)));
    }
}
