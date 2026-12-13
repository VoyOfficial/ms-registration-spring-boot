package br.voy.infrastructure.model;

import br.voy.domain.entity.PlaceCuration;
import java.time.LocalDateTime;
import javax.persistence.Column;
import javax.persistence.Entity;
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
        name = "place_curation",
        schema = "registration",
        uniqueConstraints = @UniqueConstraint(columnNames = {"place_id", "curator_id"}))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlaceCurationModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "place_id")
    private Long placeId;

    @Column(name = "curator_id")
    private Long curatorId;

    private String verdict;
    private String note;
    private LocalDateTime createdAt;

    public static PlaceCurationModel fromDomain(PlaceCuration curation) {
        return PlaceCurationModel.builder()
                .id(curation.getId())
                .placeId(curation.getPlaceId())
                .curatorId(curation.getCuratorId())
                .verdict(curation.getVerdict())
                .note(curation.getNote())
                .createdAt(curation.getCreatedAt())
                .build();
    }

    public PlaceCuration toDomain() {
        return PlaceCuration.builder()
                .id(id)
                .placeId(placeId)
                .curatorId(curatorId)
                .verdict(verdict)
                .note(note)
                .createdAt(createdAt)
                .build();
    }
}
