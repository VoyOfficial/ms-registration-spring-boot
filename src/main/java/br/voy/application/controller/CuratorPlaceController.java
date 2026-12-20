package br.voy.application.controller;

import static org.springframework.http.HttpStatus.CREATED;

import br.voy.application.controller.request.CuratorPlaceRequest;
import br.voy.application.controller.response.PlaceResponse;
import br.voy.domain.exception.StandardError;
import br.voy.domain.usecase.CuratePlaceUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import javax.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Curator", description = "Curator proof that a place is local")
@RestController
@RequestMapping("/v1/curators/places")
public class CuratorPlaceController {

    @Autowired private CuratePlaceUseCase curatePlaceUseCase;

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
            responseCode = "422",
            description = "Invalid curator payload",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ResponseStatus(CREATED)
    @PostMapping
    public ResponseEntity<PlaceResponse> curate(
            @Parameter(description = "Place and local verdict", required = true) @RequestBody @Valid
                    CuratorPlaceRequest request) {
        var place =
                curatePlaceUseCase.curate(
                        request.getName(),
                        request.getLatitude(),
                        request.getLongitude(),
                        request.getVerdict(),
                        request.getNote());
        return ResponseEntity.status(CREATED).body(PlaceResponse.fromDomain(place));
    }
}
