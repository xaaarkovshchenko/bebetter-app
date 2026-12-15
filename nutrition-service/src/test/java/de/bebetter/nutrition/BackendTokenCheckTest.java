package de.bebetter.nutrition;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import de.bebetter.nutrition.profile.BackendTokenCheck;
import java.time.Clock;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** Token-Prüfung beim Haupt-Backend: gültig, abgemeldet, zwischengespeichert. */
class BackendTokenCheckTest {


    private static Jwt jwt(String id) {
        Instant now = Instant.now();
        return Jwt.withTokenValue("token-" + id).header("alg", "HS256").jti(id).subject("7")
                .issuedAt(now).expiresAt(now.plusSeconds(600)).build();
    }

    @Test
    void validTokenIsAskedOnceAndThenCached() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://backend.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(ExpectedCount.once(), requestTo("http://backend.test/auth/check"))
                .andExpect(header("Authorization", "Bearer token-a"))
                .andRespond(withSuccess("{\"message\":\"Token is valid.\"}", MediaType.APPLICATION_JSON));
        BackendTokenCheck check = new BackendTokenCheck(builder.build(), Clock.systemUTC());
        assertTrue(check.isActive(jwt("a")));
        assertTrue(check.isActive(jwt("a")));   // aus dem Zwischenspeicher
        server.verify();
    }

    @Test
    void loggedOutTokenIsRejected() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://backend.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://backend.test/auth/check"))
                .andRespond(withBadRequest().body("{\"message\":\"Token is wrong.\"}").contentType(MediaType.APPLICATION_JSON));
        assertFalse(new BackendTokenCheck(builder.build(), Clock.systemUTC()).isActive(jwt("b")));
        server.verify();
    }
}
