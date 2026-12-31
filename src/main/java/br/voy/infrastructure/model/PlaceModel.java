package br.voy.infrastructure.model;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlacePhoto;
import br.voy.domain.entity.PlaceVisibility;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.OneToMany;
import javax.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Entity
@Table(name = "place", schema = "registration")
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class PlaceModel extends AbstractModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @Column(name = "google_place_id", unique = true)
    private String googlePlaceId;

    private String about;
    private String contact;
    private String address;
    private String city;
    private String state;
    private Float rating;

    @Column(name = "userratingstotal")
    private Integer userRatingsTotal;

    @Column(name = "principal_photo")
    private String principalPhoto;

    @Column(name = "principal_photo_url")
    private String principalPhotoUrl;

    @Column(name = "google_types")
    private String googleTypes;

    private Boolean status;
    private Integer ranking;

    @Column(name = "start_recommendation")
    private LocalDate startRecommendation;

    @Column(name = "end_recommendation")
    private LocalDate endRecommendation;

    @Column(name = "created_date")
    private LocalDate createdDate;

    @Column(name = "last_cancel")
    private LocalDate lastCancel;

    private Double latitude;
    private Double longitude;

    @Column(name = "distanceoflocal")
    private Float distanceOfLocal;

    private String origin;

    @Column(name = "is_local")
    private Boolean local;

    @Column(name = "em_observacao")
    private Boolean inObservation;

    private String visibility;

    @Column(name = "merged_into_id")
    private Long mergedIntoId;

    private String category;

    @Column(name = "is_chain")
    private Boolean chain;

    @Column(name = "destination_id")
    private Long destinationId;

    @Column(name = "permanently_closed")
    private Boolean permanentlyClosed;

    @Column(name = "google_synced_at")
    private LocalDateTime googleSyncedAt;

    @Column(name = "google_expires_at")
    private LocalDateTime googleExpiresAt;

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @Column(name = "local_score")
    private BigDecimal localScore;

    @Column(name = "local_score_signals")
    @org.hibernate.annotations.ColumnTransformer(write = "CAST(? AS json)")
    private String localScoreSignals;

    @Column(name = "local_score_updated_at")
    private LocalDateTime localScoreUpdatedAt;

    @Column(name = "photo_checked_at")
    private LocalDateTime photoCheckedAt;

    @ToString.Exclude
    @Builder.Default
    @OneToMany(mappedBy = "place", fetch = FetchType.LAZY)
    @JsonManagedReference
    @JsonIgnore
    private List<PlacePhotoModel> placePhotoModel = new ArrayList<>();

    public PlaceModel(Place placeDomain) {
        // Copiar o ID se existir para que o Hibernate saiba que é uma atualização
        if (placeDomain.getId() != null) {
            this.id = placeDomain.getId();
        }
        this.googlePlaceId = placeDomain.getGooglePlaceId();
        this.name = placeDomain.getName();
        this.about = placeDomain.getAbout();
        this.contact = placeDomain.getContact();
        this.address = placeDomain.getAddress();
        this.city = placeDomain.getCity();
        this.state = placeDomain.getState();
        this.rating = placeDomain.getRating();
        this.userRatingsTotal = placeDomain.getUserRatingsTotal();
        this.principalPhoto = placeDomain.getPrincipalPhoto();
        this.principalPhotoUrl = placeDomain.getPrincipalPhotoUrl();
        this.googleTypes = placeDomain.getGoogleTypes();
        this.status = placeDomain.isStatus();
        this.ranking = placeDomain.getRanking();
        this.startRecommendation = placeDomain.getStartRecommendation();
        this.endRecommendation = placeDomain.getEndRecommendation();
        this.createdDate = placeDomain.getCreatedAt();
        this.lastCancel = placeDomain.getLastCancel();
        this.latitude = placeDomain.getLatitude();
        this.longitude = placeDomain.getLongitude();
        this.distanceOfLocal = placeDomain.getDistanceOfLocal();
        this.origin =
                placeDomain.getOrigin() == null
                        ? PlaceOrigin.GOOGLE.name()
                        : placeDomain.getOrigin().name();
        this.local = placeDomain.isLocal();
        this.inObservation = placeDomain.isInObservation();
        this.visibility =
                placeDomain.getVisibility() == null
                        ? PlaceVisibility.PUBLISHED.name()
                        : placeDomain.getVisibility().name();
        this.mergedIntoId = placeDomain.getMergedIntoId();
        this.category = placeDomain.getCategory();
        this.chain = placeDomain.isChain();
        this.destinationId = placeDomain.getDestinationId();
        this.permanentlyClosed = placeDomain.isPermanentlyClosed();
        this.googleSyncedAt = placeDomain.getGoogleSyncedAt();
        this.googleExpiresAt = placeDomain.getGoogleExpiresAt();
        this.expiresAt = placeDomain.getExpiresAt();
        this.localScore = placeDomain.getLocalScore();
        this.localScoreSignals = placeDomain.getLocalScoreSignals();
        this.localScoreUpdatedAt = placeDomain.getLocalScoreUpdatedAt();
        this.photoCheckedAt = placeDomain.getPhotoCheckedAt();
        populatePhotosFromDomain(placeDomain);
    }

    @Override
    public Place toDomain() {
        return toPlace(convertPhotosToDomain());
    }

    public Place toListDomain() {
        return toListDomain(List.of());
    }

    public Place toListDomain(List<PlacePhoto> photos) {
        return toPlace(photos != null ? photos : List.of());
    }

    private Place toPlace(List<PlacePhoto> photos) {
        return Place.builder()
                .id(id)
                .googlePlaceId(googlePlaceId)
                .name(name)
                .about(about)
                .contact(contact)
                .address(address)
                .city(city)
                .state(state)
                .rating(rating)
                .userRatingsTotal(userRatingsTotal)
                .isSaved(false)
                .principalPhoto(principalPhoto)
                .principalPhotoUrl(principalPhotoUrl)
                .googleTypes(googleTypes)
                .status(status != null ? status : false)
                .ranking(ranking)
                .startRecommendation(startRecommendation)
                .endRecommendation(endRecommendation)
                .createdAt(createdDate)
                .lastCancel(lastCancel)
                .latitude(latitude != null ? latitude : 0.0)
                .longitude(longitude != null ? longitude : 0.0)
                .distanceOfLocal(distanceOfLocal != null ? distanceOfLocal : 0.0f)
                .photos(photos)
                .origin(parseOrigin(origin))
                .local(Boolean.TRUE.equals(local))
                .inObservation(Boolean.TRUE.equals(inObservation))
                .visibility(parseVisibility(visibility))
                .mergedIntoId(mergedIntoId)
                .category(category)
                .chain(Boolean.TRUE.equals(chain))
                .destinationId(destinationId)
                .permanentlyClosed(Boolean.TRUE.equals(permanentlyClosed))
                .googleSyncedAt(googleSyncedAt)
                .googleExpiresAt(googleExpiresAt)
                .expiresAt(expiresAt)
                .localScore(localScore)
                .localScoreSignals(localScoreSignals)
                .localScoreUpdatedAt(localScoreUpdatedAt)
                .photoCheckedAt(photoCheckedAt)
                .build();
    }

    private List<PlacePhoto> convertPhotosToDomain() {
        List<PlacePhoto> placePhotos = new ArrayList<>();

        if (placePhotoModel != null && !placePhotoModel.isEmpty()) {
            for (PlacePhotoModel photoModel : placePhotoModel) {
                placePhotos.add(photoModel.toDomain());
            }
        }

        return placePhotos;
    }

    private static PlaceOrigin parseOrigin(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return PlaceOrigin.valueOf(value);
    }

    private static PlaceVisibility parseVisibility(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return PlaceVisibility.valueOf(value);
    }

    // Helper to populate the JPA model photos from the domain photos when constructing PlaceModel
    private void populatePhotosFromDomain(Place placeDomain) {
        this.placePhotoModel = new ArrayList<>();
        if (placeDomain != null
                && placeDomain.getPhotos() != null
                && !placeDomain.getPhotos().isEmpty()) {
            for (PlacePhoto photo : placeDomain.getPhotos()) {
                var photoModel = new PlacePhotoModel(photo);
                // ensure bi-directional association points to this PlaceModel
                photoModel.setPlace(this);
                this.placePhotoModel.add(photoModel);
            }
        }
    }
}
