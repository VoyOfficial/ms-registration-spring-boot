package br.voy.domain.entity;

import java.util.List;
import java.util.Objects;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@Builder
@ToString
@AllArgsConstructor
@EqualsAndHashCode
public class PlaceDetails {

    private String googlePlaceId;
    private String name;
    private String about;
    private String contact;
    private List<BusinessHours> businessHours;
    private Float rating;
    private Integer userRatingsTotal;
    private String address;
    private List<PlacePhoto> photos; // TODO Acessar
    // https://developers.google.com/maps/documentation/places/web-service/photos?hl=pt-br
    private Double latitude;
    private Double longitude;
    private Boolean permanentlyClosed;
    private String businessStatus;
    private String principalPhotoReference;

    public static PlaceDetails toPlaceDetailsByGoogle(
            com.google.maps.model.PlaceDetails placeDetails) {

        String about = getAbout(placeDetails);
        String contact = getContact(placeDetails);

        List<BusinessHours> businessHoursList =
                BusinessHours.toBusinessHoursList(placeDetails.openingHours);

        return PlaceDetails.builder()
                .googlePlaceId(placeDetails.placeId)
                .name(placeDetails.name)
                .about(about)
                .contact(contact)
                .businessHours(businessHoursList)
                .rating(placeDetails.rating)
                .userRatingsTotal(placeDetails.userRatingsTotal)
                .address(placeDetails.formattedAddress)
                .latitude(placeDetails.geometry.location.lat)
                .longitude(placeDetails.geometry.location.lng)
                .businessStatus(placeDetails.businessStatus)
                .permanentlyClosed(closedStatus(placeDetails))
                .principalPhotoReference(firstPhotoReference(placeDetails))
                .build();
    }

    public static PlaceDetails toPlaceDetailsByGoogleAndPhotos(
            com.google.maps.model.PlaceDetails placeDetails, List<PlacePhoto> placePhotos) {

        String about = getAbout(placeDetails);
        String contact = getContact(placeDetails);

        List<BusinessHours> businessHoursList =
                BusinessHours.toBusinessHoursList(placeDetails.openingHours);

        return PlaceDetails.builder()
                .googlePlaceId(placeDetails.placeId)
                .name(placeDetails.name)
                .about(about)
                .contact(contact)
                .businessHours(businessHoursList)
                .rating(placeDetails.rating)
                .photos(placePhotos)
                .userRatingsTotal(placeDetails.userRatingsTotal)
                .address(placeDetails.formattedAddress)
                .latitude(placeDetails.geometry.location.lat)
                .longitude(placeDetails.geometry.location.lng)
                .businessStatus(placeDetails.businessStatus)
                .permanentlyClosed(closedStatus(placeDetails))
                .principalPhotoReference(firstPhotoReference(placeDetails))
                .build();
    }

    public boolean isPermanentlyClosed() {
        return Boolean.TRUE.equals(closedStatus());
    }

    public Boolean closedStatus() {
        if ("CLOSED_PERMANENTLY".equals(businessStatus) || Boolean.TRUE.equals(permanentlyClosed)) {
            return Boolean.TRUE;
        }
        if ("OPERATIONAL".equals(businessStatus) || "CLOSED_TEMPORARILY".equals(businessStatus)) {
            return Boolean.FALSE;
        }
        return permanentlyClosed;
    }

    static String firstPhotoReference(com.google.maps.model.PlaceDetails placeDetails) {
        if (placeDetails == null || placeDetails.photos == null) {
            return null;
        }
        for (com.google.maps.model.Photo photo : placeDetails.photos) {
            if (photo != null && photo.photoReference != null && !photo.photoReference.isBlank()) {
                return photo.photoReference;
            }
        }
        return null;
    }

    static Boolean closedStatus(com.google.maps.model.PlaceDetails placeDetails) {
        if (placeDetails == null) {
            return null;
        }
        if (placeDetails.permanentlyClosed
                || "CLOSED_PERMANENTLY".equals(placeDetails.businessStatus)) {
            return Boolean.TRUE;
        }
        if ("OPERATIONAL".equals(placeDetails.businessStatus)
                || "CLOSED_TEMPORARILY".equals(placeDetails.businessStatus)) {
            return Boolean.FALSE;
        }
        return null;
    }

    private static String getAbout(com.google.maps.model.PlaceDetails placeDetails) {

        String about = "";
        if (Objects.nonNull(placeDetails.editorialSummary)) {
            about = placeDetails.editorialSummary.overview;
        }
        return about;
    }

    private static String getContact(com.google.maps.model.PlaceDetails placeDetails) {

        String contact = "";
        if (Objects.nonNull(placeDetails.formattedPhoneNumber)) {
            contact = placeDetails.formattedPhoneNumber;
        }
        return contact;
    }
}
