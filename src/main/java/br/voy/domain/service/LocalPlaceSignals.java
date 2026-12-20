package br.voy.domain.service;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.TouristHotspot;
import br.voy.domain.utils.GeoCalculator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class LocalPlaceSignals {

    private final LocalScoreCalculator localScoreCalculator;

    @Autowired
    public LocalPlaceSignals(LocalScoreCalculator localScoreCalculator) {
        this.localScoreCalculator = localScoreCalculator;
    }

    public LocalScoreCalculator.Signals signals(Place place, List<TouristHotspot> hotspots) {
        return LocalScoreCalculator.Signals.of(
                place.isLocal() ? "1" : "0",
                hotspotSignal(place, hotspots),
                hiddenSignal(place),
                valueSignal(place));
    }

    public boolean inObservation(Place place, List<TouristHotspot> hotspots) {
        if (place == null || place.isLocal() || hotspots == null || hotspots.isEmpty()) {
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
        return BigDecimal.valueOf(signal).setScale(3, RoundingMode.HALF_UP).toPlainString();
    }

    private static String hiddenSignal(Place place) {
        if (place == null || place.isChain()) {
            return "0";
        }
        return place.getCategory() == null || place.getCategory().isBlank() ? "0" : "1";
    }

    private static String valueSignal(Place place) {
        if (place == null || place.getCategory() == null || place.getCategory().isBlank()) {
            return "0";
        }
        return place.isChain() ? "0" : "1";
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
