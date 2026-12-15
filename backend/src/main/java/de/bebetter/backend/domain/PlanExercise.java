package de.bebetter.backend.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
// KI-Log Nr. 12, 15
/** Gespeicherte Vorgabe einer Übung in einer Einheit (PDF: PlanUebung). */
@Entity
@Table(name = "plan_uebung")
public class PlanExercise {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "einheit_id")
    private TrainingSession session;

    @Column(name = "position_nr", nullable = false)
    private int position;

    @Column(name = "exercise_id", nullable = false, length = 40)
    private String exerciseId;

    @Column(name = "koerperteil", nullable = false, length = 20)
    private String bodyPart;

    @Column(name = "saetze", nullable = false)
    private int sets;

    @Column(name = "wiederholungen", nullable = false, length = 10)
    private String reps;

    // null = Körpergewicht ohne Zusatzgewicht
    @Column(name = "gewicht_kg", precision = 6, scale = 2)
    private BigDecimal weightKg;

    // Konkretes Wiederholungsziel innerhalb des Bereichs (null bei Plänen vor V8)
    @Column(name = "wiederholungsziel")
    private Integer repTarget;

    // Vom Nutzer zusätzlich zur Einheit hinzugefügt (kann wieder entfernt werden)
    @Column(name = "zusaetzlich", nullable = false)
    private boolean extra;

    // Sprint 4: höchstens eine Markierung pro Planübung
    @OneToOne(mappedBy = "planExercise", cascade = CascadeType.ALL, orphanRemoval = true)
    private ExerciseMark mark;

    protected PlanExercise() {}

    public PlanExercise(int position, String exerciseId, String bodyPart, int sets,
                        String reps, BigDecimal weightKg) {
        this.position = position;
        this.exerciseId = exerciseId;
        this.bodyPart = bodyPart;
        this.sets = sets;
        this.reps = reps;
        this.weightKg = weightKg;
    }

    public PlanExercise(int position, String exerciseId, String bodyPart, int sets,
                        String reps, BigDecimal weightKg, Integer repTarget) {
        this(position, exerciseId, bodyPart, sets, reps, weightKg);
        this.repTarget = repTarget;
    }

    /** Übung tauschen (Alternative derselben Muskelgruppe) – nur ohne Eintrag erlaubt. */
    public void replace(String exerciseId, BigDecimal weightKg, Integer repTarget) {
        this.exerciseId = exerciseId;
        this.weightKg = weightKg;
        this.repTarget = repTarget;
    }

    public ExerciseMark getMark() { return mark; }

    public void setMark(ExerciseMark mark) {
        this.mark = mark;
        mark.setPlanExercise(this);
    }

    public Long getId() { return id; }
    public TrainingSession getSession() { return session; }
    void setSession(TrainingSession session) { this.session = session; }
    public int getPosition() { return position; }
    public String getExerciseId() { return exerciseId; }
    public String getBodyPart() { return bodyPart; }
    public int getSets() { return sets; }
    public String getReps() { return reps; }
    public BigDecimal getWeightKg() { return weightKg; }
    public Integer getRepTarget() { return repTarget; }
    public boolean isBodyweight() { return weightKg == null; }
    public boolean isExtra() { return extra; }
    public void markExtra() { this.extra = true; }
}