package br.voy.domain.service;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.GeoPolygon;
import br.voy.domain.entity.OpenPlaceRecord;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.ports.GeoJsonPolygonPort;
import br.voy.domain.ports.OpenDataSourcePort;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class OpenDataIngestionService {

    private final PlaceRepository placeRepository;
    private final PlaceSourceLinkRepository linkRepository;
    private final DestinationRepository destinationRepository;
    private final List<OpenDataSourcePort> sources;
    private final EntityResolutionService entityResolutionService;
    private final DestinationAssignment destinationAssignment;
    private final TripadvisorMappingService tripadvisorMappingService;
    private final TransactionTemplate transactionTemplate;
    private final GeoJsonPolygonPort geoJsonPolygonPort;
    private final OwnBasePlaceMatcher ownBasePlaceMatcher;
    private String lastError;

    public String lastError() {
        return lastError;
    }

    public void clearLastError() {
        lastError = null;
    }

    private void rememberError(String message) {
        if (lastError == null || lastError.isBlank()) {
            lastError = message;
        }
    }

    public OpenDataIngestionService(
            PlaceRepository placeRepository, PlaceSourceLinkRepository linkRepository) {
        this(placeRepository, linkRepository, null, List.of(), null, null, null, null, null, null);
    }

    public OpenDataIngestionService(
            PlaceRepository placeRepository,
            PlaceSourceLinkRepository linkRepository,
            DestinationRepository destinationRepository,
            List<OpenDataSourcePort> sources,
            EntityResolutionService entityResolutionService,
            DestinationAssignment destinationAssignment) {
        this(
                placeRepository,
                linkRepository,
                destinationRepository,
                sources,
                entityResolutionService,
                destinationAssignment,
                null,
                null,
                null,
                null);
    }

    @Autowired
    public OpenDataIngestionService(
            PlaceRepository placeRepository,
            PlaceSourceLinkRepository linkRepository,
            DestinationRepository destinationRepository,
            List<OpenDataSourcePort> sources,
            EntityResolutionService entityResolutionService,
            DestinationAssignment destinationAssignment,
            TripadvisorMappingService tripadvisorMappingService,
            PlatformTransactionManager transactionManager,
            GeoJsonPolygonPort geoJsonPolygonPort,
            OwnBasePlaceMatcher ownBasePlaceMatcher) {
        this.placeRepository = placeRepository;
        this.linkRepository = linkRepository;
        this.destinationRepository = destinationRepository;
        this.sources = sources == null ? List.of() : sources;
        this.entityResolutionService = entityResolutionService;
        this.destinationAssignment = destinationAssignment;
        this.tripadvisorMappingService = tripadvisorMappingService;
        this.transactionTemplate =
                transactionManager == null ? null : new TransactionTemplate(transactionManager);
        this.geoJsonPolygonPort = geoJsonPolygonPort;
        this.ownBasePlaceMatcher =
                ownBasePlaceMatcher == null
                        ? new OwnBasePlaceMatcher(placeRepository, linkRepository)
                        : ownBasePlaceMatcher;
    }

    public int syncAll() {
        return syncAll(null);
    }

    public int syncAll(PlaceSource wanted) {
        if (destinationRepository == null) {
            return 0;
        }
        java.util.Map<PlaceSource, List<OpenPlaceRecord>> extracts =
                new java.util.EnumMap<>(PlaceSource.class);
        for (OpenDataSourcePort source : sources) {
            if (wanted != null && source.source() != wanted) {
                continue;
            }
            if (source.readsPerDestination()) {
                continue;
            }
            extracts.put(source.source(), source.readAll());
        }
        int created = 0;
        for (Destination destination : destinationRepository.findAll()) {
            try {
                created += ingestDestination(destination, extracts);
            } catch (RuntimeException ex) {
                rememberError(ex.getMessage());
            }
        }
        return created;
    }

    public int sync(String destinationSlug) {
        int created = 0;
        for (OpenDataSourcePort source : sources) {
            created += syncSource(destinationSlug, source.source());
        }
        return created;
    }

    public int syncSource(String destinationSlug, PlaceSource wanted) {
        Destination destination =
                destinationRepository
                        .findBySlug(destinationSlug)
                        .orElseThrow(br.voy.domain.exception.DestinationMissingException::new);
        GeoPolygon polygon = geoJsonPolygonPort.parse(destination.getPolygonGeoJson());
        double buffer = destination.getBufferKm() == null ? 3d : destination.getBufferKm();
        int created = 0;
        for (OpenDataSourcePort source : sources) {
            if (source.source() != wanted) {
                continue;
            }
            created += ingestWithin(source, polygon, buffer);
        }
        return created;
    }

    private int ingestDestination(
            Destination destination, java.util.Map<PlaceSource, List<OpenPlaceRecord>> extracts) {
        if (geoJsonPolygonPort == null) {
            return 0;
        }
        GeoPolygon polygon = geoJsonPolygonPort.parse(destination.getPolygonGeoJson());
        double buffer = destination.getBufferKm() == null ? 3d : destination.getBufferKm();
        int created = 0;
        for (OpenDataSourcePort source : sources) {
            if (source.readsPerDestination()) {
                created += ingestWithin(source, polygon, buffer);
                continue;
            }
            List<OpenPlaceRecord> records = extracts.getOrDefault(source.source(), List.of());
            created += ingest(filterWithin(records, polygon, buffer), polygon, buffer);
        }
        return created;
    }

    private int ingestWithin(OpenDataSourcePort source, GeoPolygon polygon, double buffer) {
        int[] created = new int[] {0};
        boolean truncated =
                source.readWithinBatches(
                        polygon, buffer, records -> created[0] += ingest(records, polygon, buffer));
        if (truncated) {
            rememberError("open data tile cap exceeded");
        }
        return created[0];
    }

    private static List<OpenPlaceRecord> filterWithin(
            List<OpenPlaceRecord> records, GeoPolygon polygon, double bufferKm) {
        List<OpenPlaceRecord> inside = new java.util.ArrayList<>();
        for (OpenPlaceRecord record : records) {
            if (polygon == null
                    || polygon.contains(record.getLatitude(), record.getLongitude(), bufferKm)) {
                inside.add(record);
            }
        }
        return inside;
    }

    public int ingest(List<OpenPlaceRecord> records, GeoPolygon polygon, double bufferKm) {
        int created = 0;
        if (records == null) {
            return 0;
        }
        for (OpenPlaceRecord record : records) {
            if (polygon != null
                    && !polygon.contains(record.getLatitude(), record.getLongitude(), bufferKm)) {
                continue;
            }
            created += ingestOne(record);
        }
        return created;
    }

    private int ingestOne(OpenPlaceRecord record) {
        if (transactionTemplate == null) {
            return ingestRecord(record);
        }
        Integer created = transactionTemplate.execute(status -> ingestRecord(record));
        return created == null ? 0 : created;
    }

    private int ingestRecord(OpenPlaceRecord record) {
        var existing =
                linkRepository.findBySourceAndExternalId(
                        record.getSource(), record.getExternalId());
        if (existing.isPresent()) {
            var current = placeRepository.findPlaceById(existing.get().getPlaceId());
            if (current.isEmpty()) {
                return 0;
            }
            var canonical = ownBasePlaceMatcher.canonicalPublished(current.get());
            if (canonical.isEmpty()) {
                return 0;
            }
            Place updated = placeRepository.savePlace(copyRecord(canonical.get(), record));
            fillTripadvisor(updated.getId(), record);
            return 0;
        }
        Place draft =
                Place.builder()
                        .name(PlaceRowDefaults.name(record.getName()))
                        .address(PlaceRowDefaults.address(record.getAddress()))
                        .latitude(record.getLatitude())
                        .longitude(record.getLongitude())
                        .category(record.getCategory())
                        .origin(record.getSource().toOrigin())
                        .chain(chainFlag(record))
                        .local(false)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        if (destinationAssignment != null) {
            draft = destinationAssignment.assign(draft);
        }
        Place saved = placeRepository.savePlace(draft);
        linkRepository.save(
                PlaceSourceLink.builder()
                        .placeId(saved.getId())
                        .source(record.getSource())
                        .externalId(record.getExternalId())
                        .linkedAt(LocalDateTime.now())
                        .build());
        fillTripadvisor(saved.getId(), record);
        if (entityResolutionService != null) {
            entityResolutionService.resolveIncoming(saved);
        }
        return 1;
    }

    private void fillTripadvisor(Long placeId, OpenPlaceRecord record) {
        if (tripadvisorMappingService == null || record.getTripadvisorLocationId() == null) {
            return;
        }
        if (record.getSource() == PlaceSource.CADASTUR) {
            return;
        }
        tripadvisorMappingService.fillFromSource(
                placeId, record.getTripadvisorLocationId(), record.getSource().name());
    }

    private static boolean chainFlag(OpenPlaceRecord record) {
        if (record.getSource() == PlaceSource.CADASTUR) {
            return false;
        }
        return record.isChain();
    }

    private static Place copyRecord(Place current, OpenPlaceRecord record) {
        String address = current.getAddress();
        if (record.getAddress() != null && !record.getAddress().isBlank()) {
            address = PlaceRowDefaults.address(record.getAddress());
        }
        if (address == null) {
            address = "";
        }
        return current.toBuilder()
                .name(PlaceRowDefaults.name(record.getName()))
                .address(address)
                .latitude(record.getLatitude())
                .longitude(record.getLongitude())
                .category(record.getCategory())
                .origin(current.getOrigin())
                .chain(chainFlag(record))
                .local(current.isLocal())
                .visibility(current.getVisibility())
                .build();
    }
}
