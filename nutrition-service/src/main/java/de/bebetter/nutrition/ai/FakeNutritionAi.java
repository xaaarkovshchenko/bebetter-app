package de.bebetter.nutrition.ai;

import de.bebetter.nutrition.domain.Allergen;
import de.bebetter.nutrition.domain.Diet;
import de.bebetter.nutrition.domain.Ingredient;
import de.bebetter.nutrition.domain.Macros;
import de.bebetter.nutrition.domain.Meal;
import de.bebetter.nutrition.domain.MealSlot;
import de.bebetter.nutrition.domain.PhotoEstimate;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * KI-Ersatz ohne Internet und ohne Key: feste Rezepte, deren Portionen auf das Kalorienziel
 * jeder Mahlzeit skaliert werden. Beachtet Ernährungsform, Unverträglichkeiten und Abneigungen.
 * Nährwerte je 100 g sind gerundete Durchschnittswerte.
 * Texte (Gerichte, Zutaten, Zubereitung) kommen in der Sprache der Anfrage (AiLanguage, Übersetzungen in
 * fake-ai-texts.json); die Fotosuche nutzt weiter den englischen Namen.
 */
public class FakeNutritionAi implements NutritionAi {

    private enum Kind { PLANT, DAIRY, EGG, FISH, SHELLFISH, MEAT }

    private record Food(String name, double kcal, double protein, double carbs, double fat, Kind kind,
                        Set<Allergen> allergens) {
    }

    private record Recipe(MealSlot slot, String name, String preparation, Map<Food, Integer> grams) {
    }

    private static Food food(String name, double kcal, double p, double c, double f, Kind kind, Allergen... a) {
        Set<Allergen> set = a.length == 0 ? EnumSet.noneOf(Allergen.class) : EnumSet.of(a[0], a);
        return new Food(name, kcal, p, c, f, kind, set);
    }

    private static final Food OATS = food("Rolled oats", 372, 13.5, 58.7, 7, Kind.PLANT, Allergen.GLUTEN);
    private static final Food QUARK = food("Low-fat quark", 67, 12, 4, 0.2, Kind.DAIRY, Allergen.LACTOSE);
    private static final Food BERRIES = food("Mixed berries", 45, 1, 9, 0.3, Kind.PLANT);
    private static final Food BANANA = food("Banana", 89, 1.1, 22.8, 0.3, Kind.PLANT);
    private static final Food EGGS = food("Eggs", 143, 12.6, 0.7, 9.5, Kind.EGG, Allergen.EGG);
    private static final Food BREAD = food("Wholegrain bread", 220, 8, 40, 2, Kind.PLANT, Allergen.GLUTEN);
    private static final Food VEG = food("Mixed vegetables", 40, 2, 7, 0.3, Kind.PLANT);
    private static final Food OIL = food("Olive oil", 884, 0, 0, 100, Kind.PLANT);
    private static final Food TOFU = food("Tofu", 144, 15, 3, 8.7, Kind.PLANT, Allergen.SOY);
    private static final Food POTATOES = food("Potatoes", 77, 2, 17, 0.1, Kind.PLANT);
    private static final Food QUINOA = food("Quinoa, cooked", 120, 4.4, 21, 1.9, Kind.PLANT);
    private static final Food SEEDS = food("Pumpkin seeds", 559, 30, 11, 49, Kind.PLANT);
    private static final Food CHICKEN = food("Chicken breast", 110, 23, 0, 1.5, Kind.MEAT);
    private static final Food RICE = food("Rice, cooked", 130, 2.7, 28, 0.3, Kind.PLANT);
    private static final Food BROCCOLI = food("Broccoli", 34, 2.8, 7, 0.4, Kind.PLANT);
    private static final Food LENTILS = food("Lentils, cooked", 116, 9, 20, 0.4, Kind.PLANT);
    private static final Food SALMON = food("Salmon", 208, 20, 0, 13, Kind.FISH, Allergen.FISH);
    private static final Food BEANS = food("Green beans", 31, 1.8, 7, 0.2, Kind.PLANT);
    private static final Food PASTA = food("Wholegrain pasta, cooked", 150, 6, 30, 1, Kind.PLANT, Allergen.GLUTEN);
    private static final Food BEEF = food("Lean beef mince", 170, 21, 0, 9.5, Kind.MEAT);
    private static final Food TOMATO = food("Tomato sauce", 40, 1.5, 7, 0.5, Kind.PLANT);
    private static final Food SHRIMP = food("Shrimp", 99, 24, 0.2, 0.3, Kind.SHELLFISH, Allergen.SHELLFISH);
    private static final Food CHICKPEAS = food("Chickpeas, cooked", 164, 8.9, 27, 2.6, Kind.PLANT);
    private static final Food COTTAGE = food("Cottage cheese", 98, 11, 3.4, 4.3, Kind.DAIRY, Allergen.LACTOSE);
    private static final Food APPLE = food("Apple", 52, 0.3, 14, 0.2, Kind.PLANT);
    private static final Food PEANUT_BUTTER = food("Peanut butter", 588, 25, 20, 50, Kind.PLANT, Allergen.PEANUTS);
    private static final Food HUMMUS = food("Hummus", 166, 8, 14, 10, Kind.PLANT);
    private static final Food CARROTS = food("Carrots", 41, 0.9, 10, 0.2, Kind.PLANT);
    private static final Food RICE_CAKES = food("Rice cakes", 387, 8, 81, 2.8, Kind.PLANT);
    private static final Food NUTS = food("Mixed nuts", 607, 20, 21, 54, Kind.PLANT, Allergen.TREE_NUTS);

