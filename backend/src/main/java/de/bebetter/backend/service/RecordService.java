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
        Map<String, ResultDto> heaviest = new HashMap<>();
        // Anzahl Trainings und schwerster Satz je Übung (gleiches Gewicht: mehr Wiederholungen,
        // dann der frühere Tag). Unterstützte Übungen: weniger Unterstützung ist besser.
        jdbc.query("""
                select uebung_id, gewicht_kg, wiederholungen, vorgabe_geschafft, obergrenze_alle_saetze,
                       trainingsdatum
                from trainingsergebnis where nutzer_id = ?
                order by trainingsdatum, id""", rs -> {
            String id = rs.getString(1);
            counts.merge(id, 1, Integer::sum);
            var r = new ResultDto(rs.getBigDecimal(2), rs.getInt(3), rs.getBoolean(4), rs.getBoolean(5),
                    rs.getDate(6).toLocalDate());
            boolean assisted = catalog.find(id).map(e -> "ASSISTED".equals(e.loadType().name())).orElse(false);
            heaviest.merge(id, r, (old, neu) -> heavier(neu, old, assisted) ? neu : old);
        }, userId);
        return standings.findByUserId(userId).stream()
                .map(s -> {
                    var entry = catalog.find(s.getExerciseId());
                    return new RecordResponse(s.getExerciseId(),
                            entry.map(CatalogEntry::name).orElse(null),
                            entry.map(CatalogEntry::muscleGroup).orElse(null),
                            entry.map(e -> e.loadType().name()).orElse(null),
                            ResultDto.of(s.getBest()), heaviest.get(s.getExerciseId()),
                            ResultDto.of(s.getLast()),
                            media.gifUrl(s.getExerciseId()), counts.getOrDefault(s.getExerciseId(), 0));
                })
                .sorted(Comparator.comparing((RecordResponse r) ->
                                r.muscleGroup() == null ? "~" : r.muscleGroup())
                        .thenComparing(r -> r.name() == null ? r.exerciseId() : r.name()))
                .toList();
    }

    /** true, wenn a schwerer ist als b (bei Unterstützung: weniger Kilo). */
    static boolean heavier(ResultDto a, ResultDto b, boolean assisted) {
        double wa = a.weight() == null ? 0 : a.weight().doubleValue();
        double wb = b.weight() == null ? 0 : b.weight().doubleValue();
        if (wa != wb) return assisted ? wa < wb : wa > wb;
        return a.reps() > b.reps();
    }
}
