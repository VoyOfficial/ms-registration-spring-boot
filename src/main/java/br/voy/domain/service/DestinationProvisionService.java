package br.voy.domain.service;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.MunicipalBoundary;
import br.voy.domain.entity.Place;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.ports.OsmAdminBoundaryPort;
import br.voy.domain.repository.DestinationRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class DestinationProvisionService {

    private final DestinationRepository destinationRepository;
    private final DestinationResolver destinationResolver;
    private final OsmAdminBoundaryPort boundaryPort;
    private final CurrentUserPort currentUserPort;
    private final Executor taskExecutor;
    private final boolean liveEnabled;
    private final int dailyMax;

    public DestinationProvisionService(
            DestinationRepository destinationRepository,
            DestinationResolver destinationResolver,
            OsmAdminBoundaryPort boundaryPort,
            boolean liveEnabled) {
        this(destinationRepository, destinationResolver, boundaryPort, null, null, liveEnabled, 20);
    }

    @Autowired
    public DestinationProvisionService(
            DestinationRepository destinationRepository,
            DestinationResolver destinationResolver,
            OsmAdminBoundaryPort boundaryPort,
            CurrentUserPort currentUserPort,
            @Qualifier("taskExecutor") Executor taskExecutor,
            @Value("${voy.opendata.live-enabled:true}") boolean liveEnabled,
            @Value("${voy.opendata.destination-create-daily-max:20}") int dailyMax) {
        this.destinationRepository = destinationRepository;
        this.destinationResolver = destinationResolver;
        this.boundaryPort = boundaryPort;
        this.currentUserPort = currentUserPort;
        this.taskExecutor = taskExecutor;
        this.liveEnabled = liveEnabled;
        this.dailyMax = dailyMax <= 0 ? 20 : dailyMax;
    }

    public Destination ensure(double latitude, double longitude) {
        Destination existing =
                destinationResolver.resolve(latitude, longitude, destinationRepository.findAll());
        if (existing != null) {
            return existing;
        }
        if (!liveEnabled || boundaryPort == null) {
            return null;
        }
        if (currentUserPort == null || currentUserPort.getCurrentUserId() == null) {
            return null;
        }
        if (overCap()) {
            return null;
        }
        if (taskExecutor == null) {
            return provisionNow(latitude, longitude);
        }
        taskExecutor.execute(() -> provisionNow(latitude, longitude));
        return null;
    }

    public Destination provisionNow(double latitude, double longitude) {
        Destination existing =
                destinationResolver.resolve(latitude, longitude, destinationRepository.findAll());
        if (existing != null) {
            return existing;
        }
        if (!liveEnabled || boundaryPort == null || overCap()) {
            return null;
        }
        try {
            Optional<MunicipalBoundary> boundary =
                    boundaryPort.findMunicipality(latitude, longitude);
            if (boundary.isEmpty()
                    || boundary.get().getPolygonGeoJson() == null
                    || boundary.get().getPolygonGeoJson().isBlank()) {
                return null;
            }
            return save(boundary.get());
        } catch (RuntimeException ex) {
            return null;
        }
    }

    public int provisionMissing(List<Place> places, int limit) {
        int lookups = 0;
        if (places == null) {
            return 0;
        }
        for (Place place : places) {
            if (lookups >= limit) {
                break;
            }
            Destination before =
                    destinationResolver.resolve(
                            place.getLatitude(),
                            place.getLongitude(),
                            destinationRepository.findAll());
            if (before != null) {
                continue;
            }
            lookups++;
            provisionNow(place.getLatitude(), place.getLongitude());
        }
        return lookups;
    }

    private boolean overCap() {
        try {
            return destinationRepository.countProvisionedSince(LocalDateTime.now().minusDays(1))
                    >= dailyMax;
        } catch (RuntimeException ex) {
            return true;
        }
    }

    private Destination save(MunicipalBoundary boundary) {
        if (overCap()) {
            return null;
        }
        String slug = "osm-" + boundary.getRelationId();
        Optional<Destination> present = destinationRepository.findBySlug(slug);
        if (present.isPresent()) {
            return present.get();
        }
        Destination draft =
                Destination.builder()
                        .slug(slug)
                        .name(boundary.getName() == null ? slug : boundary.getName())
                        .centroidLatitude(boundary.getCentroidLatitude())
                        .centroidLongitude(boundary.getCentroidLongitude())
                        .polygonGeoJson(boundary.getPolygonGeoJson())
                        .bufferKm(3d)
                        .defaultRadiusKm(10d)
                        .dailyGoogleCalls(150)
                        .peakMultiplier(new BigDecimal("2.5"))
                        .build();
        try {
            return destinationRepository.save(draft);
        } catch (RuntimeException ex) {
            return destinationRepository.findBySlug(slug).orElse(null);
        }
    }
}
