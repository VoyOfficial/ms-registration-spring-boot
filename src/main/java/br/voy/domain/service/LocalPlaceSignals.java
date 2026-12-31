package br.voy.domain.service;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.TouristHotspot;
import br.voy.domain.utils.GeoCalculator;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class LocalPlaceSignals {

    private final LocalScoreCalculator localScoreCalculator;
    private final ChainPlaceDetector chainPlaceDetector;
    private final VisitPlacePolicy visitPlacePolicy;
    private final OwnBaseProvenance ownBaseProvenance;

    public LocalPlaceSignals(LocalScoreCalculator localScoreCalculator) {
        this(
                localScoreCalculator,
                new ChainPlaceDetector(),
                new VisitPlacePolicy(),
                new OwnBaseProvenance());
    }

    @Autowired
    public LocalPlaceSignals(
            LocalScoreCalculator localScoreCalculator,
            ChainPlaceDetector chainPlaceDetector,
            VisitPlacePolicy visitPlacePolicy,
            OwnBaseProvenance ownBaseProvenance) {
        this.localScoreCalculator = localScoreCalculator;
        this.chainPlaceDetector = chainPlaceDetector;
        this.visitPlacePolicy = visitPlacePolicy;
        this.ownBaseProvenance = ownBaseProvenance;
    }

    public LocalScoreCalculator.Signals signals(Place place, List<TouristHotspot> hotspots) {
        return signals(place, hotspots, ownBaseProvenance.ownBase(place, List.of()));
    }

    public LocalScoreCalculator.Signals signals(
            Place place, List<TouristHotspot> hotspots, boolean ownBase) {
        boolean persistable = ownBase || (place != null && place.isLocal());
        return LocalScoreCalculator.Signals.of(
                place != null && place.isLocal() ? "1" : "0",
                persistable ? hotspotSignal(place, hotspots) : "0",
                hiddenSignal(place, persistable),
                valueSignal(place, persistable));
    }

    public boolean inObservation(Place place, List<TouristHotspot> hotspots) {
        if (place == null || place.isLocal()) {
            return false;
        }
        if (visitPlacePolicy.isAttraction(place)) {
            return true;
        }
        if (hotspots == null || hotspots.isEmpty()) {
            return false;
        }
        for (TouristHotspot hotspot : hotspots) {
            double meters = distanceMeters(place, hotspot);
            if (meters <= hotspot.getRadiusMeters()) {
                return true;
            }
        }
        return false;
    }

    public boolean chain(Place place) {
        if (place == null) {
            return false;
        }
        return place.isChain() || chainPlaceDetector.isChain(place.getName());
    }

    public String hotspotSignal(Place place, List<TouristHotspot> hotspots) {
        if (place == null || hotspots == null || hotspots.isEmpty()) {
            return "0";
        }
        double nearestMeters = Double.POSITIVE_INFINITY;
        for (TouristHotspot hotspot : hotspots) {
            double meters = distanceMeters(place, hotspot);
            if (meters < nearestMeters) {
                nearestMeters = meters;
            }
        }
        if (nearestMeters == Double.POSITIVE_INFINITY) {
            return "0";
        }
        double signal = localScoreCalculator.hotspotSignal(nearestMeters);
        if (signal < 0d) {
            signal = 0d;
        }
        if (signal > 1d) {
            signal = 1d;
        }
        return BigDecimal.valueOf(signal).toPlainString();
    }

    private String hiddenSignal(Place place, boolean persistable) {
        if (!persistable || place == null || chain(place)) {
            return "0";
        }
        return place.getCategory() == null || place.getCategory().isBlank() ? "0" : "1";
    }

    private String valueSignal(Place place, boolean persistable) {
        if (!persistable
                || place == null
                || place.getCategory() == null
                || place.getCategory().isBlank()) {
            return "0";
        }
        return chain(place) ? "0" : "1";
    }

    private static double distanceMeters(Place place, TouristHotspot hotspot) {
        return GeoCalculator.haversineKm(
                        place.getLatitude(),
                        place.getLongitude(),
                        hotspot.getLatitude(),
                        hotspot.getLongitude(),
                        6371d)
                * 1000d;
    }
}
