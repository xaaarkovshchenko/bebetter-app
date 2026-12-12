package de.bebetter.nutrition.profile;

import com.fasterxml.jackson.databind.JsonNode;
import de.bebetter.nutrition.config.NutritionProperties;
import de.bebetter.nutrition.web.ApiException;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Liest das Profil des angemeldeten Nutzers beim Haupt-Backend (GET /profile) und reicht
 * dafür das Token des Nutzers weiter. So sieht der Dienst nur die Daten dieses einen Nutzers.
 */
@Component
public class ProfileClient {

    private final RestClient client;

    public ProfileClient(RestClient.Builder builder, NutritionProperties props) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(8));
        this.client = builder.baseUrl(props.backendUrl()).requestFactory(factory).build();
    }

    public TrainingProfile load(String bearerToken) {
        JsonNode body;
        try {
            body = client.get().uri("/profile")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 404)
                throw new ApiException(HttpStatus.CONFLICT, "Please complete your profile first.");
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Your profile could not be loaded. Please try again.");
        } catch (RestClientException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Your profile could not be loaded. Please try again.");
        }
        return parse(body);
    }

    static TrainingProfile parse(JsonNode body) {
        JsonNode personal = body == null ? null : body.path("personal");
        JsonNode training = body == null ? null : body.path("training");
        if (personal == null || personal.isMissingNode() || !personal.hasNonNull("age")
                || !personal.hasNonNull("weight") || !training.hasNonNull("goal"))
            throw new ApiException(HttpStatus.CONFLICT, "Please complete your profile first.");
        return new TrainingProfile(
                personal.path("age").asInt(),
                personal.path("gender").asText("diverse"),
                personal.path("height").asInt(),
                personal.path("weight").decimalValue(),
                training.path("goal").asText(),
                training.path("trainingDays").size());
    }
}
