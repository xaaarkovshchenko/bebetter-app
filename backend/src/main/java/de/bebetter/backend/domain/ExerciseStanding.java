package de.bebetter.backend.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Je Nutzer und Übung: zuletzt eingetragenes Ergebnis und persönliche Bestleistung. */
@Entity
@Table(name = "uebung_stand")
public class ExerciseStanding {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "nutzer_id", nullable = false)
    private Long userId;

    @Column(name = "uebung_id", nullable = false, length = 40)
    private String exerciseId;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "letztes_ergebnis_id")
    private ExerciseResult last;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "bestes_ergebnis_id")
    private ExerciseResult best;

    protected ExerciseStanding() {}

    public ExerciseStanding(Long userId, String exerciseId) {
        this.userId = userId;
        this.exerciseId = exerciseId;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getExerciseId() { return exerciseId; }
    public ExerciseResult getLast() { return last; }
    public void setLast(ExerciseResult last) { this.last = last; }
    public ExerciseResult getBest() { return best; }
    public void setBest(ExerciseResult best) { this.best = best; }
}
