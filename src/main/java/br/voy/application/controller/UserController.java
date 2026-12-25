package br.voy.application.controller;

import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.OK;

import br.voy.application.controller.request.UserRequest;
import br.voy.application.controller.response.UserResponse;
import br.voy.domain.exception.StandardError;
import br.voy.domain.usecase.GetUserUseCase;
import br.voy.domain.usecase.UserRegistryUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

@Tag(name = "User", description = "Endpoint with all operations of User")
@RestController
@RequestMapping("/v1/users")
public class UserController {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Autowired private UserRegistryUseCase userRegistryService;

    @Autowired private GetUserUseCase getUserService;

    @Autowired private ClientIpResolver clientIpResolver;

    @Operation(summary = "Register a new User")
    @ApiResponse(
            responseCode = "201",
            description = "User Created",
            content = @Content,
            headers =
                    @Header(name = "Location", description = "Url to access the created resource"))
    @ApiResponse(
            responseCode = "409",
            description = "error.auth.email.already.exists",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "422",
            description =
                    "Invalid signup payload, including a password that fails the strong password policy",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "429",
            description = "error.auth.signup.too.many.attempts",
            headers =
                    @Header(
                            name = "Retry-After",
                            description = "Seconds until the next signup attempt is accepted"),
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "500",
            description = "Internal Server Error",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ResponseStatus(CREATED)
    @PostMapping
    public ResponseEntity<Void> registry(
            @Parameter(description = "Payload used to create a user", required = true)
                    @RequestBody
                    @Valid
                    UserRequest request,
            UriComponentsBuilder uriBuilder,
            HttpServletRequest httpRequest) {

        logger.info("USER CONTROLLER - REGISTRY");

        var userId =
                userRegistryService.registry(
                        request.toDomain(), clientIpResolver.resolve(httpRequest));

        var uri = uriBuilder.path("/v1/users/{userId}").buildAndExpand(userId).toUri();

        logger.info("USER CONTROLLER - REGISTERED USER - User: {}", userId);

        return ResponseEntity.created(uri).build();
    }

    @Operation(summary = "Get an User by ID")
    @ApiResponse(
            responseCode = "200",
            description = "User Found",
            content = @Content(schema = @Schema(implementation = UserResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "Bad Request",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "404",
            description = "User not found",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "500",
            description = "Internal Server Error",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ResponseStatus(OK)
    @GetMapping("/{userId}")
    public ResponseEntity<UserResponse> getUserById(
            @Parameter(description = "Numeric user identifier", required = true)
                    @Schema(example = "1", type = "Long")
                    @PathVariable
                    Long userId) {

        logger.info("USER CONTROLLER - GET USER BY ID - UserID: {}", userId);

        var userDomain = getUserService.getUserById(userId);

        logger.info("USER CONTROLLER - USER FOUND - UserId: {}", userId);

        var response = new UserResponse(userDomain);

        return ResponseEntity.ok(response);
    }
}
