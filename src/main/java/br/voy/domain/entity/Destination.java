package br.voy.domain.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder(toBuilder = true)
@AllArgsConstructor
public class Destination {

    private final Long id;
    private final String slug;
    private final String name;
    private final Double centroidLatitude;
    private final Double centroidLongitude;
    private final String polygonGeoJson;
    private final Double bufferKm;
    private final Double defaultRadiusKm;
    private final LocalDateTime coverageVerifiedAt;
    private final String coverageRates;
    private final Integer dailyGoogleCalls;
    private final BigDecimal peakMultiplier;
    private final List<PeakPeriod> peakPeriods;

    public boolean hasQuota() {
        return dailyGoogleCalls != null && dailyGoogleCalls > 0;
    }

    public boolean coverageVerified() {
        return coverageVerifiedAt != null;
    }

    public boolean peakOn(LocalDate date) {
        if (peakPeriods == null || date == null) {
            return false;
        }
        for (PeakPeriod period : peakPeriods) {
            if (period.includes(date)) {
                return true;
            }
        }
        return false;
    }
}
