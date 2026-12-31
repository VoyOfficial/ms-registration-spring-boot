package br.voy.domain.entity;

import com.google.maps.model.PlacesSearchResult;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Getter
@Builder(toBuilder = true)
@ToString
@AllArgsConstructor(access = AccessLevel.PUBLIC)
@NoArgsConstructor
@EqualsAndHashCode
public class Place {

    /** Stored image ceiling for list payloads (nearby, search, recommendations). */
    public static final int MAX_LIST_PHOTO_BYTES = 150_000;

    /**
     * Largest base64 string {@link #MAX_LIST_PHOTO_BYTES} of raw image can produce. List responses
     * drop a photo above this so Google-sourced and DB-sourced paths share one rule.
     */
    public static final int MAX_LIST_PHOTO_BASE64_CHARS = ((MAX_LIST_PHOTO_BYTES + 2) / 3) * 4;

    private Long id;
    private String googlePlaceId;
    private String name;
    private String about;
    private String
            contact; // TODO somente no get place details - nao tem na busca de locais proximos -
    // formatted_phone_number na busca de detalhes do local
    private BusinessHours businessHours;
    private Float rating;
    private Integer userRatingsTotal;
    @Setter private Boolean isSaved = false;
    private String principalPhoto; // TODO Acessar
    // https://developers.google.com/maps/documentation/places/web-service/photos?hl=pt-br
    private String principalPhotoUrl;
    private List<PlacePhoto> photos;
    private String address;
    private String city;
    private String state;

    @Setter private boolean status;

    private Integer ranking;

    @Setter private LocalDate startRecommendation;

    @Setter private LocalDate endRecommendation;

    @Setter private LocalDate createdAt;
    private LocalDate createdDate;
    private LocalDate lastCancel;
    private Float distanceOfLocal; // usar outra api do google
    private double latitude;
    private double longitude;
    @Setter private String distanceFromUserLocation;
    private String googleTypes;
    private PlaceOrigin origin;
    private boolean local;
    private boolean inObservation;
    private Boolean permanentlyClosed;
    private boolean lastResort;
    private boolean googleStale;
    private PlaceVisibility visibility;
    private Long mergedIntoId;
    private String category;
    private boolean chain;
    private Long destinationId;
    private LocalDateTime googleSyncedAt;
    private LocalDateTime googleExpiresAt;
    private LocalDateTime expiresAt;
    private BigDecimal localScore;
    private String localScoreSignals;
    private LocalDateTime localScoreUpdatedAt;
    private String recommendationType;
    private Double tripadvisorScore;
    private LocalDateTime photoCheckedAt;

    public Place(
            Long id,
            String googlePlaceId,
            String name,
            String about,
            String contact,
            BusinessHours businessHours,
            Float rating,
            Integer userRatingsTotal,
            Boolean isSaved,
            String principalPhoto,
            String principalPhotoUrl,
            List<PlacePhoto> photos,
            String address,
            String city,
            String state,
            boolean status,
            Integer ranking,
            LocalDate startRecommendation,
            LocalDate endRecommendation,
            LocalDate createdAt,
            LocalDate createdDate,
            LocalDate lastCancel,
            Float distanceOfLocal,
            double latitude,
            double longitude,
            String distanceFromUserLocation,
            String googleTypes) {
        this.id = id;
        this.googlePlaceId = googlePlaceId;
        this.name = name;
        this.about = about;
        this.contact = contact;
        this.businessHours = businessHours;
        this.rating = rating;
        this.userRatingsTotal = userRatingsTotal;
        this.isSaved = isSaved;
        this.principalPhoto = principalPhoto;
        this.principalPhotoUrl = principalPhotoUrl;
        this.photos = photos;
        this.address = address;
        this.city = city;
        this.state = state;
        this.status = status;
        this.ranking = ranking;
        this.startRecommendation = startRecommendation;
        this.endRecommendation = endRecommendation;
        this.createdAt = createdAt;
        this.createdDate = createdDate;
        this.lastCancel = lastCancel;
        this.distanceOfLocal = distanceOfLocal;
        this.latitude = latitude;
        this.longitude = longitude;
        this.distanceFromUserLocation = distanceFromUserLocation;
        this.googleTypes = googleTypes;
    }

