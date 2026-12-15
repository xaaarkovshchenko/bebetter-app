package de.bebetter.backend.service;

import de.bebetter.backend.catalog.CatalogEntry;
import de.bebetter.backend.catalog.ExerciseCatalog;
import de.bebetter.backend.dto.CalorieDay;
import de.bebetter.backend.dto.ExerciseHistoryResponse;
import de.bebetter.backend.dto.ProgressResponse;
import de.bebetter.backend.dto.RecordResponse;
import de.bebetter.backend.dto.TrainingSummaryResponse;
import de.bebetter.backend.dto.ResultDto;
import de.bebetter.backend.media.ExerciseMedia;
import de.bebetter.backend.repository.ExerciseStandingRepository;
import de.bebetter.backend.rules.CalorieEstimate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.TreeMap;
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
    private final UserTime time;

    public RecordService(ExerciseStandingRepository standings, ExerciseCatalog catalog,
                         ExerciseMedia media, JdbcTemplate jdbc, UserTime time) {
        this.standings = standings;
        this.catalog = catalog;
        this.media = media;
        this.jdbc = jdbc;
        this.time = time;
    }

    @Transactional(readOnly = true)
    public List<RecordResponse> list(Long userId) {
        Map<String, Integer> counts = new HashMap<>();
        Map<String, ResultDto> heaviest = new HashMap<>();
        // Anzahl Trainings und schwerster Satz je Übung (gleiches Gewicht: mehr Wiederholungen,
        // dann der frühere Tag). Unterstützte Übungen: weniger Unterstützung ist besser.
        // Einzeln eingetragene Sätze zählen mit: der schwerste Satz kann ein anderer als der beste sein.
        jdbc.query("""
                select uebung_id, gewicht_kg, wiederholungen, vorgabe_geschafft, obergrenze_alle_saetze,
                       trainingsdatum, id, 0 as quelle
                from trainingsergebnis where nutzer_id = ?
                union all
                select r.uebung_id, s.gewicht_kg, s.wiederholungen, r.vorgabe_geschafft,
                       r.obergrenze_alle_saetze, r.trainingsdatum, r.id, 1 as quelle
                from trainingssatz s join trainingsergebnis r on r.id = s.ergebnis_id
                where r.nutzer_id = ?
                order by trainingsdatum, id, quelle""", rs -> {
            String id = rs.getString(1);
            if (rs.getInt(8) == 0) counts.merge(id, 1, Integer::sum);
            var r = new ResultDto(rs.getBigDecimal(2), rs.getInt(3), rs.getBoolean(4), rs.getBoolean(5),
                    rs.getDate(6).toLocalDate(), null);
            boolean assisted = catalog.find(id).map(e -> "ASSISTED".equals(e.loadType().name())).orElse(false);
            heaviest.merge(id, r, (old, neu) -> heavier(neu, old, assisted) ? neu : old);
        }, userId, userId);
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

    /** Einzeln eingetragene Sätze je Ergebnis (Anzahl, Summe Wdh., Summe Gewicht × Wdh.), Alias s. */
    private static final String LOGGED_SETS = """
            left join (select ergebnis_id, count(*) as anzahl, sum(wiederholungen) as wdh,
                              sum(coalesce(gewicht_kg, 0) * wiederholungen) as volumen
                       from trainingssatz group by ergebnis_id) s on s.ergebnis_id = r.id
            """;

    /** true, wenn a schwerer ist als b (bei Unterstützung: weniger Kilo). */
    static boolean heavier(ResultDto a, ResultDto b, boolean assisted) {
        double wa = a.weight() == null ? 0 : a.weight().doubleValue();
        double wb = b.weight() == null ? 0 : b.weight().doubleValue();
        if (wa != wb) return assisted ? wa < wb : wa > wb;
        return a.reps() > b.reps();
    }

    /** Wochenverlauf der letzten {@code weeks} Wochen inklusive der laufenden (2 bis 26). */
    @Transactional(readOnly = true)
    public ProgressResponse progress(Long userId, int weeks) {
        int count = Math.max(2, Math.min(26, weeks));
        LocalDate today = time.today(userId);
        LocalDate current = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate first = current.minusWeeks(count - 1);
        LocalDate end = current.plusDays(6);

        Map<LocalDate, Integer> planned = new HashMap<>();
        jdbc.query("""
                select p.wochen_start, count(e.id) from trainingsplan p
                join einheit e on e.plan_id = p.id
                where p.nutzer_id = ? and p.wochen_start between ? and ?
                group by p.wochen_start""",
                rs -> { planned.put(rs.getDate(1).toLocalDate(), rs.getInt(2)); }, userId, first, current);

        Map<LocalDate, java.util.Set<LocalDate>> days = new HashMap<>();
        // je Übung und Woche der beste Wert nach Gewicht × (1 + Wdh ÷ 30)
        Map<String, TreeMap<LocalDate, BigDecimal>> best = new LinkedHashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        jdbc.query("""
                select uebung_id, trainingsdatum, gewicht_kg, wiederholungen from trainingsergebnis
                where nutzer_id = ? and trainingsdatum between ? and ?
                order by trainingsdatum, id""", rs -> {
            LocalDate date = rs.getDate(2).toLocalDate();
            LocalDate week = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            days.computeIfAbsent(week, w -> new java.util.HashSet<>()).add(date);
            String id = rs.getString(1);
            BigDecimal kg = rs.getBigDecimal(3);
            boolean weighted = kg != null && kg.signum() > 0 && catalog.find(id)
                    .map(e -> e.loadType().name()).map(t -> !t.equals("ASSISTED") && !t.equals("BODYWEIGHT"))
                    .orElse(false);
            if (!weighted) return;
            BigDecimal value = kg.multiply(BigDecimal.ONE.add(BigDecimal.valueOf(rs.getInt(4))
                    .divide(BigDecimal.valueOf(30), 6, RoundingMode.HALF_UP))).setScale(1, RoundingMode.HALF_UP);
            counts.merge(id, 1, Integer::sum);
            best.computeIfAbsent(id, k -> new TreeMap<>()).merge(week, value, BigDecimal::max);
        }, userId, first, end);

        List<ProgressResponse.Week> list = new ArrayList<>();
        for (LocalDate w = first; !w.isAfter(current); w = w.plusWeeks(1)) {
            list.add(new ProgressResponse.Week(w, planned.getOrDefault(w, 0),
                    days.getOrDefault(w, java.util.Set.of()).size()));
        }

        int streak = currentStreak(userId, current);

        java.util.Set<LocalDate> trainedDates = new java.util.TreeSet<>();
        days.values().forEach(trainedDates::addAll);
        List<ProgressResponse.MuscleSets> muscleSets = muscleSets(userId, current);

        List<ProgressResponse.Strength> strength = best.entrySet().stream()
                .filter(e -> e.getValue().size() >= 2)
                .sorted(Comparator.comparing((Map.Entry<String, TreeMap<LocalDate, BigDecimal>> e) ->
                        -counts.getOrDefault(e.getKey(), 0)).thenComparing(Map.Entry::getKey))
                .limit(3)
                .map(e -> new ProgressResponse.Strength(e.getKey(),
                        catalog.find(e.getKey()).map(CatalogEntry::name).orElse(e.getKey()),
                        e.getValue().entrySet().stream()
                                .map(p -> new ProgressResponse.Point(p.getKey(), p.getValue())).toList()))
                .toList();
        return new ProgressResponse(today, list, streak, strength, List.copyOf(trainedDates), muscleSets);
    }

    /** Geplante Einheiten und Trainingstage je Woche seit der ersten Planwoche (für Serien, ganze Historie). */
    private record WeekCounts(Map<LocalDate, Integer> planned, Map<LocalDate, Integer> trained) {}

    private WeekCounts weekCounts(Long userId, LocalDate current) {
        Map<LocalDate, Integer> planned = new TreeMap<>();
        jdbc.query("""
                select p.wochen_start, count(e.id) from trainingsplan p
                join einheit e on e.plan_id = p.id
                where p.nutzer_id = ? and p.wochen_start <= ?
                group by p.wochen_start""",
                rs -> { planned.put(rs.getDate(1).toLocalDate(), rs.getInt(2)); }, userId, current);
        java.util.Set<LocalDate> days = new java.util.TreeSet<>();
        jdbc.query("select distinct trainingsdatum from trainingsergebnis where nutzer_id = ? and trainingsdatum <= ?",
                rs -> { days.add(rs.getDate(1).toLocalDate()); }, userId, current.plusDays(6));
        Map<LocalDate, Integer> trained = new HashMap<>();
        for (LocalDate d : days)
            trained.merge(d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), 1, Integer::sum);
        return new WeekCounts(planned, trained);
    }

    /** Aktuelle Serie: volle Wochen rückwärts von der letzten abgeschlossenen; die laufende zählt nur, wenn sie voll ist. */
    private int currentStreak(Long userId, LocalDate current) {
        WeekCounts c = weekCounts(userId, current);
        if (c.planned().isEmpty()) return 0;
        LocalDate firstWeek = ((TreeMap<LocalDate, Integer>) c.planned()).firstKey();
        int streak = 0;
        for (LocalDate w = current; !w.isBefore(firstWeek); w = w.minusWeeks(1)) {
            int p = c.planned().getOrDefault(w, 0);
            boolean full = p > 0 && c.trained().getOrDefault(w, 0) >= p;
            if (w.equals(current) && !full) continue;
            if (!full) break;
            streak++;
        }
        return streak;
    }

    private static final Map<String, String> CATEGORY_OF = Map.of(
            "chest", "chest", "back", "back", "quads", "legs", "glutes_hamstrings", "legs",
            "shoulders", "shoulders", "biceps", "arms", "triceps", "arms", "core", "core");

    /** Sätze je Muskelbereich der letzten 4 Wochen, gezählt wie die Karte "Muskelgruppen" auf der Startseite. */
    private List<ProgressResponse.MuscleSets> muscleSets(Long userId, LocalDate current) {
        LocalDate first = current.minusWeeks(3);
        Map<String, int[]> sums = new LinkedHashMap<>();
        for (String c : List.of("chest", "back", "legs", "shoulders", "arms", "core")) sums.put(c, new int[2]);
        jdbc.query("""
                select pu.exercise_id, pu.saetze, (m.id is not null and not m.automatisch)
                from plan_uebung pu
                join einheit e on e.id = pu.einheit_id
                join trainingsplan p on p.id = e.plan_id
                left join markierung m on m.plan_uebung_id = pu.id
                where p.nutzer_id = ? and p.wochen_start between ? and ?""", rs -> {
            String category = catalog.find(rs.getString(1)).map(CatalogEntry::muscleGroup).map(CATEGORY_OF::get).orElse(null);
            if (category == null) return;
            int sets = rs.getInt(2);
            sums.get(category)[1] += sets;
            if (rs.getBoolean(3)) sums.get(category)[0] += sets;
        }, userId, first, current);
        return sums.entrySet().stream()
                .map(e -> new ProgressResponse.MuscleSets(e.getKey(), e.getValue()[0], e.getValue()[1])).toList();
    }

    /** true bei Übungen, deren Fortschritt sich am Gewicht ablesen lässt. */
    private boolean weighted(String exerciseId) {
        return catalog.find(exerciseId).map(e -> e.loadType().name())
                .map(t -> !t.equals("ASSISTED") && !t.equals("BODYWEIGHT")).orElse(false);
    }

    private BigDecimal bodyKg(Long userId) {
        var list = jdbc.queryForList("select gewicht_kg from profil where nutzer_id = ?", BigDecimal.class, userId);
        return list.isEmpty() ? null : list.get(0);
    }

    private String muscleGroup(String exerciseId) {
        return catalog.find(exerciseId).map(CatalogEntry::muscleGroup).orElse(null);
    }

    /** Verlauf einer Übung der letzten {@code weeks} Wochen (1 bis 52) für das Statistik-Fenster. */
    @Transactional(readOnly = true)
    public ExerciseHistoryResponse history(Long userId, String exerciseId, int weeks) {
        int count = Math.max(1, Math.min(52, weeks));
        LocalDate today = time.today(userId);
        LocalDate from = today.minusWeeks(count);
        BigDecimal kg = bodyKg(userId);
        boolean weighted = weighted(exerciseId);
        String group = muscleGroup(exerciseId);
        // Einzeln eingetragene Sätze je Ergebnis
        Map<Long, List<ResultDto.SetDto>> setsByResult = new HashMap<>();
        jdbc.query("""
                select s.ergebnis_id, s.satz_nr, s.gewicht_kg, s.wiederholungen
                from trainingssatz s join trainingsergebnis r on r.id = s.ergebnis_id
                where r.nutzer_id = ? and r.uebung_id = ? and r.trainingsdatum between ? and ?
                order by s.ergebnis_id, s.satz_nr""", rs -> {
            setsByResult.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>())
                    .add(new ResultDto.SetDto(rs.getInt(2), rs.getBigDecimal(3), rs.getInt(4)));
        }, userId, exerciseId, from, today);
        List<ExerciseHistoryResponse.Point> points = new ArrayList<>();
        jdbc.query("""
                select r.trainingsdatum, r.gewicht_kg, r.wiederholungen, p.saetze, r.vorgabe_geschafft, r.id
                from trainingsergebnis r join plan_uebung p on p.id = r.plan_uebung_id
                where r.nutzer_id = ? and r.uebung_id = ? and r.trainingsdatum between ? and ?
                order by r.trainingsdatum, r.id""", rs -> {
            BigDecimal w = rs.getBigDecimal(2);
            int reps = rs.getInt(3);
            List<ResultDto.SetDto> logged = setsByResult.getOrDefault(rs.getLong(6), List.of());
            // eingetragene Sätze statt geplanter Satzzahl, wenn einzeln erfasst
            int sets = logged.isEmpty() ? rs.getInt(4) : logged.size();
            int loggedReps = logged.stream().mapToInt(ResultDto.SetDto::reps).sum();
            BigDecimal value = weighted && w != null && w.signum() > 0
                    ? w.multiply(BigDecimal.ONE.add(BigDecimal.valueOf(reps)
                            .divide(BigDecimal.valueOf(30), 6, RoundingMode.HALF_UP))).setScale(1, RoundingMode.HALF_UP)
                    : BigDecimal.valueOf(reps);
            points.add(new ExerciseHistoryResponse.Point(rs.getDate(1).toLocalDate(), w, reps, sets, value,
                    rs.getBoolean(5), CalorieEstimate.kcalFor(group, sets, reps, logged.size(), loggedReps, kg),
                    logged));
        }, userId, exerciseId, from, today);
        Integer trainings = jdbc.queryForObject(
                "select count(*) from trainingsergebnis where nutzer_id = ? and uebung_id = ?",
                Integer.class, userId, exerciseId);
        var standing = standings.findByUserId(userId).stream()
                .filter(s -> s.getExerciseId().equals(exerciseId)).findFirst();
        var entry = catalog.find(exerciseId);
        return new ExerciseHistoryResponse(exerciseId, entry.map(CatalogEntry::name).orElse(null), group,
                entry.map(e -> e.loadType().name()).orElse(null),
                standing.map(s -> ResultDto.of(s.getBest())).orElse(null),
                trainings == null ? 0 : trainings, points);
    }

    /** Geschätzter Trainingsverbrauch je Tag der letzten {@code days} Tage inklusive heute (1 bis 31). */
    @Transactional(readOnly = true)
    public List<CalorieDay> calories(Long userId, int days) {
        int count = Math.max(1, Math.min(31, days));
        LocalDate today = time.today(userId);
        LocalDate first = today.minusDays(count - 1L);
        BigDecimal kg = bodyKg(userId);
        Map<LocalDate, int[]> sums = new HashMap<>(); // [kcal, Übungen]
        jdbc.query("""
                select r.trainingsdatum, r.uebung_id, r.wiederholungen, p.saetze,
                       coalesce(s.anzahl, 0), coalesce(s.wdh, 0)
                from trainingsergebnis r join plan_uebung p on p.id = r.plan_uebung_id
                """ + LOGGED_SETS + """
                where r.nutzer_id = ? and r.trainingsdatum between ? and ?""", rs -> {
            Integer kcal = CalorieEstimate.kcalFor(muscleGroup(rs.getString(2)), rs.getInt(4), rs.getInt(3),
                    rs.getInt(5), rs.getInt(6), kg);
            int[] sum = sums.computeIfAbsent(rs.getDate(1).toLocalDate(), d -> new int[2]);
            sum[0] += kcal == null ? 0 : kcal;
            sum[1]++;
        }, userId, first, today);
        List<CalorieDay> list = new ArrayList<>();
        for (LocalDate d = first; !d.isAfter(today); d = d.plusDays(1)) {
            int[] sum = sums.getOrDefault(d, new int[2]);
            list.add(new CalorieDay(d, kg == null ? null : sum[0], sum[1]));
        }
        return list;
    }

    /** Kennzahlen seit der Registrierung für die Profilseite (nur lesen, keine Werte der Startseite doppelt). */
    @Transactional(readOnly = true)
    public TrainingSummaryResponse summary(Long userId) {
        LocalDate today = time.today(userId);
        LocalDate current = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));

        Map<LocalDate, Integer> planned = new TreeMap<>();
        jdbc.query("""
                select p.wochen_start, count(e.id) from trainingsplan p
                join einheit e on e.plan_id = p.id
                where p.nutzer_id = ? and p.wochen_start <= ?
                group by p.wochen_start""",
                rs -> { planned.put(rs.getDate(1).toLocalDate(), rs.getInt(2)); }, userId, current);

        java.util.Set<LocalDate> days = new java.util.TreeSet<>();
        BigDecimal[] volume = {BigDecimal.ZERO};
        jdbc.query("""
                select r.trainingsdatum, r.uebung_id, r.gewicht_kg, r.wiederholungen, p.saetze,
                       coalesce(s.anzahl, 0), coalesce(s.volumen, 0)
                from trainingsergebnis r join plan_uebung p on p.id = r.plan_uebung_id
                """ + LOGGED_SETS + """
                where r.nutzer_id = ? and r.trainingsdatum <= ?""", rs -> {
            days.add(rs.getDate(1).toLocalDate());
            BigDecimal kg = rs.getBigDecimal(3);
            String type = catalog.find(rs.getString(2)).map(e -> e.loadType().name()).orElse("");
            if (kg == null || kg.signum() <= 0 || type.equals("ASSISTED") || type.equals("BODYWEIGHT")) return;
            BigDecimal hands = type.equals("PER_HAND") ? BigDecimal.TWO : BigDecimal.ONE;
            // Einzeln eingetragene Sätze: Summe Gewicht × Wdh. je Satz; sonst Plan-Sätze × bester Satz
            BigDecimal raw = rs.getInt(6) > 0 ? rs.getBigDecimal(7)
                    : kg.multiply(BigDecimal.valueOf((long) rs.getInt(4) * rs.getInt(5)));
            volume[0] = volume[0].add(raw.multiply(hands));
        }, userId, today);

        Map<LocalDate, Integer> trained = new HashMap<>();
        for (LocalDate d : days)
            trained.merge(d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), 1, Integer::sum);

        // Längste Folge voller Wochen; die laufende Woche zählt nur, wenn sie schon voll ist
        int longest = 0;
        int run = 0;
        if (!planned.isEmpty()) {
            LocalDate first = planned.keySet().iterator().next();
            for (LocalDate w = first; !w.isAfter(current); w = w.plusWeeks(1)) {
                int p = planned.getOrDefault(w, 0);
                boolean full = p > 0 && trained.getOrDefault(w, 0) >= p;
                run = full ? run + 1 : 0;
                longest = Math.max(longest, run);
            }
        }

        LocalDate registered = jdbc.queryForObject(
                "select registriert_am from nutzer where id = ?", java.time.OffsetDateTime.class, userId)
                .toLocalDate();
        LocalDate joinedWeek = registered.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        int weeks = (int) Math.max(1, java.time.temporal.ChronoUnit.WEEKS.between(joinedWeek, current) + 1);

        List<TrainingSummaryResponse.Favorite> favorites = jdbc.queryForList("""
                select uebung_id from lieblingsuebung where nutzer_id = ? order by erstellt_am""", String.class, userId)
                .stream()
                .map(id -> new TrainingSummaryResponse.Favorite(id,
                        catalog.find(id).map(CatalogEntry::name).orElse(id), media.gifUrl(id)))
                .toList();

        return new TrainingSummaryResponse(days.size(), longest, weeks,
                volume[0].setScale(0, RoundingMode.HALF_UP), favorites);
    }
}
