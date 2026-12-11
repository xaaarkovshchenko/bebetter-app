package de.bebetter.backend.catalog;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/** Aufsteigende Liste einstellbarer Gewichte. Die App schlägt nur diese Werte vor. */
public record WeightSteps(List<BigDecimal> values) {

    public static final WeightSteps NONE = new WeightSteps(List.of());

    public WeightSteps {
        values = values.stream().map(BigDecimal::stripTrailingZeros).sorted().toList();
    }

    public static WeightSteps of(String... kg) {
        return new WeightSteps(java.util.Arrays.stream(kg).map(BigDecimal::new).toList());
    }

    public boolean isEmpty() { return values.isEmpty(); }
    public BigDecimal min() { return values.get(0); }
    public BigDecimal max() { return values.get(values.size() - 1); }

    /** Größte Stufe ≤ x. */
    public Optional<BigDecimal> floor(BigDecimal x) {
        BigDecimal found = null;
        for (BigDecimal v : values) {
            if (v.compareTo(x) <= 0) found = v; else break;
        }
        return Optional.ofNullable(found);
    }

    /** Kleinste Stufe ≥ x. */
    public Optional<BigDecimal> ceil(BigDecimal x) {
        return values.stream().filter(v -> v.compareTo(x) >= 0).findFirst();
    }

    /** Nächsthöhere Stufe (> x). */
    public Optional<BigDecimal> above(BigDecimal x) {
        return values.stream().filter(v -> v.compareTo(x) > 0).findFirst();
    }

    /** Nächstniedrigere Stufe (< x). */
    public Optional<BigDecimal> below(BigDecimal x) {
        BigDecimal found = null;
        for (BigDecimal v : values) {
            if (v.compareTo(x) < 0) found = v; else break;
        }
        return Optional.ofNullable(found);
    }

    /** Auf eine einstellbare Stufe abrunden, mindestens die kleinste Stufe. */
    public BigDecimal floorOrMin(BigDecimal x) {
        return floor(x).orElse(min());
    }

    /** Auf eine einstellbare Stufe aufrunden, höchstens die größte Stufe. */
    public BigDecimal ceilOrMax(BigDecimal x) {
        return ceil(x).orElse(max());
    }
}
