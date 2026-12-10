package br.voy.application.controller.response;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

/**
 * Page of nearby, recommended, or searched places.
 *
 * <p>The next-page token is {@code nextPageToken}, the same name as the request query parameter and
 * the React Native mapper. {@code nextTokenPage} stays as a deprecated alias with the same value so
 * clients that already read it keep working. The token text itself is unchanged (issue #68).
 */
@ToString
@EqualsAndHashCode
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(
        name = "NearbyPlacesResponse",
        description = "Paginated list of nearby or recommended places")
public class NearbyPlacesResponse {

    @Getter
    @Schema(description = "Places for the current page")
    private List<PlaceResponse> places;

    private String nextTokenPage;

    public NearbyPlacesResponse(List<PlaceResponse> placesResponse, String nextPageToken) {
        this(placesResponse, nextPageToken, nextPageToken);
    }

    @JsonCreator
    public NearbyPlacesResponse(
            @JsonProperty("places") List<PlaceResponse> placesResponse,
            @JsonProperty("nextPageToken") String nextPageToken,
            @JsonProperty("nextTokenPage") String nextTokenPage) {

        this.places = placesResponse;
        this.nextTokenPage = nextPageToken != null ? nextPageToken : nextTokenPage;
    }

    @JsonProperty("nextPageToken")
    @Schema(
            description =
                    "Opaque token for the next page. Null when there is no next page. Same value"
                            + " as the deprecated nextTokenPage alias.",
            example = "MzoxNzMzNjg5MjQ1Njc4OmFCY0RlRmdIaUprTG1Obw:dGVzdGNoZWM")
    public String getNextPageToken() {
        return nextTokenPage;
    }

    /**
     * @deprecated Prefer {@link #getNextPageToken()}. Kept so existing clients that read {@code
     *     nextTokenPage} keep working.
     */
    @Deprecated
    @JsonProperty("nextTokenPage")
    @Schema(
            description = "Deprecated alias of nextPageToken. Same value. Prefer nextPageToken.",
            deprecated = true,
            example = "MzoxNzMzNjg5MjQ1Njc4OmFCY0RlRmdIaUprTG1Obw:dGVzdGNoZWM")
    public String getNextTokenPage() {
        return nextTokenPage;
    }
}
