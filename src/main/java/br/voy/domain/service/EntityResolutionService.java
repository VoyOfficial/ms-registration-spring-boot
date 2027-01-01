package br.voy.domain.service;

import br.voy.domain.entity.DedupBand;
import br.voy.domain.entity.DedupCandidate;
import br.voy.domain.entity.DedupState;
import br.voy.domain.entity.Destination;
import br.voy.domain.entity.MergeResult;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.repository.DedupCandidateRepository;
import br.voy.domain.repository.DestinationRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import br.voy.domain.repository.TripadvisorMappingRepository;
import br.voy.domain.utils.GeoCalculator;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EntityResolutionService {

    private final double autoMerge;
    private final double reviewMin;
    private final double nameWeight;
    private final double distanceWeight;
    private final double categoryWeight;
    private final int addressMatchMeters;
    private final int addressExactMatchMeters;
    private final PlaceRepository placeRepository;
    private final PlaceSourceLinkRepository linkRepository;
    private final DedupCandidateRepository dedupCandidateRepository;

    @Autowired(required = false)
    private DestinationRepository destinationRepository;

    @Autowired(required = false)
    private TripadvisorMappingRepository tripadvisorMappingRepository;

    public EntityResolutionService() {
        this(null, null, null, 0.85d, 0.65d, 0.50d, 0.35d, 0.15d, 50, 150);
    }

    public EntityResolutionService(
            PlaceRepository placeRepository,
            PlaceSourceLinkRepository linkRepository,
            DedupCandidateRepository dedupCandidateRepository,
            double autoMerge,
            double reviewMin,
            double nameWeight,
            double distanceWeight,
            double categoryWeight) {
        this(
                placeRepository,
                linkRepository,
                dedupCandidateRepository,
                autoMerge,
                reviewMin,
                nameWeight,
                distanceWeight,
                categoryWeight,
                50,
                150);
    }

    @Autowired
    public EntityResolutionService(
            PlaceRepository placeRepository,
            PlaceSourceLinkRepository linkRepository,
            DedupCandidateRepository dedupCandidateRepository,
            @Value("${voy.places.dedup.auto-merge:0.85}") double autoMerge,
            @Value("${voy.places.dedup.review-min:0.65}") double reviewMin,
            @Value("${voy.places.dedup.name-weight:0.50}") double nameWeight,
            @Value("${voy.places.dedup.distance-weight:0.35}") double distanceWeight,
            @Value("${voy.places.dedup.category-weight:0.15}") double categoryWeight,
            @Value("${voy.places.dedup.address-match-meters:50}") int addressMatchMeters,
            @Value("${voy.places.dedup.address-exact-match-meters:150}")
                    int addressExactMatchMeters) {
        this.placeRepository = placeRepository;
        this.linkRepository = linkRepository;
        this.dedupCandidateRepository = dedupCandidateRepository;
        this.autoMerge = autoMerge;
        this.reviewMin = reviewMin;
        this.nameWeight = nameWeight;
        this.distanceWeight = distanceWeight;
        this.categoryWeight = categoryWeight;
        this.addressMatchMeters = addressMatchMeters;
        this.addressExactMatchMeters = addressExactMatchMeters;
    }

    private int addressSearchMeters() {
        return Math.max(addressMatchMeters, addressExactMatchMeters);
    }

    public DedupBand decide(double score) {
        if (score >= autoMerge) {
            return DedupBand.AUTO_MERGE;
        }
        if (score >= reviewMin) {
            return DedupBand.PENDING_REVIEW;
        }
        return DedupBand.SEPARATE;
    }

    public double score(Place left, Place right) {
        double name = PlaceNameNormalizer.similarity(left.getName(), right.getName());
        double kilometers =
                GeoCalculator.haversineKm(
                        left.getLatitude(),
                        left.getLongitude(),
                        right.getLatitude(),
                        right.getLongitude(),
                        6371d);
        double distance;
        if (kilometers <= 0.03d) {
            distance = 1d;
        } else if (kilometers >= 0.5d) {
            distance = 0d;
        } else {
            distance = 1d - ((kilometers - 0.03d) / 0.47d);
        }
        double category =
                PlaceNameNormalizer.normalize(left.getCategory())
                                .equals(PlaceNameNormalizer.normalize(right.getCategory()))
                        ? 1d
                        : 0d;
        double scored = nameWeight * name + distanceWeight * distance + categoryWeight * category;
        if (AddressDedupRule.closes(left, right, addressMatchMeters, addressExactMatchMeters)) {
            return Math.max(scored, autoMerge);
        }
        return scored;
    }

    public Place hideIncoming(Place incoming) {
        return incoming.toBuilder().visibility(PlaceVisibility.PENDING_REVIEW).build();
    }

    public MergeResult merge(Place left, Place right, List<PlaceSourceLink> links) {
        Place survivor = left.getId() <= right.getId() ? left : right;
        Place absorbed = left.getId() <= right.getId() ? right : left;
        Map<String, PlaceSourceLink> unique = new LinkedHashMap<>();
        if (links != null) {
            for (PlaceSourceLink link : links) {
                String key = link.getSource() + ":" + link.getExternalId();
                unique.putIfAbsent(key, link.toBuilder().placeId(survivor.getId()).build());
            }
        }
        String absorbedGoogleId = absorbed.getGooglePlaceId();
        boolean moveGoogleId =
                (survivor.getGooglePlaceId() == null || survivor.getGooglePlaceId().isBlank())
                        && absorbedGoogleId != null
                        && !absorbedGoogleId.isBlank();
        Place hidden =
                absorbed.toBuilder()
                        .mergedIntoId(survivor.getId())
                        .visibility(PlaceVisibility.PUBLISHED)
                        .googlePlaceId(moveGoogleId ? null : absorbed.getGooglePlaceId())
                        .build();
        Place visible =
                survivor.toBuilder()
                        .visibility(PlaceVisibility.PUBLISHED)
                        .local(left.isLocal() || right.isLocal())
                        .googlePlaceId(
                                moveGoogleId ? absorbedGoogleId : survivor.getGooglePlaceId())
                        .build();
        return new MergeResult(visible, hidden, new ArrayList<>(unique.values()));
    }

    public DedupCandidate candidate(Place left, Place right, double score, DedupBand band) {
        long low = DedupCandidate.low(left.getId(), right.getId());
        long high = DedupCandidate.high(left.getId(), right.getId());
        return DedupCandidate.builder()
                .placeAId(left.getId())
                .placeBId(right.getId())
                .placeLowId(low)
                .placeHighId(high)
                .score(score)
                .state(stateFor(band))
                .createdAt(LocalDateTime.now())
                .build();
    }

    @Transactional
    public int resolveOutstanding() {
        int applied = 0;
        if (destinationRepository != null) {
            for (Destination destination : destinationRepository.findAll()) {
                applied +=
                        pairPlaces(
                                placeRepository.findResolvablePlacesWithoutPhotosByDestinationId(
                                        destination.getId()));
            }
            applied +=
                    pairPlaces(
                            placeRepository.findResolvablePlacesWithoutPhotosMissingDestination());
            return applied;
        }
        return pairPlaces(placeRepository.findResolvablePlacesWithoutPhotos());
    }

    @Transactional
    public int healAddressDuplicates() {
        int applied = 0;
        if (placeRepository == null) {
            return 0;
        }
        for (Place current : placeRepository.findResolvablePlacesWithoutPhotos()) {
            if (current.getVisibility() != null
                    && current.getVisibility() != PlaceVisibility.PUBLISHED) {
                continue;
            }
            List<Place> candidates =
                    placeRepository.findResolvablePlacesWithoutPhotosNear(
                            current.getLatitude(), current.getLongitude(), addressSearchMeters());
            for (Place other : candidates) {
                if (other.getId() == null
                        || current.getId() == null
                        || other.getId() <= current.getId()) {
                    continue;
                }
                if (other.getVisibility() != null
                        && other.getVisibility() != PlaceVisibility.PUBLISHED) {
                    continue;
                }
                if (!AddressDedupRule.closes(
                        current, other, addressMatchMeters, addressExactMatchMeters)) {
                    continue;
                }
                if (persistPair(current, other, null)) {
                    applied++;
                }
            }
        }
        return applied;
    }

    private int pairPlaces(List<Place> places) {
        int applied = 0;
        for (Place current : places) {
            List<Place> candidates =
                    placeRepository.findResolvablePlacesWithoutPhotosNear(
                            current.getLatitude(), current.getLongitude(), 500);
            for (Place other : candidates) {
                if (other.getId() == null
                        || current.getId() == null
                        || other.getId() <= current.getId()) {
                    continue;
                }
                if (!sameDedupNeighborhood(current, other)) {
                    continue;
                }
                if (persistPair(current, other, null)) {
                    applied++;
                }
            }
        }
        return applied;
    }

    @Transactional
    public DedupBand resolveIncoming(Place incoming) {
        if (incoming == null || incoming.getId() == null || placeRepository == null) {
            return DedupBand.SEPARATE;
        }
        Place best = null;
        double bestScore = -1d;
        boolean addressMerged = false;
        for (Place other :
                placeRepository.findResolvablePlacesWithoutPhotosNear(
                        incoming.getLatitude(), incoming.getLongitude(), 500)) {
            if (!sameDedupNeighborhood(incoming, other)) {
                continue;
            }
            if (other.getId() == null || other.getId().equals(incoming.getId())) {
                continue;
            }
            if (AddressDedupRule.closes(
                    incoming, other, addressMatchMeters, addressExactMatchMeters)) {
                persistPair(other, incoming, incoming.getId());
                Place reloadedIncoming = reload(incoming);
                Place reloadedOther = reload(other);
                if (reloadedIncoming.getMergedIntoId() != null
                        || reloadedOther.getMergedIntoId() != null) {
                    addressMerged = true;
                    incoming = reloadedIncoming;
                    break;
                }
            }
            double scored = score(incoming, other);
            if (scored > bestScore) {
                bestScore = scored;
                best = other;
            }
        }
        if (addressMerged) {
            return DedupBand.AUTO_MERGE;
        }
        if (best == null) {
            return DedupBand.SEPARATE;
        }
        DedupBand band = decide(bestScore);
        persistPair(best, incoming, incoming.getId());
        return band;
    }

    public boolean resolveStoredPair(Long leftId, Long rightId) {
        Place left =
                placeRepository
                        .findPlaceById(leftId)
                        .orElseThrow(br.voy.domain.exception.PlaceMissingException::new);
        Place right =
                placeRepository
                        .findPlaceById(rightId)
                        .orElseThrow(br.voy.domain.exception.PlaceMissingException::new);
        return persistPair(left, right, null);
    }

    private boolean persistPair(Place left, Place right, Long incomingId) {
        if (left.getId() == null || right.getId() == null || left.getId().equals(right.getId())) {
            return false;
        }
        long low = DedupCandidate.low(left.getId(), right.getId());
        long high = DedupCandidate.high(left.getId(), right.getId());
        DedupCandidate existing = dedupCandidateRepository.findByPair(low, high).orElse(null);
        if (existing != null && !reevaluateAutomatic(existing)) {
            return false;
        }
        Place older = left.getId() < right.getId() ? reload(left) : reload(right);
        Place newer = left.getId() < right.getId() ? reload(right) : reload(left);
        if (older.getMergedIntoId() != null || newer.getMergedIntoId() != null) {
            return false;
        }
        double scored = score(older, newer);
        DedupBand band = decide(scored);
        if (band == DedupBand.AUTO_MERGE) {
            List<PlaceSourceLink> links = new ArrayList<>();
            links.addAll(linkRepository.findByPlaceId(older.getId()));
            links.addAll(linkRepository.findByPlaceId(newer.getId()));
            MergeResult merged = merge(older, newer, links);
            Place survivor =
                    merged.getSurvivor().toBuilder()
                            .local(older.isLocal() || newer.isLocal())
                            .build();
            placeRepository.savePlaceAndFlush(merged.getMerged());
            placeRepository.savePlace(survivor);
            for (PlaceSourceLink link : merged.getLinks()) {
                linkRepository.save(link);
            }
            moveTripadvisorMapping(merged.getMerged().getId(), survivor.getId());
        } else if (band == DedupBand.PENDING_REVIEW && incomingId != null) {
            Place incoming = incomingId.equals(older.getId()) ? older : newer;
            placeRepository.savePlace(hideIncoming(incoming));
        }
        DedupCandidate next = candidate(older, newer, scored, band);
        if (existing != null) {
            next = next.toBuilder().id(existing.getId()).createdAt(existing.getCreatedAt()).build();
        }
        dedupCandidateRepository.save(next);
        return true;
    }

    private static boolean reevaluateAutomatic(DedupCandidate existing) {
        return existing.getState() == DedupState.KEPT_SEPARATE && existing.getResolvedBy() == null;
    }

    private static boolean sameDedupNeighborhood(Place left, Place right) {
        if (left.getDestinationId() != null
                && right.getDestinationId() != null
                && !left.getDestinationId().equals(right.getDestinationId())) {
            return false;
        }
        double kilometers =
                GeoCalculator.haversineKm(
                        left.getLatitude(),
                        left.getLongitude(),
                        right.getLatitude(),
                        right.getLongitude(),
                        6371d);
        return kilometers <= 0.5d;
    }

    public void moveTripadvisorMapping(Long absorbedId, Long survivorId) {
        if (tripadvisorMappingRepository == null || absorbedId == null || survivorId == null) {
            return;
        }
        if (tripadvisorMappingRepository.findByPlaceId(survivorId).isPresent()) {
            return;
        }
        tripadvisorMappingRepository
                .findByPlaceId(absorbedId)
                .ifPresent(
                        mapping -> {
                            tripadvisorMappingRepository.save(
                                    mapping.toBuilder().placeId(survivorId).build());
                            tripadvisorMappingRepository.deleteByPlaceId(absorbedId);
                        });
    }

    private Place reload(Place place) {
        return placeRepository.findPlaceById(place.getId()).orElse(place);
    }

    private static DedupState stateFor(DedupBand band) {
        if (band == DedupBand.AUTO_MERGE) {
            return DedupState.MERGED;
        }
        if (band == DedupBand.PENDING_REVIEW) {
            return DedupState.PENDING_REVIEW;
        }
        return DedupState.KEPT_SEPARATE;
    }
}
