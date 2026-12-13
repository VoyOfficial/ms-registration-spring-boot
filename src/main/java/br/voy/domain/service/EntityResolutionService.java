package br.voy.domain.service;

import br.voy.domain.entity.DedupBand;
import br.voy.domain.entity.DedupCandidate;
import br.voy.domain.entity.DedupState;
import br.voy.domain.entity.MergeResult;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.utils.GeoCalculator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class EntityResolutionService {

    private final double autoMerge;
    private final double reviewMin;
    private final double nameWeight;
    private final double distanceWeight;
    private final double categoryWeight;

    public EntityResolutionService() {
        this(0.85d, 0.65d, 0.50d, 0.35d, 0.15d);
    }

    @Autowired
    public EntityResolutionService(
            @Value("${voy.places.dedup.auto-merge:0.85}") double autoMerge,
            @Value("${voy.places.dedup.review-min:0.65}") double reviewMin,
            @Value("${voy.places.dedup.name-weight:0.50}") double nameWeight,
            @Value("${voy.places.dedup.distance-weight:0.35}") double distanceWeight,
            @Value("${voy.places.dedup.category-weight:0.15}") double categoryWeight) {
        this.autoMerge = autoMerge;
        this.reviewMin = reviewMin;
        this.nameWeight = nameWeight;
        this.distanceWeight = distanceWeight;
        this.categoryWeight = categoryWeight;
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
        return nameWeight * name + distanceWeight * distance + categoryWeight * category;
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
        Place hidden =
                absorbed.toBuilder()
                        .mergedIntoId(survivor.getId())
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        Place visible = survivor.toBuilder().visibility(PlaceVisibility.PUBLISHED).build();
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
                .state(
                        band == DedupBand.PENDING_REVIEW
                                ? DedupState.PENDING_REVIEW
                                : DedupState.KEPT_SEPARATE)
                .build();
    }
}
