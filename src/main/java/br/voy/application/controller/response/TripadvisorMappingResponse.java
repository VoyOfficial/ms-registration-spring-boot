package br.voy.application.controller.response;

import br.voy.domain.entity.TripadvisorMapping;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
@Schema(
        name = "TripadvisorMappingResponse",
        description = "Stored Tripadvisor Location ID for a place")
public class TripadvisorMappingResponse {

    @Schema(description = "Place id", example = "12")
    private final Long placeId;

    @Schema(description = "Tripadvisor Location ID", example = "d123456")
    private final String tripadvisorLocationId;

    @Schema(description = "Who last wrote the mapping", example = "CURATOR")
    private final String origin;

    public static TripadvisorMappingResponse fromDomain(TripadvisorMapping mapping) {
        return TripadvisorMappingResponse.builder()
                .placeId(mapping.getPlaceId())
                .tripadvisorLocationId(mapping.getTripadvisorLocationId())
                .origin(mapping.getOrigin())
                .build();
    }
}
