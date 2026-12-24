package br.voy.domain.service;

import br.voy.domain.entity.Destination;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import org.springframework.stereotype.Component;

@Component
public class DestinationQuotaCalculator {

    public static final int ABSOLUTE_PEAK_CAP = 450;

    public int effectiveDailyLimit(Destination destination, LocalDate day) {
        if (destination == null || !destination.hasQuota()) {
            return 0;
        }
        return effectiveDailyLimit(
                destination.getDailyGoogleCalls(),
                destination.getPeakMultiplier(),
                destination.peakOn(day));
    }

    public int effectiveDailyLimit(int dailyCalls, BigDecimal peakMultiplier, boolean peak) {
        if (!peak) {
            return dailyCalls;
        }
        BigDecimal multiplier = peakMultiplier == null ? BigDecimal.ONE : peakMultiplier;
        BigDecimal capped = multiplier.min(new BigDecimal("3.0"));
        int scaled =
                capped.multiply(BigDecimal.valueOf(dailyCalls))
                        .setScale(0, RoundingMode.FLOOR)
                        .intValue();
        return Math.min(scaled, ABSOLUTE_PEAK_CAP);
    }
}
