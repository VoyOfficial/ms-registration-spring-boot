package br.voy.infrastructure.repository.relational;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.PeakPeriod;
import br.voy.domain.repository.DestinationRepository;
import br.voy.infrastructure.model.DestinationModel;
import br.voy.infrastructure.model.DestinationPeakPeriodModel;
import br.voy.infrastructure.model.DestinationQuotaModel;
import br.voy.infrastructure.repository.jpa.DestinationJpaRepository;
import br.voy.infrastructure.repository.jpa.DestinationPeakPeriodJpaRepository;
import br.voy.infrastructure.repository.jpa.DestinationQuotaJpaRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class RelationalDestinationRepository implements DestinationRepository {

    @Autowired private DestinationJpaRepository destinationJpaRepository;
    @Autowired private DestinationQuotaJpaRepository destinationQuotaJpaRepository;
    @Autowired private DestinationPeakPeriodJpaRepository destinationPeakPeriodJpaRepository;

    @Override
    public List<Destination> findAll() {
        List<DestinationModel> models = destinationJpaRepository.findAll();
        Map<Long, DestinationQuotaModel> quotas = new HashMap<>();
        for (DestinationQuotaModel quota : destinationQuotaJpaRepository.findAll()) {
            quotas.put(quota.getDestinationId(), quota);
        }
        Map<Long, List<PeakPeriod>> peaks = new HashMap<>();
        for (DestinationPeakPeriodModel period : destinationPeakPeriodJpaRepository.findAll()) {
            peaks.computeIfAbsent(period.getDestinationId(), key -> new ArrayList<>())
                    .add(period.toDomain());
        }
        List<Destination> destinations = new ArrayList<>();
        for (DestinationModel model : models) {
            DestinationQuotaModel quota = quotas.get(model.getId());
            destinations.add(
                    model.toDomain(
                            quota == null ? null : quota.getDailyGoogleCalls(),
                            quota == null ? null : quota.getPeakMultiplier(),
                            peaks.getOrDefault(model.getId(), List.of())));
        }
        return destinations;
    }

    @Override
    public Optional<Destination> findById(Long id) {
        return destinationJpaRepository.findById(id).map(this::toDomain);
    }

    @Override
    public Optional<Destination> findBySlug(String slug) {
        return destinationJpaRepository.findBySlug(slug).map(this::toDomain);
    }

    @Override
    public Destination save(Destination destination) {
        java.time.LocalDateTime createdAt = java.time.LocalDateTime.now();
        if (destination.getId() != null) {
            createdAt =
                    destinationJpaRepository
                            .findById(destination.getId())
                            .map(DestinationModel::getCreatedAt)
                            .orElse(createdAt);
        }
        DestinationModel model =
                DestinationModel.builder()
                        .id(destination.getId())
                        .slug(destination.getSlug())
                        .name(destination.getName())
                        .centroidLatitude(destination.getCentroidLatitude())
                        .centroidLongitude(destination.getCentroidLongitude())
                        .polygonGeoJson(destination.getPolygonGeoJson())
                        .bufferKm(destination.getBufferKm())
                        .defaultRadiusKm(destination.getDefaultRadiusKm())
                        .coverageVerifiedAt(destination.getCoverageVerifiedAt())
                        .coverageRates(destination.getCoverageRates())
                        .createdAt(createdAt)
                        .build();
        Destination saved = toDomain(destinationJpaRepository.save(model));
        persistQuota(saved.getId(), destination);
        return toDomain(destinationJpaRepository.save(model));
    }

    @Override
    public int countProvisionedSince(java.time.LocalDateTime since) {
        return destinationJpaRepository.countBySlugStartingWithAndCreatedAtGreaterThanEqual(
                "osm-", since);
    }

    private void persistQuota(Long destinationId, Destination destination) {
        if (destinationId == null || destination.getDailyGoogleCalls() == null) {
            return;
        }
        DestinationQuotaModel quota =
                destinationQuotaJpaRepository
                        .findByDestinationId(destinationId)
                        .orElseGet(DestinationQuotaModel::new);
        quota.setDestinationId(destinationId);
        quota.setDailyGoogleCalls(destination.getDailyGoogleCalls());
        quota.setPeakMultiplier(
                destination.getPeakMultiplier() == null
                        ? new java.math.BigDecimal("2.5")
                        : destination.getPeakMultiplier());
        destinationQuotaJpaRepository.save(quota);
    }

    private Destination toDomain(DestinationModel model) {
        DestinationQuotaModel quota =
                destinationQuotaJpaRepository.findByDestinationId(model.getId()).orElse(null);
        List<PeakPeriod> peaks = new ArrayList<>();
        for (DestinationPeakPeriodModel period :
                destinationPeakPeriodJpaRepository.findByDestinationId(model.getId())) {
            peaks.add(period.toDomain());
        }
        return model.toDomain(
                quota == null ? null : quota.getDailyGoogleCalls(),
                quota == null ? null : quota.getPeakMultiplier(),
                peaks);
    }
}
