package de.bebetter.backend.service;

import de.bebetter.backend.catalog.CatalogEntry;
import de.bebetter.backend.catalog.ExerciseCatalog;
import de.bebetter.backend.dto.RecordResponse;
import de.bebetter.backend.dto.ResultDto;
import de.bebetter.backend.media.ExerciseMedia;
import de.bebetter.backend.repository.ExerciseStandingRepository;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Liste der persönlichen Bestleistungen je Übung. */
@Service
public class RecordService {

    private final ExerciseStandingRepository standings;
    private final ExerciseCatalog catalog;
    private final ExerciseMedia media;
    private final JdbcTemplate jdbc;

    public RecordService(ExerciseStandingRepository standings, ExerciseCatalog catalog,
                         ExerciseMedia media, JdbcTemplate jdbc) {
        this.standings = standings;
        this.catalog = catalog;
        this.media = media;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<RecordResponse> list(Long userId) {
        Map<String, Integer> counts = new HashMap<>();
        jdbc.query("select uebung_id, count(*) from trainingsergebnis where nutzer_id = ? group by uebung_id",
                rs -> { counts.put(rs.getString(1), rs.getInt(2)); }, userId);
        return standings.findByUserId(userId).stream()
                .map(s -> {
                    var entry = catalog.find(s.getExerciseId());
                    return new RecordResponse(s.getExerciseId(),
                            entry.map(CatalogEntry::name).orElse(null),
                            entry.map(CatalogEntry::muscleGroup).orElse(null),
                            entry.map(e -> e.loadType().name()).orElse(null),
                            ResultDto.of(s.getBest()), ResultDto.of(s.getLast()),
                            media.gifUrl(s.getExerciseId()), counts.getOrDefault(s.getExerciseId(), 0));
                })
                .sorted(Comparator.comparing((RecordResponse r) ->
                                r.muscleGroup() == null ? "~" : r.muscleGroup())
                        .thenComparing(r -> r.name() == null ? r.exerciseId() : r.name()))
                .toList();
    }
}
