package de.bebetter.backend.photos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;

/** Prüft die Pexels-Anbindung gegen einen kleinen lokalen Testserver (kein echter Key nötig). */
class PexelsPhotoSearchTest {

    private static final String BODY = """
            {"photos":[{"id":1,"width":800,"height":600,"alt":"Salad bowl","avg_color":"#88AA55",
              "url":"https://www.pexels.com/photo/1/","photographer":"Jane Doe",
              "photographer_url":"https://www.pexels.com/@jane",
              "src":{"small":"https://images.pexels.com/1-s.jpg","medium":"https://images.pexels.com/1-m.jpg",
                     "large":"https://images.pexels.com/1-l.jpg"}}]}""";

    private HttpServer server;
    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicReference<String> auth = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String remaining = "199";
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-14T12:00:00Z"));

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/search", exchange -> {
            calls.incrementAndGet();
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] bytes = (status == 200 ? BODY : "{}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.getResponseHeaders().add("X-Ratelimit-Remaining", remaining);
            exchange.getResponseHeaders().add("X-Ratelimit-Reset",
                    String.valueOf(clock.instant().plusSeconds(3600).getEpochSecond()));
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private PexelsPhotoSearch search(String key, int limit) {
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
        return new PexelsPhotoSearch(RestClient.builder(), clock, key, url, limit);
    }

    @Test
    void mapsPhotosWithAttributionAndSendsKeyHeader() {
        PhotoResponse result = search("test-key", 150).search("  Healthy   Salad ", 5, "landscape");
        assertEquals("test-key", auth.get());
        assertEquals("healthy salad", result.query());
        assertEquals(1, result.photos().size());
        var photo = result.photos().get(0);
        assertEquals("Jane Doe", photo.photographer());
        assertEquals("https://www.pexels.com/@jane", photo.photographerUrl());
        assertEquals("https://www.pexels.com/photo/1/", photo.pexelsUrl());
        assertEquals("https://images.pexels.com/1-m.jpg", photo.medium());
        assertEquals("https://www.pexels.com", result.providerUrl());
    }

    @Test
    void cachesSameSearchFor24Hours() {
        var s = search("k", 150);
        s.search("salad", 5, null);
        s.search("SALAD ", 5, null);
        assertEquals(1, calls.get());
        clock.now = clock.now.plusSeconds(24 * 3600 + 1);
        s.search("salad", 5, null);
        assertEquals(2, calls.get());
    }

    @Test
    void missingKeyGives503WithoutCallingPexels() {
        var ex = assertThrows(PhotoSearchException.class, () -> search("  ", 150).search("salad", 5, null));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
        assertTrue(ex.getMessage().contains("PEXELS_API_KEY"));
        assertEquals(0, calls.get());
    }

    @Test
    void validatesInput() {
        var s = search("k", 150);
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(PhotoSearchException.class, () -> s.search(" ", 5, null)).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(PhotoSearchException.class, () -> s.search("a".repeat(81), 5, null)).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(PhotoSearchException.class, () -> s.search("salad", 5, "round")).getStatus());
    }

    @Test
    void ownHourlyLimitStopsCalls() {
        var s = search("k", 2);
        s.search("a", 5, null);
        s.search("b", 5, null);
        assertEquals(HttpStatus.TOO_MANY_REQUESTS,
                assertThrows(PhotoSearchException.class, () -> s.search("c", 5, null)).getStatus());
        assertEquals(2, calls.get());
        clock.now = clock.now.plusSeconds(3601);
        s.search("c", 5, null);
        assertEquals(3, calls.get());
    }

    @Test
    void respectsPexelsRemainingZeroAnd429() {
        var s = search("k", 150);
        remaining = "0";
        s.search("a", 5, null);
        assertThrows(PhotoSearchException.class, () -> s.search("b", 5, null));
        assertEquals(1, calls.get());

        var t = search("k", 150);
        remaining = "10";
        status = 429;
        assertEquals(HttpStatus.TOO_MANY_REQUESTS,
                assertThrows(PhotoSearchException.class, () -> t.search("a", 5, null)).getStatus());
        status = 200;
        assertThrows(PhotoSearchException.class, () -> t.search("b", 5, null));
    }

    @Test
    void rejectedKeyGives503() {
        status = 401;
        var ex = assertThrows(PhotoSearchException.class, () -> search("bad", 150).search("a", 5, null));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
    }

    private static final class MutableClock extends Clock {
        volatile Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
