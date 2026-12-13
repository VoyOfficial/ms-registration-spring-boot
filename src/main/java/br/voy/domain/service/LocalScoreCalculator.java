package br.voy.domain.service;

import br.voy.domain.entity.Place;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class LocalScoreCalculator {

    private final BigDecimal curatorWeight;
    private final BigDecimal localShareWeight;
    private final BigDecimal hotspotWeight;
    private final BigDecimal savesWeight;
    private final BigDecimal hiddenWeight;
    private final BigDecimal valueWeight;
    private final BigDecimal activeWeight;
    private final double hotspotD0Meters;

    public LocalScoreCalculator() {
        this("0.30", "0.25", "0.15", "0.10", "0.10", "0.10", "0.65", "800");
    }

    @Autowired
    public LocalScoreCalculator(
            @Value("${voy.places.local-score.curator-weight:0.30}") String curatorWeight,
            @Value("${voy.places.local-score.local-share-weight:0.25}") String localShareWeight,
            @Value("${voy.places.local-score.hotspot-weight:0.15}") String hotspotWeight,
            @Value("${voy.places.local-score.saves-weight:0.10}") String savesWeight,
            @Value("${voy.places.local-score.hidden-weight:0.10}") String hiddenWeight,
            @Value("${voy.places.local-score.value-weight:0.10}") String valueWeight,
            @Value("${voy.places.local-score.active-weight:0.65}") String activeWeight,
            @Value("${voy.places.local-score.hotspot-d0-meters:800}") String hotspotD0Meters) {
        this.curatorWeight = new BigDecimal(curatorWeight);
        this.localShareWeight = new BigDecimal(localShareWeight);
        this.hotspotWeight = new BigDecimal(hotspotWeight);
        this.savesWeight = new BigDecimal(savesWeight);
        this.hiddenWeight = new BigDecimal(hiddenWeight);
        this.valueWeight = new BigDecimal(valueWeight);
        this.activeWeight = new BigDecimal(activeWeight);
        this.hotspotD0Meters = Double.parseDouble(hotspotD0Meters);
    }

    public double hotspotSignal(double distanceMeters) {
        return hotspotSignal(distanceMeters, hotspotD0Meters);
    }

    public double hotspotSignal(double distanceMeters, double d0Meters) {
        return 1d - Math.exp(-distanceMeters / d0Meters);
    }

    public LocalScoreResult calculate(Signals signals) {
        BigDecimal localShare = BigDecimal.ZERO;
        BigDecimal saves = BigDecimal.ZERO;
        BigDecimal raw =
                curatorWeight
                        .multiply(signals.curator)
                        .add(localShareWeight.multiply(localShare))
                        .add(hotspotWeight.multiply(signals.hotspot))
                        .add(savesWeight.multiply(saves))
                        .add(hiddenWeight.multiply(signals.hidden))
                        .add(valueWeight.multiply(signals.value))
                        .setScale(2, RoundingMode.HALF_UP);
        boolean persistable =
                signals.curator.signum() > 0
                        || signals.hotspot.signum() > 0
                        || signals.hidden.signum() > 0
                        || signals.value.signum() > 0;
        BigDecimal normalized = null;
        if (persistable) {
            normalized = raw.divide(activeWeight, 3, RoundingMode.HALF_UP).min(BigDecimal.ONE);
        }
        String json =
                String.format(
                        Locale.US,
                        "{\"curator\":%s,\"localShare\":%s,\"hotspot\":%s,\"saves\":%s,\"hidden\":%s,\"value\":%s}",
                        signals.curator.toPlainString(),
                        localShare.toPlainString(),
                        signals.hotspot.toPlainString(),
                        saves.toPlainString(),
                        signals.hidden.toPlainString(),
                        signals.value.toPlainString());
        return new LocalScoreResult(raw, normalized, json);
    }

    /** Ignores Google rating, volume, price and photos. Empty signals stay unscored. */
    public LocalScoreResult recompute(Place place, Signals signals) {
        return calculate(signals);
    }

    public static final class Signals {
        private final BigDecimal curator;
        private final BigDecimal hotspot;
        private final BigDecimal hidden;
        private final BigDecimal value;

        public Signals(
                BigDecimal curator, BigDecimal hotspot, BigDecimal hidden, BigDecimal value) {
            this.curator = curator;
            this.hotspot = hotspot;
            this.hidden = hidden;
            this.value = value;
        }

        public static Signals of(String curator, String hotspot, String hidden, String value) {
            return new Signals(
                    new BigDecimal(curator),
                    new BigDecimal(hotspot),
                    new BigDecimal(hidden),
                    new BigDecimal(value));
        }
    }

    public static final class LocalScoreResult {
        private final BigDecimal raw;
        private final BigDecimal normalized;
        private final String signalsJson;

        public LocalScoreResult(BigDecimal raw, BigDecimal normalized, String signalsJson) {
            this.raw = raw;
            this.normalized = normalized;
            this.signalsJson = signalsJson;
        }

        public BigDecimal getRaw() {
            return raw;
        }

        public BigDecimal getNormalized() {
            return normalized;
        }

        public String getSignalsJson() {
            return signalsJson;
        }

        public boolean isPresent() {
            return normalized != null;
        }
    }
}
