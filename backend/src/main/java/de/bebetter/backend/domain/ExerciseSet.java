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
import java.math.BigDecimal;

/** Ein einzeln eingetragener Satz eines Trainingsergebnisses (Nummer ab 1). */
@Entity
@Table(name = "trainingssatz")
public class ExerciseSet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ergebnis_id", nullable = false)
    private ExerciseResult result;

    @Column(name = "satz_nr", nullable = false)
    private int number;

    // null bei Körpergewichtsübungen
    @Column(name = "gewicht_kg", precision = 6, scale = 2)
    private BigDecimal weightKg;

    @Column(name = "wiederholungen", nullable = false)
    private int reps;

    protected ExerciseSet() {}

    ExerciseSet(ExerciseResult result, int number, BigDecimal weightKg, int reps) {
        this.result = result;
        this.number = number;
        this.weightKg = weightKg;
        this.reps = reps;
    }

    public Long getId() { return id; }
    public int getNumber() { return number; }
    public BigDecimal getWeightKg() { return weightKg; }
    public int getReps() { return reps; }
}
