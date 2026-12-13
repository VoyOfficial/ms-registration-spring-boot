package br.voy.infrastructure.model;

import br.voy.domain.entity.PeakPeriod;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "destination_peak_period", schema = "registration")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DestinationPeakPeriodModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long destinationId;
    private String name;
    private int startMonth;
    private int startDay;
    private int endMonth;
    private int endDay;

    public PeakPeriod toDomain() {
        return PeakPeriod.builder()
                .name(name)
                .startMonth(startMonth)
                .startDay(startDay)
                .endMonth(endMonth)
                .endDay(endDay)
                .build();
    }
}
