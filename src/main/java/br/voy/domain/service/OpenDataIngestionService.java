package br.voy.domain.service;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.GeoPolygon;
import br.voy.domain.entity.OpenPlaceRecord;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.ports.OpenDataSourcePort;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class OpenDataIngestionService {

    private final PlaceRepository placeRepository;
    private final PlaceSourceLinkRepository linkRepository;
    private final DestinationRepository destinationRepository;
    private final List<OpenDataSourcePort> sources;
    private final EntityResolutionService entityResolutionService;

    public OpenDataIngestionService(
            PlaceRepository placeRepository, PlaceSourceLinkRepository linkRepository) {
        this(placeRepository, linkRepository, null, List.of(), null);
    }

    @Autowired
    public OpenDataIngestionService(
            PlaceRepository placeRepository,
            PlaceSourceLinkRepository linkRepository,
            DestinationRepository destinationRepository,
            List<OpenDataSourcePort> sources,
            EntityResolutionService entityResolutionService) {
        this.placeRepository = placeRepository;
        this.linkRepository = linkRepository;
        this.destinationRepository = destinationRepository;
        this.sources = sources == null ? List.of() : sources;
        this.entityResolutionService = entityResolutionService;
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
                        .orElseThrow(() -> new IllegalArgumentException("destination missing"));
        GeoPolygon polygon = GeoPolygon.parse(destination.getPolygonGeoJson());
        double buffer = destination.getBufferKm() == null ? 3d : destination.getBufferKm();
        int created = 0;
        for (OpenDataSourcePort source : sources) {
            if (source.source() != wanted) {
                continue;
            }
            created += ingest(source.readWithin(polygon, buffer), polygon, buffer);
        }
        return created;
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
            var existing =
                    linkRepository.findBySourceAndExternalId(
                            record.getSource(), record.getExternalId());
            if (existing.isPresent()) {
                Place current =
                        placeRepository.findPlaceById(existing.get().getPlaceId()).orElseThrow();
                placeRepository.savePlace(copyRecord(current, record));
                continue;
            }
            Place saved =
                    placeRepository.savePlace(
                            Place.builder()
                                    .name(record.getName())
                                    .latitude(record.getLatitude())
                                    .longitude(record.getLongitude())
                                    .category(record.getCategory())
                                    .origin(record.getSource().toOrigin())
                                    .local(false)
                                    .visibility(PlaceVisibility.PUBLISHED)
                                    .build());
            linkRepository.save(
                    PlaceSourceLink.builder()
                            .placeId(saved.getId())
                            .source(record.getSource())
                            .externalId(record.getExternalId())
                            .linkedAt(LocalDateTime.now())
                            .build());
            if (entityResolutionService != null) {
                entityResolutionService.resolveIncoming(saved);
            }
            created++;
        }
        return created;
    }

    private static Place copyRecord(Place current, OpenPlaceRecord record) {
        return current.toBuilder()
                .name(record.getName())
                .latitude(record.getLatitude())
                .longitude(record.getLongitude())
                .category(record.getCategory())
                .origin(current.getOrigin())
                .local(current.isLocal())
                .visibility(current.getVisibility())
                .build();
    }
}
