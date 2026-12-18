package br.voy.application.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Schema(name = "CuratorPlaceRequest", description = "Place marked local by a curator")
public class CuratorPlaceRequest {

    @NotBlank
    @Size(max = 50)
    @Schema(description = "Place name", example = "Cafe do Largo")
    private String name;

    @NotNull
    @Schema(description = "Place latitude", example = "-29.37")
    private Double latitude;

    @NotNull
    @Schema(description = "Place longitude", example = "-50.87")
    private Double longitude;

    @Size(max = 32)
    @Schema(description = "Curator verdict", example = "LOCAL")
    private String verdict;

    @Size(max = 500)
    @Schema(description = "Why the place is local")
    private String note;
}
