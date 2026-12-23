package br.voy.domain.service;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlacePersistService {

    @Autowired private PlaceRepository placeRepository;

    @Autowired(required = false)
    private PlaceSourceLinkRepository linkRepository;

    @Autowired(required = false)
    private DestinationAssignment destinationAssignment;

    @Value("${voy.places.google.ttl-days:30}")
    private int googleTtlDays = 30;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveIfAbsent(Place place) {
        var existingPlace = placeRepository.findPlaceByGooglePlaceId(place.getGooglePlaceId());

        if (existingPlace.isPresent()) {
            return;
        }

        Place prepared = withV1Defaults(place);
        prepared = stampGoogleProvenance(prepared);
        if (prepared.getAddress() == null) {
            prepared = prepared.toBuilder().address("").build();
        }
        Place saved = placeRepository.savePlace(assignDestination(prepared));
        writeGoogleLink(saved);
    }

    private Place withV1Defaults(Place place) {
        boolean needsDefaults =
                place.getContact() == null
                        || place.getContact().isEmpty()
                        || place.getDistanceOfLocal() == null;
        if (!needsDefaults) {
            return place;
        }
        return place.toBuilder()
                .about(place.getAbout() != null ? place.getAbout() : "")
                .contact(
                        place.getContact() != null && !place.getContact().isEmpty()
                                ? place.getContact()
                                : "")
                .address(place.getAddress() != null ? place.getAddress() : "")
                .rating(place.getRating() != null ? place.getRating() : 0.0f)
                .userRatingsTotal(
                        place.getUserRatingsTotal() != null ? place.getUserRatingsTotal() : 0)
                .principalPhoto(place.getPrincipalPhoto() != null ? place.getPrincipalPhoto() : "")
                .distanceOfLocal(
                        place.getDistanceOfLocal() != null ? place.getDistanceOfLocal() : 0.0f)
                .build();
    }

    private Place stampGoogleProvenance(Place place) {
        if (place.getGooglePlaceId() == null || place.getGooglePlaceId().isBlank()) {
            return place;
        }
        LocalDateTime now = LocalDateTime.now();
        return place.toBuilder()
                .origin(place.getOrigin() == null ? PlaceOrigin.GOOGLE : place.getOrigin())
                .visibility(
                        place.getVisibility() == null
                                ? PlaceVisibility.PUBLISHED
                                : place.getVisibility())
                .googleSyncedAt(place.getGoogleSyncedAt() == null ? now : place.getGoogleSyncedAt())
                .googleExpiresAt(
                        place.getGoogleExpiresAt() == null
                                ? now.plusDays(googleTtlDays)
                                : place.getGoogleExpiresAt())
                .build();
    }

    public Optional<Place> findExisting(Place incoming) {
        if (incoming == null) {
            return Optional.empty();
        }
        Optional<Place> existing = Optional.empty();
        if (incoming.getId() != null) {
            existing = placeRepository.findPlaceById(incoming.getId());
        }
        if (existing.isEmpty() && incoming.getGooglePlaceId() != null) {
            existing = placeRepository.findPlaceByGooglePlaceId(incoming.getGooglePlaceId());
        }
        if (existing.isEmpty() && incoming.getGooglePlaceId() != null && linkRepository != null) {
            existing =
                    linkRepository
                            .findBySourceAndExternalId(
                                    PlaceSource.GOOGLE, incoming.getGooglePlaceId())
                            .flatMap(link -> placeRepository.findPlaceById(link.getPlaceId()));
        }
        if (existing.isEmpty()) {
            existing = matchOwnBase(incoming);
        }
        return existing;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Place upsertPreservingOrigin(Place incoming) {
        Optional<Place> existing = findExisting(incoming);
        if (existing.isPresent()) {
            Place current = existing.get();
            PlaceOrigin origin =
                    current.getOrigin() != null ? current.getOrigin() : incoming.getOrigin();
            Place updated =
                    current.toBuilder()
                            .name(firstText(incoming.getName(), current.getName()))
                            .latitude(incoming.getLatitude())
                            .longitude(incoming.getLongitude())
                            .rating(
                                    incoming.getRating() != null
                                            ? incoming.getRating()
                                            : current.getRating())
                            .userRatingsTotal(
                                    incoming.getUserRatingsTotal() != null
                                            ? incoming.getUserRatingsTotal()
                                            : current.getUserRatingsTotal())
                            .address(storedAddress(incoming.getAddress(), current.getAddress()))
                            .destinationId(
                                    incoming.getDestinationId() != null
                                            ? incoming.getDestinationId()
                                            : current.getDestinationId())
                            .googlePlaceId(
                                    keptGooglePlaceId(
                                            current.getGooglePlaceId(),
                                            incoming.getGooglePlaceId()))
                            .googleSyncedAt(
                                    incoming.getGoogleSyncedAt() != null
                                            ? incoming.getGoogleSyncedAt()
                                            : current.getGoogleSyncedAt())
                            .googleExpiresAt(
                                    incoming.getGoogleExpiresAt() != null
                                            ? incoming.getGoogleExpiresAt()
                                            : current.getGoogleExpiresAt())
                            .expiresAt(current.getExpiresAt())
                            .origin(origin)
                            .principalPhoto(
                                    firstText(
                                            current.getPrincipalPhoto(),
                                            incoming.getPrincipalPhoto()))
                            .googleTypes(
                                    firstText(current.getGoogleTypes(), incoming.getGoogleTypes()))
                            .permanentlyClosed(
                                    incoming.getPermanentlyClosed() != null
                                            ? incoming.getPermanentlyClosed()
                                            : current.getPermanentlyClosed())
                            .build();
            Place saved = placeRepository.savePlace(updated);
            writeGoogleLink(saved);
            return saved;
        }
        PlaceOrigin createdOrigin =
                incoming.getOrigin() == null ? PlaceOrigin.GOOGLE : incoming.getOrigin();
        Place created =
                incoming.toBuilder()
                        .origin(createdOrigin)
                        .expiresAt(
                                createdOrigin == PlaceOrigin.GOOGLE
                                        ? incoming.getExpiresAt()
                                        : null)
                        .address(PlaceRowDefaults.address(incoming.getAddress()))
                        .build();
        Place saved = placeRepository.savePlace(assignDestination(created));
        writeGoogleLink(saved);
        return saved;
    }

    private Optional<Place> matchOwnBase(Place incoming) {
        if (incoming.getName() == null || incoming.getName().isBlank()) {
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
        return Optional.ofNullable(closest);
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

    private static String keptGooglePlaceId(String current, String incoming) {
        if (current != null
                && !current.isBlank()
                && incoming != null
                && !incoming.isBlank()
                && !current.equals(incoming)) {
            return current;
        }
        return firstText(incoming, current);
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

    private void writeGoogleLink(Place place) {
        if (linkRepository == null
                || place == null
                || place.getId() == null
                || place.getGooglePlaceId() == null
                || place.getGooglePlaceId().isBlank()) {
            return;
        }
        if (linkRepository
                .findBySourceAndExternalId(PlaceSource.GOOGLE, place.getGooglePlaceId())
                .isPresent()) {
            return;
        }
        linkRepository.save(
                PlaceSourceLink.builder()
                        .placeId(place.getId())
                        .source(PlaceSource.GOOGLE)
                        .externalId(place.getGooglePlaceId())
                        .linkedAt(LocalDateTime.now())
                        .build());
    }

    private Place assignDestination(Place place) {
        if (destinationAssignment == null || place.getDestinationId() != null) {
            return place;
        }
        return destinationAssignment.assign(place);
    }

    private static String storedAddress(String incoming, String current) {
        String chosen = firstText(incoming, current);
        return PlaceRowDefaults.address(chosen);
    }

    private static String firstText(String preferred, String fallback) {
        if (preferred != null && !preferred.isBlank()) {
            return preferred;
        }
        return fallback;
    }
}
