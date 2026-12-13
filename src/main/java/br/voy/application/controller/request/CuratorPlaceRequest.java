package br.voy.application.controller.request;

import br.voy.domain.entity.Place;
import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(name = "CuratorPlaceRequest", description = "Curator verdict that proves a place is local")
public class CuratorPlaceRequest extends AbstractRequest<Place> {

    @NotBlank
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

    @NotBlank
    @Schema(description = "Curator verdict", example = "LOCAL")
    private String verdict;

    @Schema(description = "Why the place is local", example = "Family run for forty years")
    private String note;

    @Schema(description = "Existing source link, source:externalId", example = "OSM:node/1")
    private String externalId;

    @Override
    public Place toDomain() {
        return Place.builder()
                .name(name)
                .latitude(latitude)
                .longitude(longitude)
                .category(category)
                .build();
    }
}
