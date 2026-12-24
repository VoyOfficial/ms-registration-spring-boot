package br.voy.infrastructure.model;

import br.voy.domain.entity.TouristHotspot;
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
@Table(name = "tourist_hotspot", schema = "registration")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TouristHotspotModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "destination_id")
    private Long destinationId;

    private String name;
    private double latitude;
    private double longitude;

    @Column(name = "radius_meters")
    private int radiusMeters;

    private double weight;

    private String source;

    public static TouristHotspotModel fromDomain(TouristHotspot hotspot) {
        return TouristHotspotModel.builder()
                .id(hotspot.getId())
                .destinationId(hotspot.getDestinationId())
                .name(hotspot.getName())
                .latitude(hotspot.getLatitude())
                .longitude(hotspot.getLongitude())
                .radiusMeters(hotspot.getRadiusMeters())
                .weight(hotspot.getWeight())
                .source(hotspot.getSource() == null ? "MANUAL" : hotspot.getSource())
                .build();
    }

    public TouristHotspot toDomain() {
        return TouristHotspot.builder()
                .id(id)
                .destinationId(destinationId)
                .name(name)
                .latitude(latitude)
                .longitude(longitude)
                .radiusMeters(radiusMeters)
                .weight(weight)
                .source(source)
                .build();
    }
}
