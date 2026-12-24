package br.voy.domain.service;

import br.voy.domain.entity.Place;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.function.ToDoubleFunction;
import org.springframework.stereotype.Component;

@Component
public class LocalRelevanceComparator {

    public Comparator<Place> comparator(
            ToDoubleFunction<Place> distanceKm, ToDoubleFunction<Place> hotspot) {
        return (left, right) -> compare(left, right, distanceKm, hotspot);
    }

    public int compare(
            Place left,
            Place right,
            ToDoubleFunction<Place> distanceKm,
            ToDoubleFunction<Place> hotspot) {
        int byGroup = Integer.compare(group(left), group(right));
        if (byGroup != 0) {
            return byGroup;
        }
        if (group(left) == 2) {
            int byHotspot =
                    Double.compare(hotspot.applyAsDouble(right), hotspot.applyAsDouble(left));
            if (byHotspot != 0) {
                return byHotspot;
            }
            return Double.compare(distanceKm.applyAsDouble(left), distanceKm.applyAsDouble(right));
        }
        int byScore = compareScore(left.getLocalScore(), right.getLocalScore());
        if (byScore != 0) {
            return byScore;
        }
        if (unscored(left) && unscored(right)) {
            int byTripadvisor =
                    compareTripadvisor(left.getTripadvisorScore(), right.getTripadvisorScore());
            if (byTripadvisor != 0) {
                return byTripadvisor;
            }
        }
        return Double.compare(distanceKm.applyAsDouble(left), distanceKm.applyAsDouble(right));
    }

    private static boolean unscored(Place place) {
        return place.getLocalScore() == null || place.isLastResort();
    }

    private static int compareTripadvisor(Double left, Double right) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            return 1;
        }
        if (right == null) {
            return -1;
        }
        return Double.compare(right, left);
    }

    private static int group(Place place) {
        if (place.isInObservation()) {
            return 2;
        }
        if (place.isLocal()) {
            return 0;
        }
        return 1;
    }

    private static int compareScore(BigDecimal left, BigDecimal right) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            return 1;
        }
        if (right == null) {
            return -1;
        }
        return right.compareTo(left);
    }
}
