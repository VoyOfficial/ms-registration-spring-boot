package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.PeakPeriod;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DestinationQuotaCalculatorTest {

    private final DestinationQuotaCalculator calculator = new DestinationQuotaCalculator();

    @Test
    @DisplayName("Launch quota is 150 and peak stays between 375 and 450")
    void gramadoCanelaLaunchQuota() {
        Destination destination =
                Destination.builder()
                        .dailyGoogleCalls(150)
                        .peakMultiplier(new BigDecimal("2.5"))
                        .peakPeriods(
                                List.of(
                                        PeakPeriod.builder()
                                                .name("natal-luz")
                                                .startMonth(12)
                                                .startDay(1)
                                                .endMonth(12)
                                                .endDay(31)
                                                .build()))
                        .build();

        assertEquals(150, calculator.effectiveDailyLimit(destination, LocalDate.of(2026, 3, 1)));
        assertEquals(375, calculator.effectiveDailyLimit(destination, LocalDate.of(2026, 12, 15)));
        assertEquals(450, calculator.effectiveDailyLimit(150, new BigDecimal("3.0"), true));
        assertEquals(450, calculator.effectiveDailyLimit(150, new BigDecimal("4.0"), true));
    }
}
