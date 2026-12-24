package br.voy.application.controller;

import static org.springframework.http.HttpStatus.CREATED;

import br.voy.application.controller.request.CreateCuratorRequest;
import br.voy.application.controller.response.CreatedUserResponse;
import br.voy.domain.exception.StandardError;
import br.voy.domain.usecase.CreateCuratorUseCase;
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

@Tag(name = "Admin", description = "Admin registration of curators")
@RestController
@RequestMapping("/v1/admin/curators")
public class AdminCuratorController {

    @Autowired private CreateCuratorUseCase createCuratorUseCase;

    @Operation(
            summary = "Create a curator",
            security = {
                @SecurityRequirement(name = "bearerApiAccessToken"),
                @SecurityRequirement(name = "userJwt")
            })
    @ApiResponse(
            responseCode = "201",
            description = "Curator created",
            content = @Content(schema = @Schema(implementation = CreatedUserResponse.class)))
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
            description = "error.auth.email.already.exists",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "422",
            description =
                    "Invalid curator payload, including a password that fails the strong password policy",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ResponseStatus(CREATED)
    @PostMapping
    public ResponseEntity<CreatedUserResponse> create(
            @Parameter(description = "Curator name, email and password", required = true)
                    @RequestBody
                    @Valid
                    CreateCuratorRequest request) {
        Long id =
                createCuratorUseCase.create(
                        request.getName(), request.getEmail(), request.getPassword());
        return ResponseEntity.status(CREATED).body(new CreatedUserResponse(id));
    }
}
