package br.voy.infrastructure.model;

import br.voy.domain.entity.Destination;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import javax.persistence.Column;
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
@Table(name = "destination", schema = "registration")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DestinationModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String slug;
    private String name;
    private Double centroidLatitude;
    private Double centroidLongitude;

    @Column(name = "polygon_geojson", columnDefinition = "TEXT")
    private String polygonGeoJson;

    private Double bufferKm;
    private Double defaultRadiusKm;
    private LocalDateTime coverageVerifiedAt;

    @Column(length = 500)
    private String coverageRates;

    private LocalDateTime createdAt;

    public Destination toDomain(
            Integer dailyGoogleCalls,
            BigDecimal peakMultiplier,
            java.util.List<br.voy.domain.entity.PeakPeriod> peaks) {
        return Destination.builder()
                .id(id)
                .slug(slug)
                .name(name)
                .centroidLatitude(centroidLatitude)
                .centroidLongitude(centroidLongitude)
                .polygonGeoJson(polygonGeoJson)
                .bufferKm(bufferKm)
                .defaultRadiusKm(defaultRadiusKm)
                .coverageVerifiedAt(coverageVerifiedAt)
                .coverageRates(coverageRates)
                .dailyGoogleCalls(dailyGoogleCalls)
                .peakMultiplier(peakMultiplier)
                .peakPeriods(peaks)
                .build();
    }
}
