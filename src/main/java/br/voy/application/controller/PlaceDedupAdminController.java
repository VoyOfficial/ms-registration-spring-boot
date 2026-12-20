package br.voy.application.controller;

import static org.springframework.http.HttpStatus.OK;

import br.voy.application.controller.request.DedupResolveRequest;
import br.voy.application.controller.response.DedupResolveResponse;
import br.voy.domain.entity.RoleName;
import br.voy.domain.exception.ForbiddenException;
import br.voy.domain.exception.StandardError;
import br.voy.domain.exception.UnauthenticatedException;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.repository.RoleRepository;
import br.voy.domain.usecase.PlaceDedupResolveUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import javax.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Place dedup", description = "Manual review of duplicate place pairs")
@RestController
@RequestMapping("/v1/admin/places/dedup")
public class PlaceDedupAdminController {

    @Autowired private PlaceDedupResolveUseCase placeDedupResolveUseCase;
    @Autowired private CurrentUserPort currentUserPort;
    @Autowired private RoleRepository roleRepository;

    @Operation(
            summary = "Resolve a pending duplicate pair",
            security = {
                @SecurityRequirement(name = "bearerApiAccessToken"),
                @SecurityRequirement(name = "userJwt")
            })
    @ApiResponse(
            responseCode = "200",
            description = "Pair resolved",
            content = @Content(schema = @Schema(implementation = DedupResolveResponse.class)))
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
            description = "dedup.candidate.not.found",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "409",
            description = "dedup.already.resolved",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "422",
            description = "Invalid decision",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ResponseStatus(OK)
    @PostMapping("/{id}/resolve")
    public DedupResolveResponse resolve(
            @Parameter(description = "Dedup candidate id", required = true) @PathVariable Long id,
            @Parameter(description = "MERGE or KEEP_SEPARATE") @RequestBody @Valid
                    DedupResolveRequest request) {
        Long userId = currentUserPort.getCurrentUserId();
        if (userId == null) {
            throw new UnauthenticatedException();
        }
        if (!roleRepository.hasRole(userId, RoleName.ADMIN)) {
            throw new ForbiddenException();
        }
        var resolved = placeDedupResolveUseCase.resolve(id, request.getDecision(), userId);
        return DedupResolveResponse.fromDomain(resolved);
    }
}
