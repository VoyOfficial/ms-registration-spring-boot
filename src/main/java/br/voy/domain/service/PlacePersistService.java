package br.voy.domain.service;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import java.time.LocalDateTime;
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

    @Autowired private OwnBasePlaceMatcher ownBasePlaceMatcher;

    @Autowired(required = false)
    private DestinationAssignment destinationAssignment;

    @Value("${voy.places.google.ttl-days:30}")
    private int googleTtlDays = 30;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveIfAbsent(Place place) {
        var existingPlace = placeRepository.findPlaceByGooglePlaceId(place.getGooglePlaceId());

        if (existingPlace.isPresent()) {
            healExistingPhotos(existingPlace.get(), place);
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

    private void healExistingPhotos(Place existing, Place incoming) {
        if (existing == null || existing.getId() == null || incoming == null) {
            return;
        }
        if (!hasIncomingPhotoBytes(incoming)) {
            return;
        }
        Place hydrated = withStoredPhotos(existing);
        if (hydrated.principalPhotoBase64() != null && !hydrated.principalPhotoBase64().isBlank()) {
            return;
        }
        for (br.voy.domain.entity.PlacePhoto photo : incoming.getPhotos()) {
            if (photo == null
                    || photo.getImageBase64() == null
                    || photo.getImageBase64().isBlank()) {
                continue;
            }
            if (alreadyStored(hydrated, photo.getPhotoReference())) {
                continue;
            }
            try {
                placeRepository.savePlacePhoto(existing.getId(), photo);
            } catch (RuntimeException ex) {
                continue;
            }
        }
        if ((existing.getPrincipalPhoto() == null || existing.getPrincipalPhoto().isBlank())
                && incoming.getPrincipalPhoto() != null
                && !incoming.getPrincipalPhoto().isBlank()) {
            placeRepository.savePlace(
                    existing.toBuilder()
                            .principalPhoto(incoming.getPrincipalPhoto())
                            .photos(java.util.List.of())
                            .build());
        }
    }

    private Place withStoredPhotos(Place existing) {
        var photos = placeRepository.findAllPlacePhotoById(existing.getId());
        if (photos.isEmpty() || photos.get() == null || photos.get().isEmpty()) {
            return existing;
        }
        return existing.toBuilder().photos(photos.get()).build();
    }

    private static boolean hasIncomingPhotoBytes(Place incoming) {
        if (incoming.getPhotos() == null || incoming.getPhotos().isEmpty()) {
            return false;
        }
        for (br.voy.domain.entity.PlacePhoto photo : incoming.getPhotos()) {
            if (photo != null
                    && photo.getImageBase64() != null
                    && !photo.getImageBase64().isBlank()) {
                return true;
            }
        }
        return false;
    }

    private static boolean alreadyStored(Place hydrated, String reference) {
        if (reference == null || hydrated.getPhotos() == null) {
            return false;
        }
        for (br.voy.domain.entity.PlacePhoto stored : hydrated.getPhotos()) {
            if (stored != null && reference.equals(stored.getPhotoReference())) {
                return true;
            }
        }
        return false;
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
        if (existing.isPresent()) {
            Optional<Place> identity = persistIdentity(existing.get());
            if (identity.isEmpty() && heldGoogleId(incoming, existing.get())) {
                throw new br.voy.domain.exception.PlacePersistenceConflictException();
            }
            return identity;
        }
        return ownBasePlaceMatcher.match(incoming);
    }

    private static boolean heldGoogleId(Place incoming, Place holder) {
        return incoming.getGooglePlaceId() != null
                && !incoming.getGooglePlaceId().isBlank()
                && incoming.getGooglePlaceId().equals(holder.getGooglePlaceId());
    }

    private Optional<Place> persistIdentity(Place hit) {
        Optional<Place> published = ownBasePlaceMatcher.canonicalPublished(hit);
        if (published.isPresent()) {
            return published;
        }
        if (hit.getMergedIntoId() == null) {
            return Optional.of(hit);
        }
        return Optional.empty();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Place upsertPreservingOrigin(Place incoming) {
        Optional<Place> existing = findExisting(incoming);
        if (existing.isEmpty()
                && incoming.getGooglePlaceId() != null
                && !incoming.getGooglePlaceId().isBlank()) {
            Optional<Place> holder =
                    placeRepository.findPlaceByGooglePlaceId(incoming.getGooglePlaceId());
            if (holder.isPresent()) {
                existing = persistIdentity(holder.get());
                if (existing.isEmpty()) {
                    if (holder.get().getMergedIntoId() != null) {
                        throw new br.voy.domain.exception.PlacePersistenceConflictException();
                    }
                    return holder.get();
                }
            }
        }
        if (existing.isPresent()) {
            Place current = existing.get();
            current = moveGoogleIdOntoSurvivor(current, incoming.getGooglePlaceId());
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

    private Place moveGoogleIdOntoSurvivor(Place survivor, String incomingGoogleId) {
        if (survivor == null
                || incomingGoogleId == null
                || incomingGoogleId.isBlank()
                || (survivor.getGooglePlaceId() != null
                        && !survivor.getGooglePlaceId().isBlank())) {
            return survivor;
        }
        Optional<Place> holder = placeRepository.findPlaceByGooglePlaceId(incomingGoogleId);
        if (holder.isEmpty()
                || holder.get().getId() == null
                || holder.get().getId().equals(survivor.getId())) {
            return survivor;
        }
        Optional<Place> holderSurvivor = ownBasePlaceMatcher.canonicalPublished(holder.get());
        if (holderSurvivor.isEmpty()
                || holderSurvivor.get().getId() == null
                || !holderSurvivor.get().getId().equals(survivor.getId())) {
            return survivor;
        }
        placeRepository.savePlaceAndFlush(holder.get().toBuilder().googlePlaceId(null).build());
        return survivor.toBuilder().googlePlaceId(incomingGoogleId).build();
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
