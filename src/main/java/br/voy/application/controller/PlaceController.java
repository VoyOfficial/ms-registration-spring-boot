package br.voy.application.controller;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.OK;

import br.voy.application.controller.request.PlaceRequest;
import br.voy.application.controller.request.SearchPlacesRequest;
import br.voy.application.controller.response.DefaultResponse;
import br.voy.application.controller.response.NearbyPlacesResponse;
import br.voy.application.controller.response.PlaceDetailsResponse;
import br.voy.application.controller.response.PlaceResponse;
import br.voy.domain.entity.Coordinates;
import br.voy.domain.exception.RecommendedPlacesNotFoundException;
import br.voy.domain.exception.StandardError;
import br.voy.domain.usecase.DiscoverPlacesUseCase;
import br.voy.domain.usecase.GetNearbyPlacesUseCase;
import br.voy.domain.usecase.GetPlaceDetailsUseCase;
import br.voy.domain.usecase.GetRecommendedPlacesUseCase;
import br.voy.domain.usecase.PlaceRegistryUseCase;
import br.voy.domain.usecase.SearchPlacesUseCase;
import com.google.maps.model.PlaceType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Collections;
import java.util.stream.Collectors;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

@Tag(name = "Place", description = "Endpoint with all operations of Places")
@RestController
@RequestMapping("/v1/places")
public class PlaceController {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Autowired private GetNearbyPlacesUseCase getNearbyPlacesUseCase;

    @Autowired private GetPlaceDetailsUseCase getPlaceDetailsUseCase;

    @Autowired private PlaceRegistryUseCase placeRegistryUseCase;

    @Autowired private GetRecommendedPlacesUseCase placeRecommendationUseCase;

    @Autowired private SearchPlacesUseCase searchPlacesUseCase;

    @Autowired private DiscoverPlacesUseCase discoverPlacesUseCase;

    private final RecommendedPlacesCoordinateValidator recommendedPlacesCoordinateValidator =
            new RecommendedPlacesCoordinateValidator();

