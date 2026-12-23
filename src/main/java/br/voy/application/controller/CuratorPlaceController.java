package br.voy.application.controller;

import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.OK;

import br.voy.application.controller.request.CuratorPlaceRequest;
import br.voy.application.controller.request.TripadvisorMappingRequest;
import br.voy.application.controller.response.PlaceResponse;
import br.voy.application.controller.response.TripadvisorMappingResponse;
import br.voy.domain.exception.StandardError;
import br.voy.domain.usecase.CurationUseCase;
import br.voy.domain.usecase.ListCuratedPlacesUseCase;
import br.voy.domain.usecase.TripadvisorMappingUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.stream.Collectors;
import javax.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Curator", description = "Curator proof that a place is local")
@RestController
@RequestMapping("/v1/curators/places")
public class CuratorPlaceController {

    @Autowired private CurationUseCase curationUseCase;

    @Autowired private ListCuratedPlacesUseCase listCuratedPlacesUseCase;

    @Autowired private TripadvisorMappingUseCase tripadvisorMappingUseCase;

    @Operation(
            summary = "Curator marks a place as local",
            security = {
                @SecurityRequirement(name = "bearerApiAccessToken"),
                @SecurityRequirement(name = "userJwt")
            })
    @ApiResponse(
            responseCode = "201",
            description = "Place curated",
            content = @Content(schema = @Schema(implementation = PlaceResponse.class)))
    @ApiResponse(
            responseCode = "401",
            description = "error.auth.unauthenticated",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "403",
            description = "error.auth.forbidden",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "409",
            description = "curator.place.duplicate or place.persistence.conflict",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "422",
            description = "Invalid curator payload",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ResponseStatus(CREATED)
    @PostMapping
    public ResponseEntity<PlaceResponse> curate(
            @Parameter(description = "Place and local verdict", required = true) @RequestBody @Valid
                    CuratorPlaceRequest request) {
        var place =
                curationUseCase.curate(
                        request.toDomain(),
                        request.getVerdict(),
                        request.getNote(),
                        request.getExternalId());
        return ResponseEntity.status(CREATED).body(PlaceResponse.fromDomain(place));
    }

    @Operation(
            summary = "List places curated by the current curator",
            security = {
                @SecurityRequirement(name = "bearerApiAccessToken"),
                @SecurityRequirement(name = "userJwt")
            })
    @ApiResponse(
            responseCode = "200",
            description = "Curated places",
            content = @Content(schema = @Schema(implementation = PlaceResponse.class)))
    @ApiResponse(
            responseCode = "401",
            description = "error.auth.unauthenticated",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "403",
            description = "error.auth.forbidden",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ResponseStatus(OK)
    @GetMapping
    public List<PlaceResponse> listMine() {
        return listCuratedPlacesUseCase.listMine().stream()
                .map(PlaceResponse::fromDomain)
                .collect(Collectors.toList());
    }

    @Operation(
            summary = "Curator corrects a Tripadvisor Location ID mapping",
            security = {
                @SecurityRequirement(name = "bearerApiAccessToken"),
                @SecurityRequirement(name = "userJwt")
            })
    @ApiResponse(
            responseCode = "200",
            description = "Mapping corrected",
            content = @Content(schema = @Schema(implementation = TripadvisorMappingResponse.class)))
    @ApiResponse(
            responseCode = "401",
            description = "error.auth.unauthenticated",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "403",
            description = "error.auth.forbidden",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "404",
            description = "tripadvisor.mapping.place.not.found",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "422",
            description = "Invalid mapping payload",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ResponseStatus(OK)
    @PutMapping("/{placeId}/tripadvisor-mapping")
    public ResponseEntity<TripadvisorMappingResponse> correctTripadvisorMapping(
            @Parameter(description = "Place id", required = true, example = "12") @PathVariable
                    Long placeId,
            @Parameter(description = "Corrected Tripadvisor Location ID", required = true)
                    @RequestBody
                    @Valid
                    TripadvisorMappingRequest request) {
        var mapping =
                tripadvisorMappingUseCase.correct(placeId, request.getTripadvisorLocationId());
        return ResponseEntity.ok(TripadvisorMappingResponse.fromDomain(mapping));
    }
}
