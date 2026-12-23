package br.voy.domain.service;

import br.voy.domain.entity.Coordinates;
import br.voy.domain.entity.Destination;
import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlacePhoto;
import br.voy.domain.ports.DestinationQuotaPort;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.ports.TripadvisorPort;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import br.voy.domain.repository.TripadvisorMappingRepository;
import br.voy.domain.utils.GeoCalculator;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javax.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class GoogleFallbackService {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    private final GooglePlacesPort googlePlacesPort;
    private final TripadvisorPort tripadvisorPort;
    private final DestinationQuotaPort destinationQuotaPort;
    private final PlacePersistService placePersistService;
    private final PlaceSourceLinkRepository linkRepository;
    private final TripadvisorMappingRepository tripadvisorMappingRepository;
    private final PlaceRepository placeRepository;
    private final HardExclusionPolicy hardExclusionPolicy;
    private final DestinationQuotaCalculator quotaCalculator;
    private final long timeoutMs;
    private final int ttlDays;
    private final ExecutorService googleExecutor;
    private final ExecutorService tripadvisorExecutor;
    private final ExecutorService photoExecutor;

    @Autowired
    public GoogleFallbackService(
            GooglePlacesPort googlePlacesPort,
            TripadvisorPort tripadvisorPort,
            DestinationQuotaPort destinationQuotaPort,
            PlacePersistService placePersistService,
            PlaceSourceLinkRepository linkRepository,
            TripadvisorMappingRepository tripadvisorMappingRepository,
            PlaceRepository placeRepository,
            HardExclusionPolicy hardExclusionPolicy,
            DestinationQuotaCalculator quotaCalculator,
            @Value("${voy.places.fallback.timeout-ms:5000}") long timeoutMs,
            @Value("${voy.places.google.ttl-days:30}") int ttlDays) {
        this.googlePlacesPort = googlePlacesPort;
        this.tripadvisorPort = tripadvisorPort;
        this.destinationQuotaPort = destinationQuotaPort;
        this.placePersistService = placePersistService;
        this.linkRepository = linkRepository;
        this.tripadvisorMappingRepository = tripadvisorMappingRepository;
        this.placeRepository = placeRepository;
        this.hardExclusionPolicy = hardExclusionPolicy;
        this.quotaCalculator = quotaCalculator;
        this.timeoutMs = timeoutMs;
        this.ttlDays = ttlDays;
        this.googleExecutor = daemonPool(8, "google-fallback");
        this.tripadvisorExecutor = daemonPool(4, "tripadvisor-score");
        this.photoExecutor = daemonPool(2, "fallback-photo");
    }

    public List<Place> supplement(
            Destination destination, Coordinates center, int radiusMeters, String placeType) {
        if (destination == null || !destination.coverageVerified() || !destination.hasQuota()) {
            return List.of();
        }
        String googleType = GoogleFallbackTypes.googleType(placeType);
        if (googleType != null && googleType.isEmpty()) {
            return List.of();
        }
        long started = System.currentTimeMillis();
        LocalDate today = LocalDate.now();
        int limit = quotaCalculator.effectiveDailyLimit(destination, today);
        if (limit <= 0) {
            logger.info("GOOGLE FALLBACK SERVICE - quota exhausted or missing, skipping Google");
            return List.of();
        }
        try {
            if (!destinationQuotaPort.tryConsume(destination.getId(), today, limit)) {
                logger.info(
                        "GOOGLE FALLBACK SERVICE - quota exhausted or missing, skipping Google");
                return List.of();
            }
        } catch (RuntimeException ex) {
            logger.warn(
                    "GOOGLE FALLBACK SERVICE - quota failed, keeping the local page: {}",
                    ex.getMessage());
            return List.of();
        }
        NearbyPlaces google;
        try {
            google = callGoogle(center, radiusMeters, googleType, remaining(started));
        } catch (RuntimeException ex) {
            logger.warn(
                    "GOOGLE FALLBACK SERVICE - Google failed, keeping the local page: {}",
                    ex.getMessage());
            return List.of();
        }
        if (google == null || google.getPlaces() == null) {
            return List.of();
        }
        LocalDateTime now = LocalDateTime.now();
        List<Place> kept = new ArrayList<>();
        for (Place place : google.getPlaces()) {
            if (place != null && place.isPermanentlyClosed()) {
                persistClosedMatch(place, destination, now);
                continue;
            }
            if (hardExclusionPolicy.isExcluded(place)) {
                continue;
            }
            if (!matchesType(place, placeType, googleType)) {
                continue;
            }
            double distanceKm = distanceKm(center, place);
            if (distanceKm * 1000d > radiusMeters) {
                continue;
            }
            Place marked =
                    place.toBuilder()
                            .name(PlaceRowDefaults.name(place.getName()))
                            .address(PlaceRowDefaults.address(place.getAddress()))
                            .destinationId(destination.getId())
                            .origin(PlaceOrigin.GOOGLE)
                            .lastResort(true)
                            .googleSyncedAt(now)
                            .googleExpiresAt(now.plusDays(ttlDays))
                            .expiresAt(now.plusDays(ttlDays))
                            .tripadvisorScore(null)
                            .build();
            if (remaining(started) <= 0) {
                break;
            }
            Place saved;
            try {
                saved = placePersistService.upsertPreservingOrigin(marked);
            } catch (RuntimeException ex) {
                logger.warn(
                        "GOOGLE FALLBACK SERVICE - keeping the local page after save failed: {}",
                        ex.getMessage());
                continue;
            }
            kept.add(
                    saved.toBuilder()
                            .lastResort(
                                    marked.isLastResort()
                                            && saved.getOrigin() == PlaceOrigin.GOOGLE)
                            .tripadvisorScore(null)
                            .distanceOfLocal((float) (distanceKm * 1000d))
                            .build());
        }
        return attachScoresWithin(kept, remaining(started));
    }

    public List<Place> attachPhotos(List<Place> places, long budgetMs) {
        return attachPhotosWithin(places, budgetMs);
    }

    public List<Place> attachScores(List<Place> places) {
        return attachScoresWithin(places, timeoutMs);
    }

    public List<Place> attachScores(List<Place> places, long budgetMs) {
        return attachScoresWithin(places, budgetMs);
    }

    public long timeoutMs() {
        return timeoutMs;
    }

    public Place attachScore(Place place) {
        if (place == null) {
            return place;
        }
        String tripadvisorId = tripadvisorLocationId(place);
        if (tripadvisorId == null || tripadvisorId.isBlank()) {
            return place;
        }
        try {
            var scored = tripadvisorPort.scoreOnly(tripadvisorId);
            Double score = scored == null ? null : scored.orElse(null);
            return place.toBuilder().tripadvisorScore(score).build();
        } catch (RuntimeException ex) {
            logger.warn("GOOGLE FALLBACK SERVICE - Tripadvisor score skipped: {}", ex.getMessage());
            return place;
        }
    }

    @PreDestroy
    public void shutdown() {
        googleExecutor.shutdownNow();
        tripadvisorExecutor.shutdownNow();
        photoExecutor.shutdownNow();
    }

    private List<Place> attachScoresWithin(List<Place> places, long budgetMs) {
        if (places == null || places.isEmpty()) {
            return places == null ? List.of() : places;
        }
        if (budgetMs <= 0) {
            return places;
        }
        List<Future<Place>> futures = new ArrayList<>();
        for (Place place : places) {
            futures.add(tripadvisorExecutor.submit(() -> attachScore(place)));
        }
        long deadline = System.currentTimeMillis() + budgetMs;
        List<Place> scored = new ArrayList<>();
        for (int index = 0; index < places.size(); index++) {
            long remaining = deadline - System.currentTimeMillis();
            Place original = places.get(index);
            if (remaining <= 0) {
                futures.get(index).cancel(true);
                scored.add(original);
                continue;
            }
            try {
                scored.add(futures.get(index).get(remaining, TimeUnit.MILLISECONDS));
            } catch (TimeoutException ex) {
                futures.get(index).cancel(true);
                scored.add(original);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                scored.add(original);
            } catch (ExecutionException ex) {
                scored.add(original);
            }
        }
        return scored;
    }

    private List<Place> attachPhotosWithin(List<Place> places, long budgetMs) {
        if (places == null || places.isEmpty()) {
            return places == null ? List.of() : places;
        }
        List<Place> loaded = new ArrayList<>();
        List<Future<Place>> futures = new ArrayList<>();
        for (Place place : places) {
            Place existing = withStoredPhoto(place);
            loaded.add(existing);
            if (hasBanner(existing) || budgetMs <= 0) {
                futures.add(null);
                if (!hasBanner(existing)) {
                    scheduleListPhoto(existing);
                }
                continue;
            }
            futures.add(photoExecutor.submit(() -> fetchAndStorePhoto(existing)));
        }
        long deadline = System.currentTimeMillis() + Math.max(budgetMs, 0);
        List<Place> result = new ArrayList<>();
        for (int index = 0; index < loaded.size(); index++) {
            Place original = loaded.get(index);
            Future<Place> future = futures.get(index);
            if (future == null) {
                result.add(original);
                continue;
            }
            long remaining = deadline - System.currentTimeMillis();
            if (remaining <= 0) {
                future.cancel(true);
                scheduleListPhoto(original);
                result.add(original);
                continue;
            }
            try {
                Place fetched = future.get(remaining, TimeUnit.MILLISECONDS);
                result.add(fetched == null ? original : fetched);
            } catch (TimeoutException ex) {
                future.cancel(true);
                scheduleListPhoto(original);
                result.add(original);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                scheduleListPhoto(original);
                result.add(original);
            } catch (ExecutionException ex) {
                scheduleListPhoto(original);
                result.add(original);
            }
        }
        return result;
    }

    private Place fetchAndStorePhoto(Place place) {
        try {
            PlacePhoto photo = googlePlacesPort.fetchListPhoto(place.getPrincipalPhoto());
            if (photo == null
                    || photo.getImageBase64() == null
                    || photo.getImageBase64().isBlank()) {
                return place;
            }
            storePhoto(place.getId(), photo);
            return place.toBuilder().photos(List.of(photo)).build();
        } catch (RuntimeException ex) {
            logger.warn("GOOGLE FALLBACK SERVICE - list photo skipped: {}", ex.getMessage());
            return place;
        }
    }

    private void scheduleListPhoto(Place saved) {
        if (saved == null
                || saved.getId() == null
                || saved.getPrincipalPhoto() == null
                || saved.getPrincipalPhoto().isBlank()
                || placeRepository == null
                || hasStoredPhoto(saved)) {
            return;
        }
        photoExecutor.execute(() -> fetchAndStorePhoto(saved));
    }

    private Place withStoredPhoto(Place place) {
        if (place == null || place.getId() == null || placeRepository == null || hasBanner(place)) {
            return place;
        }
        var photos = placeRepository.findAllPlacePhotoById(place.getId());
        if (photos.isEmpty() || photos.get() == null || photos.get().isEmpty()) {
            return place;
        }
        return place.toBuilder().photos(photos.get()).build();
    }

    private boolean hasStoredPhoto(Place place) {
        if (placeRepository == null || place.getId() == null) {
            return false;
        }
        var photos = placeRepository.findAllPlacePhotoById(place.getId());
        if (photos.isEmpty() || photos.get() == null) {
            return false;
        }
        for (PlacePhoto photo : photos.get()) {
            if (photo != null
                    && place.getPrincipalPhoto() != null
                    && place.getPrincipalPhoto().equals(photo.getPhotoReference())) {
                return true;
            }
        }
        return false;
    }

    private void storePhoto(Long placeId, PlacePhoto photo) {
        if (placeRepository == null || placeId == null || photo == null) {
            return;
        }
        var existing = placeRepository.findAllPlacePhotoById(placeId);
        if (existing.isPresent() && existing.get() != null) {
            for (PlacePhoto stored : existing.get()) {
                if (stored != null
                        && photo.getPhotoReference() != null
                        && photo.getPhotoReference().equals(stored.getPhotoReference())) {
                    return;
                }
            }
        }
        placeRepository.savePlacePhoto(placeId, photo);
    }

    private static boolean hasBanner(Place place) {
        if (place == null) {
            return false;
        }
        String banner = place.principalPhotoBase64();
        return banner != null && !banner.isBlank();
    }

    private void persistClosedMatch(Place place, Destination destination, LocalDateTime now) {
        Optional<Place> existing = existingMatch(place);
        if (existing.isEmpty() || existing.get().isPermanentlyClosed()) {
            return;
        }
        try {
            placePersistService.upsertPreservingOrigin(
                    place.toBuilder()
                            .id(existing.get().getId())
                            .name(PlaceRowDefaults.name(place.getName()))
                            .address(PlaceRowDefaults.address(place.getAddress()))
                            .destinationId(destination.getId())
                            .origin(existing.get().getOrigin())
                            .permanentlyClosed(true)
                            .googleSyncedAt(now)
                            .googleExpiresAt(now.plusDays(ttlDays))
                            .build());
        } catch (RuntimeException ex) {
            logger.warn(
                    "GOOGLE FALLBACK SERVICE - keeping the local page after save failed: {}",
                    ex.getMessage());
        }
    }

    private Optional<Place> existingMatch(Place place) {
        if (placeRepository == null || place == null) {
            return Optional.empty();
        }
        if (place.getGooglePlaceId() != null && !place.getGooglePlaceId().isBlank()) {
            Optional<Place> byGoogle =
                    placeRepository.findPlaceByGooglePlaceId(place.getGooglePlaceId());
            if (byGoogle.isPresent()) {
                return byGoogle;
            }
            if (linkRepository != null) {
                Optional<Place> byLink =
                        linkRepository
                                .findBySourceAndExternalId(
                                        br.voy.domain.entity.PlaceSource.GOOGLE,
                                        place.getGooglePlaceId())
                                .flatMap(link -> placeRepository.findPlaceById(link.getPlaceId()));
                if (byLink.isPresent()) {
                    return byLink;
                }
            }
        }
        return Optional.empty();
    }

    private long remaining(long started) {
        return timeoutMs - (System.currentTimeMillis() - started);
    }

    private String tripadvisorLocationId(Place saved) {
        if (tripadvisorMappingRepository == null || saved.getId() == null) {
            return null;
        }
        var mapping = tripadvisorMappingRepository.findByPlaceId(saved.getId());
        if (mapping.isEmpty()
                || mapping.get().getTripadvisorLocationId() == null
                || mapping.get().getTripadvisorLocationId().isBlank()) {
            return null;
        }
        return mapping.get().getTripadvisorLocationId();
    }

    private static boolean matchesType(Place place, String requested, String googleType) {
        if (requested == null || requested.isBlank()) {
            return true;
        }
        if (requested.equalsIgnoreCase(place.getCategory())) {
            return true;
        }
        if (containsType(place.getGoogleTypes(), requested)) {
            return true;
        }
        return googleType != null && containsType(place.getGoogleTypes(), googleType);
    }

    private static boolean containsType(String types, String needle) {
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

    private static double distanceKm(Coordinates center, Place place) {
        return GeoCalculator.haversineKm(
                center.getLatitude(),
                center.getLongitude(),
                place.getLatitude(),
                place.getLongitude(),
                6371d);
    }

    private NearbyPlaces callGoogle(
            Coordinates center, int radiusMeters, String placeType, long budgetMs) {
        if (budgetMs <= 0) {
            return null;
        }
        Future<NearbyPlaces> future =
                googleExecutor.submit(
                        () ->
                                googlePlacesPort.getNearbyPlacesWithoutPhotos(
                                        center, radiusMeters, placeType, null));
        try {
            return future.get(budgetMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException ex) {
            future.cancel(true);
            logger.warn("GOOGLE FALLBACK SERVICE - timeout after {} ms", budgetMs);
            return null;
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof RuntimeException) {
                throw (RuntimeException) ex.getCause();
            }
            throw new IllegalStateException(ex.getCause());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            return null;
        }
    }

    private static ExecutorService daemonPool(int size, String name) {
        return Executors.newFixedThreadPool(
                size,
                runnable -> {
                    Thread thread = new Thread(runnable, name);
                    thread.setDaemon(true);
                    return thread;
                });
    }
}
