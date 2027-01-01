package br.voy.infrastructure.config.openapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
        properties = {
            "spring.flyway.enabled=false",
            "spring.datasource.url=jdbc:h2:mem:openapi_docs;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;INIT=CREATE SCHEMA IF NOT EXISTS registration",
            "spring.datasource.driverClassName=org.h2.Driver",
            "spring.datasource.username=sa",
            "spring.datasource.password=",
            "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
            "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
            "spring.jpa.hibernate.ddl-auto=create-drop"
        })
@AutoConfigureMockMvc
class OpenApiDocsSmokeTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Test
    @DisplayName("OpenAPI v1 group exports Place and User contracts for mobile clients")
    void apiDocsExposePlaceAndUserEndpoints() throws Exception {
        MvcResult result =
                mockMvc.perform(get("/v3/api-docs/v1")).andExpect(status().isOk()).andReturn();

        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());

        assertThat(root.path("info").path("title").asText()).isEqualTo("MS Registration");
        assertThat(root.path("info").path("description").asText())
                .contains("Places")
                .contains("Users")
                .contains("API_ACCESS_TOKEN")
                .contains("X-User-Token")
                .contains("72 bytes")
                .doesNotContain("User CRUD operations");

        assertThat(root.path("components").path("securitySchemes").has("bearerApiAccessToken"))
                .isTrue();
        assertThat(root.path("components").path("securitySchemes").has("userJwt")).isTrue();
        assertThat(
                        root.path("components")
                                .path("securitySchemes")
                                .path("userJwt")
                                .path("in")
                                .asText())
                .isEqualTo("header");
        assertThat(
                        root.path("components")
                                .path("securitySchemes")
                                .path("userJwt")
                                .path("name")
                                .asText())
                .isEqualTo("X-User-Token");
        assertThat(root.path("security").toString()).contains("bearerApiAccessToken");

        JsonNode paths = root.path("paths");
        assertThat(paths.has("/v1/places")).isTrue();
        assertThat(paths.has("/v1/places/{placeId}")).isTrue();
        assertThat(paths.has("/v1/places/recommendations")).isTrue();
        assertThat(paths.has("/v1/places/search")).isTrue();
        assertThat(paths.has("/v1/users")).isTrue();
        assertThat(paths.has("/v1/users/{userId}")).isTrue();
        assertThat(paths.has("/v1/auth/login")).isTrue();
        assertThat(paths.has("/v1/admin/curators")).isTrue();
        assertThat(paths.has("/v1/curators/places")).isTrue();
        assertThat(paths.has("/v1/curators/places/{placeId}/tripadvisor-mapping")).isTrue();
        assertThat(paths.has("/v1/places/discover")).isTrue();
        assertThat(paths.has("/v1/admin/places/dedup/{id}/resolve")).isTrue();

        JsonNode searchPost = paths.path("/v1/places/search").path("post");
        assertThat(searchPost.isMissingNode()).isFalse();
        assertThat(schemaRef(searchPost.path("responses").path("200")))
                .contains("NearbyPlacesResponse");
        JsonNode searchParams = searchPost.path("parameters");
        assertThat(searchParams.toString()).contains("place");
        assertThat(searchParams.toString()).contains("latitude");
        assertThat(searchParams.toString()).contains("longitude");
        assertThat(searchParams.toString()).contains("nextPageToken");
        assertThat(searchPost.path("requestBody").toString()).contains("SearchPlacesRequest");
        assertThat(root.path("components").path("schemas").has("SearchPlacesRequest")).isTrue();

        JsonNode schemas = root.path("components").path("schemas");
        assertThat(schemas.has("PlaceResponse")).isTrue();
        assertThat(schemas.has("NearbyPlacesResponse")).isTrue();
        JsonNode nearbyProperties = schemas.path("NearbyPlacesResponse").path("properties");
        assertThat(nearbyProperties.has("nextPageToken")).isTrue();
        assertThat(nearbyProperties.has("nextTokenPage")).isTrue();
        assertThat(nearbyProperties.path("nextTokenPage").path("deprecated").asBoolean()).isTrue();
        assertThat(schemas.has("PlaceDetailsResponse")).isTrue();
        assertThat(schemas.has("PlacePhotoResponse")).isTrue();
        assertThat(schemas.has("IntervalResponse")).isTrue();
        assertThat(schemas.has("UserResponse")).isTrue();
        assertThat(schemas.has("StandardError")).isTrue();
        assertThat(schemas.has("DefaultResponse")).isTrue();
        assertThat(schemas.has("Interval")).isFalse();
        assertThat(schemas.has("PlacePhoto")).isFalse();

        JsonNode recommendationsGet = paths.path("/v1/places/recommendations").path("get");
        JsonNode rangeParameter = null;
        for (JsonNode parameter : recommendationsGet.path("parameters")) {
            if ("range".equals(parameter.path("name").asText())) {
                rangeParameter = parameter;
                break;
            }
        }
        assertThat(rangeParameter).isNotNull();
        assertThat(rangeParameter.path("description").asText())
                .containsIgnoringCase("maximum")
                .containsIgnoringCase("distance");
        assertThat(schemaRef(recommendationsGet.path("responses").path("200")))
                .contains("NearbyPlacesResponse");
        assertThat(schemaRef(recommendationsGet.path("responses").path("404")))
                .contains("DefaultResponse");
        assertThat(schemaRef(recommendationsGet.path("responses").path("400")))
                .contains("DefaultResponse");
        assertThat(schemaRef(recommendationsGet.path("responses").path("500")))
                .contains("DefaultResponse");
        assertThat(recommendationsGet.path("responses").path("404").path("description").asText())
                .contains("encontrado");
        assertThat(recommendationsGet.path("responses").path("400").path("description").asText())
                .containsIgnoringCase("missing")
                .contains("error.places.recommendation.out.of.range")
                .contains("error.places.recommendation.page.size.exceeded");
        assertThat(
                        recommendationsGet
                                .path("responses")
                                .path("400")
                                .path("content")
                                .path("application/json")
                                .has("examples"))
                .isFalse();
        assertThat(
                        recommendationsGet
                                .path("responses")
                                .path("404")
                                .path("content")
                                .path("application/json")
                                .has("examples"))
                .isFalse();

        JsonNode usersPost = paths.path("/v1/users").path("post");
        assertThat(usersPost.path("responses").path("201").path("headers").has("Location"))
                .isTrue();
        assertThat(usersPost.path("responses").has("422")).isTrue();
        assertThat(usersPost.path("responses").has("409")).isTrue();
        assertThat(usersPost.path("responses").has("429")).isTrue();
        assertThat(usersPost.path("responses").path("429").path("headers").has("Retry-After"))
                .isTrue();
        JsonNode userRequest = schemas.path("UserRequest").path("properties");
        assertThat(userRequest.has("email")).isTrue();
        assertThat(userRequest.has("password")).isTrue();
        assertThat(userRequest.path("password").path("description").asText())
                .contains("8 characters")
                .contains("72 bytes")
                .contains("special character");
        assertThat(
                        schemas.path("CreateCuratorRequest")
                                .path("properties")
                                .path("password")
                                .path("description")
                                .asText())
                .contains("8 characters")
                .contains("72 bytes")
                .contains("special character");

        JsonNode loginPost = paths.path("/v1/auth/login").path("post");
        assertThat(loginPost.path("responses").has("401")).isTrue();
        assertThat(loginPost.path("responses").has("422")).isTrue();
        assertThat(loginPost.path("responses").has("429")).isTrue();
        assertThat(loginPost.path("responses").path("429").path("headers").has("Retry-After"))
                .isTrue();

        JsonNode adminCuratorsPost = paths.path("/v1/admin/curators").path("post");
        assertThat(adminCuratorsPost.path("responses").has("401")).isTrue();
        assertThat(adminCuratorsPost.path("responses").has("403")).isTrue();
        assertThat(adminCuratorsPost.path("responses").has("422")).isTrue();
        assertThat(adminCuratorsPost.path("security").toString()).contains("userJwt");
        assertThat(adminCuratorsPost.path("security").toString()).contains("bearerApiAccessToken");

        JsonNode curatorPlacesPost = paths.path("/v1/curators/places").path("post");
        assertThat(curatorPlacesPost.path("responses").has("401")).isTrue();
        assertThat(curatorPlacesPost.path("responses").has("403")).isTrue();
        assertThat(curatorPlacesPost.path("responses").has("422")).isTrue();
        assertThat(curatorPlacesPost.path("security").toString()).contains("userJwt");
        assertThat(curatorPlacesPost.path("security").toString()).contains("bearerApiAccessToken");

        JsonNode nearbyGet = paths.path("/v1/places").path("get");
        assertThat(nearbyGet.path("responses").path("204").path("description").asText())
                .contains("search was successful but returned no results");
        assertThat(nearbyGet.path("responses").path("422").path("description").asText())
                .contains("coordinates or radius are invalid");

        JsonNode discoverGet = paths.path("/v1/places/discover").path("get");
        assertThat(discoverGet.path("responses").path("422").toString()).contains("StandardError");
        assertThat(discoverGet.path("responses").path("503").toString()).contains("StandardError");
        assertThat(discoverGet.path("responses").path("503").path("description").asText())
                .contains("snapshot store is full");

        JsonNode detailsGet = paths.path("/v1/places/{placeId}").path("get");
        assertThat(detailsGet.path("responses").path("204").path("description").asText())
                .contains("no longer refers to a valid result");
        assertThat(detailsGet.path("responses").path("422").path("description").asText())
                .contains("PlaceId is not a valid");
    }

    private static String schemaRef(JsonNode responseNode) {
        JsonNode schema = responseNode.path("content").path("application/json").path("schema");
        if (schema.has("$ref")) {
            return schema.path("$ref").asText();
        }
        return schema.toString();
    }
}
