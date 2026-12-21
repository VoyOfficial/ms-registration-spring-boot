package br.voy.application.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Schema(
        name = "TripadvisorMappingRequest",
        description = "Curator correction of a Tripadvisor Location ID")
public class TripadvisorMappingRequest {

    @NotBlank
    @Size(max = 64)
    @Schema(description = "Tripadvisor Location ID", example = "d123456")
    private String tripadvisorLocationId;
}
