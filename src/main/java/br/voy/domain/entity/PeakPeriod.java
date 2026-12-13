package br.voy.domain.entity;

import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
@AllArgsConstructor
public class PeakPeriod {

    private final String name;
    private final int startMonth;
    private final int startDay;
    private final int endMonth;
    private final int endDay;

    public boolean includes(LocalDate date) {
        int value = date.getMonthValue() * 100 + date.getDayOfMonth();
        int start = startMonth * 100 + startDay;
        int end = endMonth * 100 + endDay;
        if (start <= end) {
            return value >= start && value <= end;
        }
        return value >= start || value <= end;
    }
}
