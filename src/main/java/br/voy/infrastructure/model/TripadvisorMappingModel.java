package br.voy.infrastructure.model;

import br.voy.domain.entity.TripadvisorMapping;
import java.time.LocalDateTime;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "place_tripadvisor_mapping", schema = "registration")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TripadvisorMappingModel {

    @Id
    @Column(name = "place_id")
    private Long placeId;

    @Column(name = "tripadvisor_location_id")
    private String tripadvisorLocationId;

    private String origin;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public static TripadvisorMappingModel fromDomain(TripadvisorMapping mapping) {
        return TripadvisorMappingModel.builder()
                .placeId(mapping.getPlaceId())
                .tripadvisorLocationId(mapping.getTripadvisorLocationId())
                .origin(mapping.getOrigin())
                .updatedAt(mapping.getUpdatedAt())
                .build();
    }

    public TripadvisorMapping toDomain() {
        return TripadvisorMapping.builder()
                .placeId(placeId)
                .tripadvisorLocationId(tripadvisorLocationId)
                .origin(origin)
                .updatedAt(updatedAt)
                .build();
    }
}