    public List<PlacePhoto> principalPhotos() {
        if (photos == null || photos.isEmpty()) {
            return List.of();
        }

        PlacePhoto fallback = null;
        for (PlacePhoto photo : photos) {
            String encoded = photo.getImageBase64();
            if (encoded == null || encoded.isBlank()) {
                continue;
            }
            if (encoded.length() > MAX_LIST_PHOTO_BASE64_CHARS) {
                continue;
            }
            if (fallback == null) {
                fallback = photo;
            }
            if (principalPhoto != null
                    && !principalPhoto.isBlank()
                    && principalPhoto.equals(photo.getPhotoReference())) {
                return List.of(photo);
            }
        }
        return fallback == null ? List.of() : List.of(fallback);
    }

    public String principalPhotoBase64() {
        List<PlacePhoto> selected = principalPhotos();
        if (selected.isEmpty()) {
            return null;
        }
        return selected.get(0).getImageBase64();
    }

    private static String extractPhotoReference(PlacesSearchResult placeSearchResult) {
        if (Objects.nonNull(placeSearchResult.photos)) {
            return Stream.of(placeSearchResult.photos)
                    .map(photo -> photo.photoReference)
                    .findFirst()
                    .orElse("");
        }
        return "";
    }

    public static Place toNearbyPlace(PlacesSearchResult placeSearchResult) {

        var photoReference = extractPhotoReference(placeSearchResult);

        double latitude = 0.0;
        double longitude = 0.0;

        if (Objects.nonNull(placeSearchResult.geometry)
                && Objects.nonNull(placeSearchResult.geometry.location)) {
            latitude = placeSearchResult.geometry.location.lat;
            longitude = placeSearchResult.geometry.location.lng;
        }

        String address =
                placeSearchResult.vicinity != null && !placeSearchResult.vicinity.isBlank()
                        ? placeSearchResult.vicinity
                        : placeSearchResult.formattedAddress;

        return Place.builder()
                .googlePlaceId(placeSearchResult.placeId)
                .name(placeSearchResult.name)
                .about("") // todo refatorar
                .rating(placeSearchResult.rating)
                .userRatingsTotal(placeSearchResult.userRatingsTotal)
                .address(address)
                .principalPhoto(photoReference)
                .googleTypes(joinGoogleTypes(placeSearchResult))
                .latitude(latitude)
                .longitude(longitude)
                .permanentlyClosed(closedStatus(placeSearchResult))
                .build();
    }

    public boolean isPermanentlyClosed() {
        return Boolean.TRUE.equals(permanentlyClosed);
    }

    static Boolean closedStatus(PlacesSearchResult placeSearchResult) {
        if (placeSearchResult == null) {
            return null;
        }
        if (placeSearchResult.permanentlyClosed
                || "CLOSED_PERMANENTLY".equals(placeSearchResult.businessStatus)) {
            return Boolean.TRUE;
        }
        if ("OPERATIONAL".equals(placeSearchResult.businessStatus)
                || "CLOSED_TEMPORARILY".equals(placeSearchResult.businessStatus)) {
            return Boolean.FALSE;
        }
        return null;
    }

    public static Place toNearbyPlace(PlacesSearchResult placeSearchResult, String apiKey) {
        return toNearbyPlace(placeSearchResult);
    }

    private static String joinGoogleTypes(PlacesSearchResult placeSearchResult) {
        if (placeSearchResult.types == null || placeSearchResult.types.length == 0) {
            return null;
        }
        return String.join(",", placeSearchResult.types);
    }
}