    /** Übersetzungen der festen englischen Texte: Sprache → (englischer Text → Übersetzung) */
    private static final Map<String, Map<String, String>> TEXTS = loadTexts();

    private static Map<String, Map<String, String>> loadTexts() {
        try (InputStream in = FakeNutritionAi.class.getResourceAsStream("/fake-ai-texts.json")) {
            if (in == null) return Map.of();
            return new ObjectMapper().readValue(in, new TypeReference<Map<String, Map<String, String>>>() { });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Text in der Sprache lang; ohne Übersetzung bleibt er englisch. */
    static String translate(String english, String lang) {
        return TEXTS.getOrDefault(lang, Map.of()).getOrDefault(english, english);
    }

    private static final List<Recipe> RECIPES = List.of(
            new Recipe(MealSlot.BREAKFAST, "Oats with quark and berries",
                    "Soak the oats in a little water or milk, stir in the quark and top with berries and banana.",
                    Map.of(OATS, 70, QUARK, 200, BERRIES, 100, BANANA, 60)),
            new Recipe(MealSlot.BREAKFAST, "Scrambled eggs on wholegrain bread",
                    "Scramble the eggs in the oil, serve on toasted bread with the vegetables.",
                    Map.of(EGGS, 150, BREAD, 80, VEG, 100, OIL, 5)),
            new Recipe(MealSlot.BREAKFAST, "Tofu scramble with potatoes",
                    "Crumble the tofu and fry it with the vegetables; serve with pan-fried potatoes.",
                    Map.of(TOFU, 150, POTATOES, 200, VEG, 100, OIL, 10)),
            new Recipe(MealSlot.BREAKFAST, "Quinoa bowl with fruit and seeds",
                    "Warm the cooked quinoa, top with banana, berries and pumpkin seeds.",
                    Map.of(QUINOA, 200, BANANA, 100, BERRIES, 100, SEEDS, 20)),

            new Recipe(MealSlot.LUNCH, "Chicken with rice and broccoli",
                    "Pan-fry the chicken in the oil, steam the broccoli and serve with rice.",
                    Map.of(CHICKEN, 150, RICE, 200, BROCCOLI, 150, OIL, 10)),
            new Recipe(MealSlot.LUNCH, "Salmon with potatoes and green beans",
                    "Bake the salmon for 15 minutes at 200 °C; boil potatoes and beans.",
                    Map.of(SALMON, 130, POTATOES, 250, BEANS, 150)),
            new Recipe(MealSlot.LUNCH, "Wholegrain pasta bolognese",
                    "Brown the mince, add tomato sauce and simmer for 10 minutes; serve over pasta.",
                    Map.of(PASTA, 220, BEEF, 120, TOMATO, 150)),
            new Recipe(MealSlot.LUNCH, "Lentil and quinoa bowl",
                    "Mix warm lentils and quinoa with roasted vegetables and a little oil.",
                    Map.of(LENTILS, 200, QUINOA, 150, VEG, 150, OIL, 10)),

            new Recipe(MealSlot.DINNER, "Beef with potatoes and vegetables",
                    "Fry the mince with the vegetables, serve with boiled potatoes.",
                    Map.of(BEEF, 130, POTATOES, 250, VEG, 150, OIL, 5)),
            new Recipe(MealSlot.DINNER, "Shrimp stir-fry with rice",
                    "Stir-fry shrimp and vegetables in the oil for 5 minutes, serve with rice.",
                    Map.of(SHRIMP, 150, RICE, 200, VEG, 200, OIL, 10)),
            new Recipe(MealSlot.DINNER, "Baked potatoes with cottage cheese",
                    "Bake the potatoes for 45 minutes at 200 °C, fill with cottage cheese, add vegetables.",
                    Map.of(POTATOES, 300, COTTAGE, 200, VEG, 100)),
            new Recipe(MealSlot.DINNER, "Tofu stir-fry with rice",
                    "Fry the tofu until golden, add vegetables, serve with rice.",
                    Map.of(TOFU, 180, RICE, 180, VEG, 200, OIL, 10)),
            new Recipe(MealSlot.DINNER, "Chickpea curry with rice",
                    "Simmer chickpeas and vegetables with curry spices for 15 minutes, serve with rice.",
                    Map.of(CHICKPEAS, 200, RICE, 150, VEG, 150, OIL, 10)),

            new Recipe(MealSlot.DINNER, "Vegetable omelette with wholegrain bread",
                    "Whisk the eggs, cook them with the vegetables in the oil, serve with bread.",
                    Map.of(EGGS, 180, VEG, 200, BREAD, 70, OIL, 5)),

            new Recipe(MealSlot.SNACK, "Quark with apple",
                    "Stir the quark until creamy and add the chopped apple.",
                    Map.of(QUARK, 200, APPLE, 150)),
            new Recipe(MealSlot.SNACK, "Apple with peanut butter",
                    "Slice the apple and dip it in peanut butter.",
                    Map.of(APPLE, 150, PEANUT_BUTTER, 25)),
            new Recipe(MealSlot.SNACK, "Mixed nuts and a banana",
                    "Ready to eat.",
                    Map.of(NUTS, 30, BANANA, 100)),
            new Recipe(MealSlot.SNACK, "Hummus with carrots and rice cakes",
                    "Dip carrot sticks and rice cakes in the hummus.",
                    Map.of(HUMMUS, 80, CARROTS, 150, RICE_CAKES, 20)));

    @Override
    public String modelName() {
        return "fake-v1";
    }

    @Override
    public List<Meal> planMeals(MealPlanRequest request) {
        String lang = AiLanguage.current();
        List<Meal> meals = new ArrayList<>();
        List<String> used = new ArrayList<>();
        int position = 0;
        for (MealPlanRequest.SlotTarget slot : request.slots()) {
            List<Recipe> fitting = RECIPES.stream()
                    .filter(r -> r.slot() == slot.slot())
                    .filter(r -> fits(r, request, lang))
                    .toList();
            List<Recipe> fresh = fitting.stream().filter(r -> !used.contains(r.name())).toList();
            List<Recipe> options = fresh.isEmpty() ? fitting : fresh;
            if (options.isEmpty()) {
                // Ohne passendes Rezept lieber gar nichts vorschlagen als etwas Falsches
                throw new NoMealFitsException(slot.slot());
            }
            Recipe recipe = options.get(Math.floorMod(request.variation() + position, options.size()));
            used.add(recipe.name());
            meals.add(scale(recipe, slot.target().kcal(), lang));
            position++;
        }
        return meals;
    }

    /** Ohne echte KI: immer dieselbe Beispielschätzung, deutlich als Demo gekennzeichnet. */
    @Override
    public PhotoEstimate estimatePhoto(byte[] image, String mimeType, Integer grams) {
        String lang = AiLanguage.current();
        List<PhotoEstimate.Item> items = List.of(
                new PhotoEstimate.Item(translate("Wholegrain pasta, cooked", lang), 250, new Macros(375, 15, 75, 3)),
                new PhotoEstimate.Item(translate("Tomato sauce", lang), 150, new Macros(60, 2, 11, 1)),
                new PhotoEstimate.Item(translate("Parmesan", lang), 10, new Macros(40, 4, 0, 3)));
        if (grams != null) {
            // Demo: Beispiel auf die angegebene Menge umrechnen, damit die Gramm-Angabe sichtbar wirkt
            double f = grams / 410.0;
            items = items.stream().map(i -> new PhotoEstimate.Item(i.name(), (int) Math.round(i.grams() * f),
                    new Macros((int) Math.round(i.macros().kcal() * f), (int) Math.round(i.macros().proteinG() * f),
                            (int) Math.round(i.macros().carbsG() * f), (int) Math.round(i.macros().fatG() * f))))
                    .toList();
        }
        Macros total = items.stream().map(PhotoEstimate.Item::macros).reduce(Macros.ZERO, Macros::plus);
        return new PhotoEstimate(translate("Pasta with tomato sauce (demo)", lang), items, total, "low",
                translate("Demo estimate: no AI key is set, so the photo was not analysed.", lang));
    }

    // Abneigungen passen auf den englischen und den übersetzten Namen (z. B. "lachs" und "salmon")
    private static boolean mentions(String english, String dislike, String lang) {
        return english.toLowerCase().contains(dislike) || translate(english, lang).toLowerCase().contains(dislike);
    }

    private static boolean fits(Recipe recipe, MealPlanRequest request, String lang) {
        for (Food food : recipe.grams().keySet()) {
            if (!allowed(food.kind(), request.diet())) return false;
            for (Allergen a : food.allergens()) if (request.allergies().contains(a)) return false;
            for (String dislike : request.dislikes()) {
                if (mentions(food.name(), dislike, lang)) return false;
            }
        }
        for (String dislike : request.dislikes()) {
            if (mentions(recipe.name(), dislike, lang)) return false;
        }
        return true;
    }

    private static boolean allowed(Kind kind, Diet diet) {
        return switch (diet) {
            case OMNIVORE -> true;
            case PESCATARIAN -> kind != Kind.MEAT;
            case VEGETARIAN -> kind == Kind.PLANT || kind == Kind.DAIRY || kind == Kind.EGG;
            case VEGAN -> kind == Kind.PLANT;
        };
    }

    // Portion so skalieren, dass das Gericht das Kalorienziel der Mahlzeit trifft (auf 5 g gerundet)
    private static Meal scale(Recipe recipe, int targetKcal, String lang) {
        double base = 0;
        for (Map.Entry<Food, Integer> e : recipe.grams().entrySet()) base += e.getKey().kcal() * e.getValue() / 100;
        double factor = targetKcal / base;
        List<Ingredient> ingredients = new ArrayList<>();
        double kcal = 0, p = 0, c = 0, f = 0;
        List<Map.Entry<Food, Integer>> entries = new ArrayList<>(recipe.grams().entrySet());
        entries.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        for (Map.Entry<Food, Integer> e : entries) {
            int grams = (int) Math.max(5, Math.round(e.getValue() * factor / 5.0) * 5);
            Food food = e.getKey();
            ingredients.add(new Ingredient(translate(food.name(), lang), grams));
            kcal += food.kcal() * grams / 100;
            p += food.protein() * grams / 100;
            c += food.carbs() * grams / 100;
            f += food.fat() * grams / 100;
        }
        Macros macros = new Macros((int) Math.round(kcal), (int) Math.round(p), (int) Math.round(c),
                (int) Math.round(f));
        return new Meal(null, recipe.slot(), translate(recipe.name(), lang), ingredients,
                translate(recipe.preparation(), lang), macros, null, recipe.name());
    }
}
