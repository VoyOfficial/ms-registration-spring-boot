package br.voy.infrastructure.model;

import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceSourceLink;
import java.time.LocalDateTime;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(
        name = "place_source_link",
        schema = "registration",
        uniqueConstraints = @UniqueConstraint(columnNames = {"source", "external_id"}))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlaceSourceLinkModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "place_id")
    private Long placeId;

    @Enumerated(EnumType.STRING)
    private PlaceSource source;

    @Column(name = "external_id")
    private String externalId;

    private Double confidence;
    private LocalDateTime linkedAt;

    public static PlaceSourceLinkModel fromDomain(PlaceSourceLink link) {
        return PlaceSourceLinkModel.builder()
                .id(link.getId())
                .placeId(link.getPlaceId())
                .source(link.getSource())
                .externalId(link.getExternalId())
                .confidence(link.getConfidence())
                .linkedAt(link.getLinkedAt())
                .build();
    }

    public PlaceSourceLink toDomain() {
        return PlaceSourceLink.builder()
                .id(id)
                .placeId(placeId)
                .source(source)
                .externalId(externalId)
                .confidence(confidence)
                .linkedAt(linkedAt)
                .build();
    }
}
