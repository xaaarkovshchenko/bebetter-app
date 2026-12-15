package de.bebetter.backend.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.hibernate.annotations.BatchSize;

/**
 * Bestes tatsächlich erreichtes Satzergebnis einer Planübung (Gewicht und Wiederholungen aus
 * demselben Satz). Genau ein Ergebnis pro Planübung; erneutes Speichern ändert dieselbe Zeile.
 * Optional zusätzlich alle Sätze einzeln ({@link #getSets()}, leer = nur der beste Satz bekannt).
 */
@Entity
@Table(name = "trainingsergebnis")
public class ExerciseResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "nutzer_id", nullable = false)
    private Long userId;

    @Column(name = "uebung_id", nullable = false, length = 40)
    private String exerciseId;

    @Column(name = "plan_uebung_id", nullable = false, unique = true)
    private Long planExerciseId;

    @Column(name = "trainingsdatum", nullable = false)
    private LocalDate trainingDate;

    // null bei Körpergewichtsübungen
    @Column(name = "gewicht_kg", precision = 6, scale = 2)
    private BigDecimal weightKg;

    @Column(name = "wiederholungen", nullable = false)
    private int reps;

    @Column(name = "vorgabe_geschafft", nullable = false)
    private boolean targetMet;

    @Column(name = "obergrenze_alle_saetze", nullable = false)
    private boolean allSetsTop;

    @Column(name = "erstellt_am", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "aktualisiert_am", nullable = false)
    private OffsetDateTime updatedAt;

    // Einzeln eingetragene Sätze; leer, wenn nur der beste Satz eingetragen wurde
    @OneToMany(mappedBy = "result", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("number ASC")
    @BatchSize(size = 50)
    private List<ExerciseSet> sets = new ArrayList<>();

    protected ExerciseResult() {}

    public ExerciseResult(Long userId, String exerciseId, Long planExerciseId,
                          OffsetDateTime now) {
        this.userId = userId;
        this.exerciseId = exerciseId;
        this.planExerciseId = planExerciseId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(LocalDate trainingDate, BigDecimal weightKg, int reps, boolean targetMet,
                       boolean allSetsTop, OffsetDateTime now) {
        this.trainingDate = trainingDate;
        this.weightKg = weightKg;
        this.reps = reps;
        this.targetMet = targetMet;
        this.allSetsTop = allSetsTop;
        this.updatedAt = now;
    }

    /** Sätze ersetzen (leere Liste = nur der beste Satz). Jeder Eintrag: {Gewicht, Wdh}. */
    public void replaceSets(List<SetValue> values) {
        sets.clear();
        for (int i = 0; i < values.size(); i++) {
            var v = values.get(i);
            sets.add(new ExerciseSet(this, i + 1, v.weightKg(), v.reps()));
        }
    }

    /** Werte eines Satzes vor dem Speichern. */
    public record SetValue(BigDecimal weightKg, int reps) {}

    public List<ExerciseSet> getSets() { return Collections.unmodifiableList(sets); }
    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getExerciseId() { return exerciseId; }
    public Long getPlanExerciseId() { return planExerciseId; }
    public LocalDate getTrainingDate() { return trainingDate; }
    public BigDecimal getWeightKg() { return weightKg; }
    public int getReps() { return reps; }
    public boolean isTargetMet() { return targetMet; }
    public boolean isAllSetsTop() { return allSetsTop; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}
