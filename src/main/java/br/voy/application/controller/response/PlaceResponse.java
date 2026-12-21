package br.voy.application.controller.response;

import br.voy.domain.entity.Place;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

@Getter
@Builder
@ToString
@EqualsAndHashCode
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(
        name = "PlaceResponse",
        description = "Place summary returned by nearby and recommendation endpoints")
public class PlaceResponse {

    @Schema(description = "Internal place id", example = "12")
    private Long id;

    @Schema(description = "Google Place id", example = "ChIJsdUuyRc1GZURg7Hy1kfaAeU")
    private String googlePlaceId;

    @Schema(description = "Establishment name", example = "Space Adventure Canela")
    private String name;

    @Schema(description = "Contact phone", example = "(54) 3286-1055")
    private String contact;

    @Schema(
            description = "Formatted address",
            example = "Av. Ernani Kroeff Fleck, 960 - Vila Suica, Canela - RS, 95684-180")
    private String address;

    @Schema(description = "City name", example = "Canela")
    private String city;

    @Schema(description = "Short description about the place", example = "Theme park for families")
    private String about;

    @Schema(description = "Business hours for a single day when present")
    private BusinessHoursResponse businessHours;

    @Schema(description = "Average rating", example = "4.5")
    private Float rating;

    @Schema(description = "Recommendation ranking (lower is better)", example = "1")
    private Integer ranking;

    @Schema(description = "Total user ratings", example = "128")
    private Integer userRatingsTotal;

    @Schema(description = "Whether the authenticated user saved this place", example = "false")
    private Boolean isSaved;

    @Schema(description = "Principal photo reference", example = "AeJbb3e...")
    private String photoReference;

    @Schema(
            description =
                    "Principal photo as raw base64 with no data-uri prefix and no API key."
                            + " Clients prefix data:image/png;base64,")
    private String photo;

    @Schema(
            description =
                    "Omitted on list endpoints. The banner is photo. Place details return the"
                            + " gallery.")
    private List<PlacePhotoResponse> photos;

    @Schema(description = "Legacy distance value in meters", example = "1224.0")
    private Float distanceOfLocal = null;

    @Schema(description = "Place latitude", example = "-29.35963")
    private double latitude;

    @Schema(description = "Place longitude", example = "-50.83543")
    private double longitude;

    @Schema(description = "Human-readable distance from the user", example = "1.224 km")
    private String distanceFromUserLocation;

    @Schema(description = "Provenance of the place row", example = "OSM")
    private String origin;

    @Schema(description = "True when a curator proved the place is local", example = "false")
    private Boolean isLocal;

    @Schema(description = "True when the row came from last-resort discovery", example = "false")
    private Boolean lastResort;

    @Schema(description = "True when the place is still under observation", example = "false")
    private Boolean inObservation;

    @Schema(description = "SPONSORED or VOY_RECOMMENDED", example = "SPONSORED")
    private String recommendationType;

    @Schema(
            description =
                    "Tripadvisor rating shown for ordering only and never stored on the place",
            example = "4.5")
    private Double tripadvisorScore;

    @Schema(
            description =
                    "True when the row has Google provenance and google_expires_at is null or already past",
            example = "false")
    private Boolean googleStale;

    public PlaceResponse() {}

    public PlaceResponse(Place place) {
        this(place, false);
    }

    public PlaceResponse(Place place, Boolean isSaved) {
        this.id = place.getId();
        this.googlePlaceId = place.getGooglePlaceId();
        this.name = place.getName();
        this.contact = place.getContact();
        this.address = place.getAddress();
        this.city = place.getCity();
        this.about = place.getAbout();
        this.rating = place.getRating();
        this.ranking = place.getRanking();
        this.userRatingsTotal = place.getUserRatingsTotal();
        this.isSaved = isSaved;
        this.photoReference = place.getPrincipalPhoto();
        this.photo = bannerPhoto(place);
        this.latitude = place.getLatitude();
        this.longitude = place.getLongitude();
        this.distanceFromUserLocation = place.getDistanceFromUserLocation();
        copyV2(place);
    }

    private void copyV2(Place place) {
        this.origin = place.getOrigin() == null ? null : place.getOrigin().name();
        this.isLocal = place.isLocal();
        this.lastResort = place.isLastResort();
        this.inObservation = place.isInObservation();
        this.recommendationType = place.getRecommendationType();
        this.tripadvisorScore = place.getTripadvisorScore();
        this.googleStale = place.isGoogleStale();
    }

    public static PlaceResponse fromDomain(Place place) {
        return fromDomain(place, false);
    }

    public static PlaceResponse fromDomain(Place place, Boolean isSaved) {
        return PlaceResponse.builder()
                .id(place.getId())
                .googlePlaceId(place.getGooglePlaceId())
                .name(place.getName())
                .contact(place.getContact())
                .address(place.getAddress())
                .city(place.getCity())
                .about(place.getAbout())
                .rating(place.getRating())
                .ranking(place.getRanking())
                .userRatingsTotal(place.getUserRatingsTotal())
                .isSaved(isSaved)
                .photoReference(place.getPrincipalPhoto())
                .photo(bannerPhoto(place))
                .latitude(place.getLatitude())
                .longitude(place.getLongitude())
                .distanceFromUserLocation(place.getDistanceFromUserLocation())
                .origin(place.getOrigin() == null ? null : place.getOrigin().name())
                .isLocal(place.isLocal())
                .lastResort(place.isLastResort())
                .inObservation(place.isInObservation())
                .recommendationType(place.getRecommendationType())
                .tripadvisorScore(place.getTripadvisorScore())
                .googleStale(place.isGoogleStale())
                .build();
    }

    public static PlaceResponse toNearbyPlaceResponse(Place place) {
        return toNearbyPlaceResponse(place, false);
    }

    public static PlaceResponse toNearbyPlaceResponse(Place place, Boolean isSaved) {
        return PlaceResponse.builder()
                .id(place.getId())
                .googlePlaceId(place.getGooglePlaceId())
                .name(place.getName())
                .about(place.getAbout())
                .rating(place.getRating())
                .userRatingsTotal(place.getUserRatingsTotal())
                .address(place.getAddress())
                .isSaved(isSaved)
                .photoReference(place.getPrincipalPhoto())
                .photo(bannerPhoto(place))
                .latitude(place.getLatitude())
                .longitude(place.getLongitude())
                .origin(place.getOrigin() == null ? null : place.getOrigin().name())
                .isLocal(place.isLocal())
                .lastResort(place.isLastResort())
                .inObservation(place.isInObservation())
                .recommendationType(place.getRecommendationType())
                .tripadvisorScore(place.getTripadvisorScore())
                .googleStale(place.isGoogleStale())
                .build();
    }

    private static String bannerPhoto(Place place) {
        String base64 = place.principalPhotoBase64();
        if (base64 != null && !base64.isBlank()) {
            return base64;
        }
        return stripApiKey(place.getPrincipalPhotoUrl());
    }

    static String stripApiKey(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        if (url.toLowerCase().contains("key=")) {
            return null;
        }
        return url;
    }
}