    @Operation(
            summary = "Search places by name",
            description =
                    "Hybrid search by place name (DB first + Google Text Search), with optional"
                            + " Portuguese type filters and ordination. Only places within 5 km of"
                            + " the given coordinates are returned. Reuses NearbyPlacesResponse.")
    @ApiResponse(
            responseCode = "200",
            description = "Search page returned",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = NearbyPlacesResponse.class)))
    @ApiResponse(
            responseCode = "204",
            description = "No places matched the search on the first page",
            content = @Content)
    @ApiResponse(
            responseCode = "400",
            description =
                    "Missing required query params place, latitude or longitude, or"
                            + " error.places.pagination.token.invalid",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = DefaultResponse.class)))
    @ApiResponse(
            responseCode = "403",
            description = "error.places.api.request.denied.message",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "422",
            description = "error.places.api.nearby.place.invalid.request.message",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "429",
            description = "error.places.api.over.query.limit.message",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "500",
            description = "Internal Server Error",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = StandardError.class)))
    @ResponseStatus(OK)
    @PostMapping(value = "/search", produces = "application/json")
    public ResponseEntity<NearbyPlacesResponse> searchPlaces(
            @Parameter(description = "Place name fragment to search", required = true)
                    @Schema(example = "Hard Rock", type = "String")
                    @RequestParam
                    String place,
            @Parameter(description = "User's latitude (required)", required = true)
                    @Schema(example = "-29.366054", type = "Double")
                    @RequestParam
                    Double latitude,
            @Parameter(description = "User's longitude (required)", required = true)
                    @Schema(example = "-50.877113", type = "Double")
                    @RequestParam
                    Double longitude,
            @Parameter(description = "Opaque pagination token", required = false)
                    @Schema(example = "MzoxNzMzNjg5MjQ1Njc4OmFCY0RlRmdIaUprTG1Obw:dGVzdGNoZWM")
                    @RequestParam(required = false, defaultValue = "")
                    String nextPageToken,
            @Parameter(description = "Optional types and ordination filters")
                    @RequestBody(required = false)
                    SearchPlacesRequest request) {

        if (place == null || place.isBlank()) {
            throw new ResponseStatusException(
                    BAD_REQUEST, "Required request parameter 'place' is not present");
        }

        logger.info(
                "PLACE CONTROLLER - SEARCH PLACES START - place: {}, lat: {}, lng: {}",
                place,
                latitude,
                longitude);

        var types = request != null ? request.getTypes() : null;
        var ordination = request != null ? request.getOrdination() : null;

        var searchResult =
                searchPlacesUseCase.searchPlaces(
                        place,
                        new Coordinates(latitude, longitude),
                        types,
                        ordination,
                        nextPageToken);

        if (searchResult.getPlaces().isEmpty()) {
            if (nextPageToken != null && !nextPageToken.isBlank()) {
                return ResponseEntity.ok(new NearbyPlacesResponse(Collections.emptyList(), null));
            }
            return ResponseEntity.noContent().build();
        }

        var placeResponses =
                searchResult.getPlaces().stream()
                        .map(PlaceResponse::fromDomain)
                        .collect(Collectors.toList());

        var response = new NearbyPlacesResponse(placeResponses, searchResult.getNextTokenPage());

        logger.info("PLACE CONTROLLER - SEARCH PLACES FINISH - places: {}", placeResponses.size());

        return ResponseEntity.ok(response);
    }

    @Operation(
            summary = "Get 20 nearby Places per time",
            description =
                    "Returns up to 20 places inside the radius (default 5 km). When"
                            + " voy.places.v2.nearby-enabled is true, order follows local"
                            + " relevance. Invalid nextPageToken stays 400 with DefaultResponse.")
    @ApiResponse(
            responseCode = "200",
            description = "Nearby places page returned",
            content = @Content(schema = @Schema(implementation = NearbyPlacesResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "error.places.pagination.token.invalid",
            content = @Content(schema = @Schema(implementation = DefaultResponse.class)))
    @ApiResponse(
            responseCode = "204",
            description = "error.places.api.nearby.places.zero.results.message",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "403",
            description = "error.places.api.request.denied.message",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "422",
            description = "error.places.api.nearby.place.invalid.request.message",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "429",
            description = "error.places.api.over.query.limit.message",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "500",
            description = "Internal Server Error",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ResponseStatus(OK)
    @GetMapping()
    public ResponseEntity<NearbyPlacesResponse> getNearbyPlaces(
            @Parameter(description = "User's latitude(required)", required = true)
                    @Schema(example = "-29.366054", type = "Double")
                    @RequestParam
                    Double latitude,
            @Parameter(description = "User's longitude(required)", required = true)
                    @Schema(example = "-50.877113", type = "Double")
                    @RequestParam
                    Double longitude,
            @Parameter(description = "radius size for search(required)", required = true)
                    @Schema(example = "5000", type = "Integer")
                    @RequestParam(defaultValue = "5000")
                    Integer radius,
            @Parameter(description = "place type (required)", required = true)
                    @Schema(
                            example = "shopping_mall",
                            type = "String",
                            implementation = PlaceType.class)
                    @RequestParam(defaultValue = "")
                    String placeType,
            @Parameter(description = "next page token (required)", required = true)
                    @Schema(
                            example = "AZose0kJX6a...",
                            type = "String",
                            description = "Token for to get next page of 20 nearby places")
                    @RequestParam(defaultValue = "")
                    String nextPageToken) {

        logger.info(
                "PLACE CONTROLLER - GET NEARBY PLACES START - Latitude: {}, Longitude: {}",
                latitude,
                longitude);

        var nearbyPlaces =
                getNearbyPlacesUseCase.getNearbyPlaces(
                        new Coordinates(latitude, longitude), radius, placeType, nextPageToken);

        var placeResponses =
                nearbyPlaces.getPlaces().stream()
                        .map(PlaceResponse::fromDomain)
                        .collect(Collectors.toList());

        var nearbyPlacesResponse =
                new NearbyPlacesResponse(placeResponses, nearbyPlaces.getNextTokenPage());

        logger.info(
                "PLACE CONTROLLER - GET NEARBY PLACES FINISH - places: {}", placeResponses.size());

        return ResponseEntity.ok(nearbyPlacesResponse);
    }

    @Operation(summary = "Get Details of a Place by Google ID")
    @ApiResponse(
            responseCode = "200",
            description = "Place details returned",
            content = @Content(schema = @Schema(implementation = PlaceDetailsResponse.class)))
    @ApiResponse(
            responseCode = "204",
            description = "error.places.api.details.zero.results.message",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "403",
            description = "error.places.api.request.denied.message",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "404",
            description = "error.places.api.not.found.message",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "422",
            description = "error.places.api.details.invalid.request.message",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "429",
            description = "error.places.api.over.query.limit.message",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "500",
            description = "Internal Server Error",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ResponseStatus(OK)
    @GetMapping("/{placeId}")
    public PlaceDetailsResponse getPlaceDetails(
            @Parameter(description = "Google Place Id", required = true)
                    @Schema(example = "ChIJPQmNhEMyGZURxuHk44vIaIw", type = "String")
                    @PathVariable
                    String placeId) {

        logger.info("PLACE CONTROLLER - GET PLACE DETAILS START - Place Id: {}", placeId);

        var placeDetails = getPlaceDetailsUseCase.getPlaceDetails(placeId);

        var placeDetailsResponse = PlaceDetailsResponse.toPlaceDetailsResponse(placeDetails);

        logger.info(
                "PLACE CONTROLLER - GET PLACE DETAILS FINISH - Place Details: {}",
                placeDetailsResponse);

        return placeDetailsResponse;
    }

    @Operation(
            summary = "Register sponsored place",
            description =
                    "Registers a sponsored establishment after resolving approval and an active"
                            + " subscription from the sponsor table by name and city, enriching"
                            + " data via Google Places, and rejecting duplicates by googlePlaceId.")
    @ApiResponse(
            responseCode = "201",
            description = "Sponsored place registered",
            content = @Content,
            headers =
                    @Header(name = "Location", description = "Url to access the created resource"))
    @ApiResponse(
            responseCode = "400",
            description = "Bad Request - invalid payload or city mismatch",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "403",
            description = "Forbidden - establishment not approved or subscription inactive",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "422",
            description = "Unprocessable Entity - place already exists",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "500",
            description = "Internal Server Error while registering place",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ResponseStatus(CREATED)
    @PostMapping
    public ResponseEntity<Long> createPlaceRecommendation(
            @Parameter(description = "Request to register the sponsored place") @RequestBody @Valid
                    PlaceRequest request,
            UriComponentsBuilder uriBuilder) {

        logger.info("PLACE CONTROLLER - REGISTRY - Place: {}", request.getName());

        var placeId = placeRegistryUseCase.registry(request.toDomain());

        var uri = uriBuilder.path("/v1/places/{place}").buildAndExpand(placeId).toUri();

        logger.info("PLACE CONTROLLER - REGISTERED PLACE - Place: {}", placeId);

        return ResponseEntity.created(uri).build();
    }

    @Operation(
            summary = "Get recommended places",
            description =
                    "Returns up to 5 places closest to the given coordinates. Latitude and longitude are required.")
    @ApiResponse(
            responseCode = "200",
            description = "Recommended places returned successfully",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = NearbyPlacesResponse.class),
                            examples =
                                    @ExampleObject(
                                            value =
                                                    """
                    {
                        "places": [
                            {
                                "id": 12,
                                "googlePlaceId": "ChIJsdUuyRc1GZURg7Hy1kfaAeU",
                                "name": "Space Adventure Canela",
                                "contact": "(54) 3286-1055",
                                "address": "Av. Ernani Kroeff Fleck, 960 - Vila Suica, Canela - RS, 95684-180",
                                "city": "Canela",
                                "ranking": 1,
                                "latitude": -29.35963,
                                "longitude": -50.83543,
                                "distanceFromUserLocation": "1.224 km"
                            }
                        ],
                        "nextPageToken": null,
                        "nextTokenPage": null
                    }
                """)))
    @ApiResponse(
            responseCode = "404",
            description = "error.places.recommendation.not.found",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = DefaultResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description =
                    "DefaultResponse when required latitude/longitude are missing, coordinates have"
                            + " an invalid format, error.places.recommendation.out.of.range,"
                            + " error.places.recommendation.page.size.exceeded,"
                            + " error.places.recommendation.latitude.out.of.range,"
                            + " error.places.recommendation.longitude.out.of.range, or"
                            + " error.places.pagination.token.invalid",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = DefaultResponse.class)))
    @ApiResponse(
            responseCode = "500",
            description = "Unexpected failure while listing recommendations",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = DefaultResponse.class)))
    @GetMapping("/recommendations")
    public ResponseEntity<NearbyPlacesResponse> getRecommendedPlaces(
            @RequestParam
                    @Parameter(description = "User's latitude (required)", required = true)
                    @Schema(example = "-29.35995", type = "Double")
                    Double latitude,
            @RequestParam
                    @Parameter(description = "User's longitude (required)", required = true)
                    @Schema(example = "-50.84805", type = "Double")
                    Double longitude,
            @RequestParam(required = false)
                    @Parameter(description = "Optional search radius in kilometers")
                    @Schema(example = "10", type = "Double")
                    Double range,
            @RequestParam(required = false, defaultValue = "5")
                    @Parameter(description = "Number of results per page")
                    @Schema(example = "5", type = "Integer")
                    Integer pageSize,
            @RequestParam(required = false, defaultValue = "")
                    @Parameter(description = "Token for pagination (opaque string)")
                    @Schema(
                            example = "MzoxNzMzNjg5MjQ1Njc4OmFCY0RlRmdIaUprTG1Obw:dGVzdGNoZWM",
                            type = "String")
                    String nextPageToken) {

        logger.info(
                "PLACE CONTROLLER - GET RECOMMENDED PLACES - lat: {} | lon: {} | pageSize: {} | nextPageToken: {}",
                latitude,
                longitude,
                pageSize,
                nextPageToken);

        recommendedPlacesCoordinateValidator.validate(latitude, longitude);

        var recommendedPlaces =
                placeRecommendationUseCase.getRecommendedPlaces(
                        latitude, longitude, range, pageSize, nextPageToken);

        if (recommendedPlaces.getPlaces().isEmpty()) {
            if (nextPageToken != null && !nextPageToken.isBlank()) {
                return ResponseEntity.ok(new NearbyPlacesResponse(Collections.emptyList(), null));
            }
            throw new RecommendedPlacesNotFoundException();
        }

        var placeResponses =
                recommendedPlaces.getPlaces().stream()
                        .map(
                                place ->
                                        PlaceResponse.fromDomain(
                                                place, Boolean.TRUE.equals(place.getIsSaved())))
                        .collect(Collectors.toList());

        return ResponseEntity.ok(
                new NearbyPlacesResponse(placeResponses, recommendedPlaces.getNextTokenPage()));
    }

    @Operation(summary = "Discover nearby places from the local base first")
    @ApiResponse(
            responseCode = "200",
            description = "Discover page returned",
            content = @Content(schema = @Schema(implementation = NearbyPlacesResponse.class)))
    @ApiResponse(
            responseCode = "204",
            description = "No places on the first discover page",
            content = @Content)
    @ApiResponse(
            responseCode = "400",
            description =
                    "Missing latitude or longitude, radius is not positive (error.places.discover.radius.invalid), or radius is above the limit",
            content = @Content(schema = @Schema(implementation = DefaultResponse.class)))
    @ApiResponse(
            responseCode = "422",
            description = "error.places.pagination.token.invalid",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @ApiResponse(
            responseCode = "503",
            description = "error.places.discover.snapshot.unavailable",
            content = @Content(schema = @Schema(implementation = StandardError.class)))
    @GetMapping("/discover")
    public ResponseEntity<NearbyPlacesResponse> discoverPlaces(
            @Parameter(description = "User latitude", required = true) @RequestParam
                    Double latitude,
            @Parameter(description = "User longitude", required = true) @RequestParam
                    Double longitude,
            @Parameter(description = "Radius in meters. Default is 10000")
                    @RequestParam(required = false)
                    Integer radius,
            @Parameter(description = "Optional place type")
                    @RequestParam(required = false, defaultValue = "")
                    String placeType,
            @Parameter(description = "Opaque pagination token")
                    @RequestParam(required = false, defaultValue = "")
                    String nextPageToken) {
        var discovered =
                discoverPlacesUseCase.discover(
                        new Coordinates(latitude, longitude), radius, placeType, nextPageToken);
        if (discovered.getPlaces().isEmpty()) {
            if (nextPageToken != null && !nextPageToken.isBlank()) {
                return ResponseEntity.ok(new NearbyPlacesResponse(Collections.emptyList(), null));
            }
            return ResponseEntity.noContent().build();
        }
        var placeResponses =
                discovered.getPlaces().stream()
                        .map(PlaceResponse::fromDomain)
                        .collect(Collectors.toList());
        return ResponseEntity.ok(
                new NearbyPlacesResponse(placeResponses, discovered.getNextTokenPage()));
    }
}
