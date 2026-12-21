package de.bebetter.backend.service;

import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringBootVersion;
import org.springframework.boot.info.BuildProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Systemstatus für den Admin: Datenbank, Ernährungsdienst, KI, Version und Laufzeit. Nur Lesen, keine Geheimnisse. */
@Service
public class SystemStatusService {

    public record Status(boolean dbOk, long dbMillis, String migration,
                         boolean nutritionOk, long nutritionMillis,
                         boolean aiOk, String aiModel, boolean aiFake,
                         boolean translationKey, boolean telegram,
                         String buildTime, String commit, String springBoot, String java,
                         Duration uptime, long heapUsedMb, long heapMaxMb) {}

    private final JdbcTemplate jdbc;
    private final NutritionAdminClient nutrition;
    private final ObjectProvider<BuildProperties> build;
    private final boolean geminiKey;
    private final boolean telegram;
    private final String commit;

    public SystemStatusService(JdbcTemplate jdbc, NutritionAdminClient nutrition, ObjectProvider<BuildProperties> build,
                               @Value("${GEMINI_API_KEY:}") String geminiKey,
                               @Value("${telegram.bot-token:}") String botToken,
                               @Value("${HEROKU_SLUG_COMMIT:${SOURCE_VERSION:}}") String commit) {
        this.jdbc = jdbc;
        this.nutrition = nutrition;
        this.build = build;
        this.geminiKey = !geminiKey.isBlank();
        this.telegram = !botToken.isBlank();
        this.commit = commit.isBlank() ? null : commit.substring(0, Math.min(7, commit.length()));
    }

    public Status status() {
        long t0 = System.nanoTime();
        boolean dbOk = false;
        String migration = null;
        try {
            migration = jdbc.query("select version from flyway_schema_history where success order by installed_rank desc limit 1",
                    (rs, i) -> rs.getString(1)).stream().findFirst().orElse(null);
            dbOk = true;
        } catch (RuntimeException ignored) {
            // Datenbank nicht erreichbar: Status bleibt rot
        }
        long dbMillis = (System.nanoTime() - t0) / 1_000_000;

        Optional<Long> health = nutrition.health();
        var stats = health.isPresent() ? nutrition.stats() : Optional.<NutritionAdminClient.Stats>empty();
        String model = stats.map(NutritionAdminClient.Stats::model).orElse(null);
        boolean fake = model != null && model.startsWith("fake");

        var heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        BuildProperties props = build.getIfAvailable();
        Instant started = Instant.ofEpochMilli(ManagementFactory.getRuntimeMXBean().getStartTime());
        return new Status(dbOk, dbMillis, migration,
                health.isPresent(), health.orElse(0L),
                model != null && !fake, model, fake,
                geminiKey, telegram,
                props == null ? null : props.getTime().toString(), commit,
                SpringBootVersion.getVersion(), System.getProperty("java.version"),
                Duration.between(started, Instant.now()),
                heap.getUsed() / 1_048_576, heap.getMax() / 1_048_576);
    }
}
