package br.voy.domain.service;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.MunicipalBoundary;
import br.voy.domain.ports.OsmAdminBoundaryPort;
import br.voy.domain.repository.DestinationRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class DestinationProvisionService {

    private final DestinationRepository destinationRepository;
    private final DestinationResolver destinationResolver;
    private final OsmAdminBoundaryPort boundaryPort;
    private final boolean liveEnabled;

    @Autowired
    public DestinationProvisionService(
            DestinationRepository destinationRepository,
            DestinationResolver destinationResolver,
            OsmAdminBoundaryPort boundaryPort,
            @Value("${voy.opendata.live-enabled:true}") boolean liveEnabled) {
        this.destinationRepository = destinationRepository;
        this.destinationResolver = destinationResolver;
        this.boundaryPort = boundaryPort;
        this.liveEnabled = liveEnabled;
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

    public int provisionMissing(java.util.List<br.voy.domain.entity.Place> places, int limit) {
        int created = 0;
        if (places == null) {
            return 0;
        }
        for (br.voy.domain.entity.Place place : places) {
            if (created >= limit) {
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
            Destination saved = ensure(place.getLatitude(), place.getLongitude());
            if (saved != null && saved.getId() != null) {
                created++;
            }
        }
        return created;
    }

    private Destination save(MunicipalBoundary boundary) {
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
