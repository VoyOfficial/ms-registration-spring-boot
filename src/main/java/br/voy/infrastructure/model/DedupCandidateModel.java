package br.voy.infrastructure.model;

import br.voy.domain.entity.DedupCandidate;
import br.voy.domain.entity.DedupState;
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
        name = "place_dedup_candidate",
        schema = "registration",
        uniqueConstraints = @UniqueConstraint(columnNames = {"place_low_id", "place_high_id"}))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DedupCandidateModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "place_a_id")
    private Long placeAId;

    @Column(name = "place_b_id")
    private Long placeBId;

    @Column(name = "place_low_id")
    private Long placeLowId;

    @Column(name = "place_high_id")
    private Long placeHighId;

    private double score;

    @Enumerated(EnumType.STRING)
    private DedupState state;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "resolved_by")
    private Long resolvedBy;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    public static DedupCandidateModel fromDomain(DedupCandidate candidate) {
        return DedupCandidateModel.builder()
                .id(candidate.getId())
                .placeAId(candidate.getPlaceAId())
                .placeBId(candidate.getPlaceBId())
                .placeLowId(candidate.getPlaceLowId())
                .placeHighId(candidate.getPlaceHighId())
                .score(candidate.getScore())
                .state(candidate.getState())
                .createdAt(candidate.getCreatedAt())
                .resolvedBy(candidate.getResolvedBy())
                .resolvedAt(candidate.getResolvedAt())
                .build();
    }

    public DedupCandidate toDomain() {
        return DedupCandidate.builder()
                .id(id)
                .placeAId(placeAId)
                .placeBId(placeBId)
                .placeLowId(placeLowId)
                .placeHighId(placeHighId)
                .score(score)
                .state(state)
                .createdAt(createdAt)
                .resolvedBy(resolvedBy)
                .resolvedAt(resolvedAt)
                .build();
    }
}
