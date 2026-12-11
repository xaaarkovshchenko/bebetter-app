package de.bebetter.backend.service;

import de.bebetter.backend.catalog.CatalogEntry;
import de.bebetter.backend.catalog.ExerciseCatalog;
import de.bebetter.backend.dto.RecordResponse;
import de.bebetter.backend.dto.ResultDto;
import de.bebetter.backend.repository.ExerciseStandingRepository;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Liste der persönlichen Bestleistungen je Übung. */
@Service
public class RecordService {

    private final ExerciseStandingRepository standings;
    private final ExerciseCatalog catalog;

    public RecordService(ExerciseStandingRepository standings, ExerciseCatalog catalog) {
        this.standings = standings;
        this.catalog = catalog;
    }

    @Transactional(readOnly = true)
    public List<RecordResponse> list(Long userId) {
        return standings.findByUserId(userId).stream()
                .map(s -> {
                    var entry = catalog.find(s.getExerciseId());
                    return new RecordResponse(s.getExerciseId(),
                            entry.map(CatalogEntry::name).orElse(null),
                            entry.map(CatalogEntry::muscleGroup).orElse(null),
                            entry.map(e -> e.loadType().name()).orElse(null),
                            ResultDto.of(s.getBest()), ResultDto.of(s.getLast()));
                })
                .sorted(Comparator.comparing((RecordResponse r) ->
                                r.muscleGroup() == null ? "~" : r.muscleGroup())
                        .thenComparing(r -> r.name() == null ? r.exerciseId() : r.name()))
                .toList();
    }
}
