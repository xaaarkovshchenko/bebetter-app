package de.bebetter.nutrition.domain;

import java.time.LocalDate;
import java.util.List;

public record Plan(long id, LocalDate date, Macros targets, Macros total, String model, List<Meal> meals) {
}
