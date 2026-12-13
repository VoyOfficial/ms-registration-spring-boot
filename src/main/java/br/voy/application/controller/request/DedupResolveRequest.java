package br.voy.application.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(name = "DedupResolveRequest", description = "Manual decision for a dedup pair")
public class DedupResolveRequest {

    @NotBlank
    @Schema(description = "MERGE or KEEP_SEPARATE", example = "MERGE")
    private String decision;
}
