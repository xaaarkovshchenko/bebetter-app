package de.bebetter.backend.repository;

import de.bebetter.backend.domain.ExerciseStanding;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExerciseStandingRepository extends JpaRepository<ExerciseStanding, Long> {

    Optional<ExerciseStanding> findByUserIdAndExerciseId(Long userId, String exerciseId);

    List<ExerciseStanding> findByUserId(Long userId);
}
