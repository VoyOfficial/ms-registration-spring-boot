package br.voy.application.controller.request;

import br.voy.domain.entity.Place;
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

    @Schema(description = "Open-data category", example = "cafe")
    private String category;

    @Size(max = 32)
    @Schema(description = "Curator verdict", example = "LOCAL")
    private String verdict;

    @Size(max = 500)
    @Schema(description = "Why the place is local", example = "Family run for forty years")
    private String note;

    @Schema(description = "Existing source link, source:externalId", example = "OSM:node/1")
    private String externalId;

    public Place toDomain() {
        return Place.builder()
                .name(name)
                .latitude(latitude)
                .longitude(longitude)
                .category(category)
                .build();
    }
}
