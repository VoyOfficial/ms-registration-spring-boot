package br.voy.infrastructure.agents.tripadvisor;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class TripadvisorApiClient {

    private final String apiKey;
    private final String baseUrl;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    public TripadvisorApiClient(
            @Value("${voy.places.tripadvisor.api-key:}") String apiKey,
            @Value(
                            "${voy.places.tripadvisor.base-url:https://api.content.tripadvisor.com/api/v1/location}")
                    String baseUrl) {
        this(
                apiKey,
                baseUrl,
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
    }

    TripadvisorApiClient(String apiKey, String baseUrl, HttpClient httpClient) {
        this.apiKey = apiKey;
        this.baseUrl = baseUrl;
        this.httpClient = httpClient;
    }

    public Optional<Double> scoreOnly(String locationId) {
        if (locationId == null || locationId.isBlank() || apiKey == null || apiKey.isBlank()) {
            return Optional.empty();
        }
        try {
            HttpRequest request =
                    HttpRequest.newBuilder(
                                    URI.create(
                                            baseUrl + "/" + locationId + "/details?key=" + apiKey))
                            .header("key", apiKey)
                            .timeout(Duration.ofSeconds(2))
                            .GET()
                            .build();
            HttpResponse<String> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                return Optional.empty();
            }
            return ratingFromJson(response.body());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    static String maskedDetailsUrl(String baseUrl, String locationId, String apiKey) {
        String masked = apiKey == null || apiKey.isBlank() ? "" : "***";
        return baseUrl + "/" + locationId + "/details?key=" + masked;
    }

    Optional<Double> ratingFromJson(String body) {
        if (body == null || body.isBlank()) {
            return Optional.empty();
        }
        try {
            JsonNode rating = objectMapper.readTree(body).get("rating");
            if (rating == null || rating.isNull()) {
                return Optional.empty();
            }
            return Optional.of(rating.asDouble());
        } catch (Exception ex) {
            return Optional.empty();
        }
    }
}
