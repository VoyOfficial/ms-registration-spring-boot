package br.voy.domain.service;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceDetails;
import br.voy.domain.entity.PlacePhoto;
import br.voy.domain.exception.googlePlaces.PlaceDetailsInvalidRequestApiClientException;
import br.voy.domain.exception.googlePlaces.PlaceDetailsNotFoundApiClientException;
import br.voy.domain.exception.googlePlaces.PlaceDetailsZeroResultsApiClientException;
import br.voy.domain.ports.DestinationQuotaPort;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.repository.PlaceRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javax.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class ListPhotoFillService {

    private final GooglePlacesPort googlePlacesPort;
    private final PlaceRepository placeRepository;
    private final DestinationRepository destinationRepository;
    private final DestinationResolver destinationResolver;
    private final DestinationQuotaPort destinationQuotaPort;
    private final DestinationQuotaCalculator quotaCalculator;
    private final int ttlDays;
    private final ExecutorService photoExecutor;

    @Autowired
    public ListPhotoFillService(
            GooglePlacesPort googlePlacesPort,
            PlaceRepository placeRepository,
            DestinationRepository destinationRepository,
            DestinationResolver destinationResolver,
            DestinationQuotaPort destinationQuotaPort,
            DestinationQuotaCalculator quotaCalculator,
            @Value("${voy.places.google.ttl-days:30}") int ttlDays) {
        this.googlePlacesPort = googlePlacesPort;
        this.placeRepository = placeRepository;
        this.destinationRepository = destinationRepository;
        this.destinationResolver = destinationResolver;
        this.destinationQuotaPort = destinationQuotaPort;
        this.quotaCalculator = quotaCalculator;
        this.ttlDays = ttlDays;
        this.photoExecutor =
                Executors.newFixedThreadPool(
                        2,
                        runnable -> {
                            Thread thread = new Thread(runnable, "list-photo-fill");
                            thread.setDaemon(true);
                            return thread;
                        });
    }

    public List<Place> fill(List<Place> page, Double latitude, Double longitude, long budgetMs) {
        if (page == null || page.isEmpty()) {
            return page == null ? List.of() : page;
        }
        Destination destination = resolveDestination(latitude, longitude);
        List<Place> loaded = new ArrayList<>();
        List<Future<Place>> futures = new ArrayList<>();
        for (Place place : page) {
            Place existing = withStoredPhoto(place);
            loaded.add(existing);
            if (!needsFill(existing) || budgetMs <= 0) {
                futures.add(null);
                if (needsFill(existing)) {
                    scheduleFill(existing, destination);
                }
                continue;
            }
            futures.add(photoExecutor.submit(() -> fillOne(existing, destination)));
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
                scheduleFill(original, destination);
                result.add(original);
                continue;
            }
            try {
                Place filled = future.get(remaining, TimeUnit.MILLISECONDS);
                result.add(filled == null ? original : filled);
            } catch (TimeoutException ex) {
                future.cancel(true);
                scheduleFill(original, destination);
                result.add(original);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                scheduleFill(original, destination);
                result.add(original);
            } catch (ExecutionException ex) {
                scheduleFill(original, destination);
                result.add(original);
            }
        }
        return result;
    }

    @PreDestroy
    public void shutdown() {
        photoExecutor.shutdownNow();
    }

    Place fillOne(Place place, Destination destination) {
        try {
            Place current = withStoredPhoto(place);
            if (!needsFill(current)) {
                return current;
            }
            boolean consumeQuota = !current.isLastResort();
            String reference = current.getPrincipalPhoto();
            if (reference == null || reference.isBlank()) {
                if (current.getGooglePlaceId() == null || current.getGooglePlaceId().isBlank()) {
                    return current;
                }
                if (consumeQuota && !consume(destination)) {
                    return current;
                }
                PlaceDetails details;
                try {
                    details =
                            googlePlacesPort.getPlaceDetailsWithoutPhotos(
                                    current.getGooglePlaceId());
                } catch (PlaceDetailsNotFoundApiClientException
                        | PlaceDetailsZeroResultsApiClientException
                        | PlaceDetailsInvalidRequestApiClientException ex) {
                    return stamp(current);
                } catch (RuntimeException ex) {
                    return current;
                }
                if (details == null) {
                    return current;
                }
                reference = details.getPrincipalPhotoReference();
                if (reference == null || reference.isBlank()) {
                    return stamp(current);
                }
                current = persistReference(current, reference);
            }
            if (consumeQuota && !consume(destination)) {
                return current;
            }
            PlacePhoto photo;
            try {
                photo = googlePlacesPort.fetchListPhoto(reference);
            } catch (RuntimeException ex) {
                return current;
            }
            if (photo == null) {
                return current;
            }
            if (photo.getImageBase64() == null || photo.getImageBase64().isBlank()) {
                return stamp(current);
            }
            storePhoto(current.getId(), photo);
            return current.toBuilder().photos(List.of(photo)).build();
        } catch (RuntimeException ex) {
            return place;
        }
    }

    private void scheduleFill(Place place, Destination destination) {
        if (place == null || place.getId() == null || !needsFill(place)) {
            return;
        }
        photoExecutor.execute(() -> fillOne(place, destination));
    }

    private boolean needsFill(Place place) {
        if (place == null || hasBanner(place) || recentlyChecked(place)) {
            return false;
        }
        boolean hasReference =
                place.getPrincipalPhoto() != null && !place.getPrincipalPhoto().isBlank();
        boolean hasGoogleId =
                place.getGooglePlaceId() != null && !place.getGooglePlaceId().isBlank();
        return hasReference || hasGoogleId;
    }

    private boolean recentlyChecked(Place place) {
        return place.getPhotoCheckedAt() != null
                && place.getPhotoCheckedAt().isAfter(LocalDateTime.now().minusDays(ttlDays));
    }

    private boolean consume(Destination destination) {
        if (destination == null || destination.getId() == null || !destination.hasQuota()) {
            return false;
        }
        int limit = quotaCalculator.effectiveDailyLimit(destination, LocalDate.now());
        if (limit <= 0) {
            return false;
        }
        try {
            return destinationQuotaPort.tryConsume(destination.getId(), LocalDate.now(), limit);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private Destination resolveDestination(Double latitude, Double longitude) {
        if (latitude == null || longitude == null || destinationRepository == null) {
            return null;
        }
        return destinationResolver.resolve(latitude, longitude, destinationRepository.findAll());
    }

    private Place persistReference(Place place, String reference) {
        Place updated = place.toBuilder().principalPhoto(reference).photos(List.of()).build();
        if (place.getId() != null) {
            placeRepository.savePlace(updated);
        }
        return place.toBuilder().principalPhoto(reference).build();
    }

    private Place stamp(Place place) {
        LocalDateTime now = LocalDateTime.now();
        Place updated = place.toBuilder().photoCheckedAt(now).photos(List.of()).build();
        if (place.getId() != null) {
            placeRepository.savePlace(updated);
        }
        return place.toBuilder().photoCheckedAt(now).build();
    }

    private Place withStoredPhoto(Place place) {
        if (place == null || place.getId() == null || hasBanner(place)) {
            return place;
        }
        var photos = placeRepository.findAllPlacePhotoById(place.getId());
        if (photos.isEmpty() || photos.get() == null || photos.get().isEmpty()) {
            return place;
        }
        return place.toBuilder().photos(photos.get()).build();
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
        try {
            placeRepository.savePlacePhoto(placeId, photo);
        } catch (RuntimeException ex) {
            return;
        }
    }

    private static boolean hasBanner(Place place) {
        if (place == null) {
            return false;
        }
        String banner = place.principalPhotoBase64();
        return banner != null && !banner.isBlank();
    }
}
