package br.voy.application.controller;

import static org.springframework.http.HttpStatus.OK;

import br.voy.application.controller.request.LoginRequest;
import br.voy.application.controller.response.LoginResponse;
import br.voy.domain.exception.StandardError;
import br.voy.domain.usecase.LoginUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Auth", description = "Email and password login")
@RestController
@RequestMapping("/v1/auth")
public class AuthController {

    @Autowired private LoginUseCase loginUseCase;

    @Autowired private ClientIpResolver clientIpResolver;

    @Operation(summary = "Login with email and password")
    @ApiResponse(
            responseCode = "200",
            description =
                    "JWT in body field token. Response has no X-User-Token header. Later calls send the token in request header X-User-Token.",
            content = @Content(schema = @Schema(implementation = LoginResponse.class)))
    @ApiResponse(
            responseCode = "401",
            description = "error.auth.invalid.credentials",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "422",
            description = "Invalid login payload",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "429",
            description = "error.auth.too.many.attempts",
            headers =
                    @Header(
                            name = "Retry-After",
                            description = "Seconds until the next login attempt is accepted"),
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ResponseStatus(OK)
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @Parameter(description = "Email and password", required = true) @RequestBody @Valid
                    LoginRequest request,
            HttpServletRequest httpRequest) {
        String token =
                loginUseCase.login(
                        request.getEmail(),
                        request.getPassword(),
                        clientIpResolver.resolve(httpRequest));
        return ResponseEntity.ok(new LoginResponse(token));
    }
}
