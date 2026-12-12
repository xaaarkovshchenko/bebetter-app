package de.bebetter.backend.repository;

import de.bebetter.backend.domain.ExerciseResult;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExerciseResultRepository extends JpaRepository<ExerciseResult, Long> {

    Optional<ExerciseResult> findByPlanExerciseId(Long planExerciseId);

    List<ExerciseResult> findByPlanExerciseIdIn(Collection<Long> planExerciseIds);

    /** Verlauf in Eingabereihenfolge (Trainingsdatum, dann Anlage). */
    List<ExerciseResult> findByUserIdAndExerciseIdOrderByTrainingDateAscIdAsc(Long userId,
                                                                             String exerciseId);

    /** Alle Ergebnisse zu mehreren Übungen, älteste zuerst (für „Letztes Mal“). */
    List<ExerciseResult> findByUserIdAndExerciseIdInOrderByTrainingDateAscIdAsc(Long userId,
                                                                               Collection<String> exerciseIds);

    @Query("select distinct r.exerciseId from ExerciseResult r where r.userId = :user")
    List<String> findExerciseIds(@Param("user") Long userId);
}
