package br.voy.application.controller.response;

import br.voy.domain.entity.DedupCandidate;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "DedupResolveResponse", description = "Result of a manual dedup decision")
public class DedupResolveResponse {

    @Schema(description = "Dedup candidate id", example = "4")
    private Long candidateId;

    @Schema(description = "Resolution state", example = "MERGED")
    private String state;

    @Schema(description = "Surviving place id when merged", example = "10")
    private Long survivingPlaceId;

    public static DedupResolveResponse fromDomain(DedupCandidate candidate) {
        Long surviving =
                candidate.getPlaceLowId() == null
                        ? candidate.getPlaceAId()
                        : candidate.getPlaceLowId();
        return new DedupResolveResponse(
                candidate.getId(),
                candidate.getState() == null ? null : candidate.getState().name(),
                surviving);
    }
}
