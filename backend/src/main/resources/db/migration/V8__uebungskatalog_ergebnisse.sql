-- V8: Eigener Übungskatalog, Gewichtsstufen, Trainingsergebnisse und Wochensimulation.
-- Ersetzt die Live-ExerciseDB als Übungsquelle. Bestehende Pläne bleiben lesbar
-- (alte exercise_id-Werte stehen nicht im Katalog und werden als "ältere Übung" angezeigt).

-- 1) Gewichtsstufen je Gerätetyp (nur diese Werte schlägt die App vor)
CREATE TABLE gewichtsstufe (
    code       VARCHAR(20)  NOT NULL,
    gewicht_kg NUMERIC(6,2) NOT NULL CHECK (gewicht_kg > 0),
    PRIMARY KEY (code, gewicht_kg)
);

-- Kurzhanteln (pro Hand): 1–30 kg in 1-kg-Schritten, danach 2-kg-Schritte bis 60 kg
INSERT INTO gewichtsstufe (code, gewicht_kg)
SELECT 'DUMBBELL', g FROM generate_series(1, 30) AS g
UNION ALL SELECT 'DUMBBELL', g FROM generate_series(32, 60, 2) AS g;
-- Langhantel (Gesamtgewicht inkl. 20-kg-Stange) in 2,5-kg-Schritten
INSERT INTO gewichtsstufe (code, gewicht_kg)
SELECT 'BARBELL', 20 + 2.5 * i FROM generate_series(0, 92) AS i;
-- Maschine mit Steckgewicht in 5-kg-Schritten
INSERT INTO gewichtsstufe (code, gewicht_kg)
SELECT 'MACHINE', 5 * i FROM generate_series(1, 40) AS i;
-- Kabelzug in 2,5-kg-Schritten
INSERT INTO gewichtsstufe (code, gewicht_kg)
SELECT 'CABLE', 2.5 * i FROM generate_series(1, 40) AS i;
-- Kettlebells (übliche Größen)
INSERT INTO gewichtsstufe (code, gewicht_kg)
VALUES ('KETTLEBELL', 4), ('KETTLEBELL', 6), ('KETTLEBELL', 8), ('KETTLEBELL', 10),
       ('KETTLEBELL', 12), ('KETTLEBELL', 14), ('KETTLEBELL', 16), ('KETTLEBELL', 20),
       ('KETTLEBELL', 24), ('KETTLEBELL', 28), ('KETTLEBELL', 32), ('KETTLEBELL', 40);
-- Unterstützung an der Klimmzugmaschine: mehr Gewicht = mehr Hilfe
INSERT INTO gewichtsstufe (code, gewicht_kg)
SELECT 'ASSIST', 5 * i FROM generate_series(1, 16) AS i;

-- 2) Übungskatalog
--   muskelgruppe: quads | glutes_hamstrings | chest | back | shoulders | biceps | triceps | core
--   ausstattung:  BARBELL | DUMBBELL | MACHINE | CABLE | KETTLEBELL | BODYWEIGHT
--   lastart:      TOTAL (Gesamtgewicht) | PER_HAND (pro Hantel) | BODYWEIGHT (ohne Zusatzgewicht)
--                 | ASSISTED (eingestelltes Gewicht = Unterstützung)
--   startfaktor:  Anteil des wirksamen Körpergewichts für einen männlichen Anfänger (8–12 Wdh.)
--   ziele:        geeignete Trainingsziele (Komma-Liste)
--   leichter_id / schwerer_id: Variantenkette für Körpergewichtsübungen
CREATE TABLE uebung (
    id                  VARCHAR(40) PRIMARY KEY,
    name                VARCHAR(80) NOT NULL,
    muskelgruppe        VARCHAR(20) NOT NULL,
    ausstattung         VARCHAR(15) NOT NULL,
    lastart             VARCHAR(10) NOT NULL CHECK (lastart IN ('TOTAL', 'PER_HAND', 'BODYWEIGHT', 'ASSISTED')),
    gewichtsstufen      VARCHAR(20),
    startfaktor         NUMERIC(4,3),
    nur_fortgeschritten BOOLEAN NOT NULL DEFAULT FALSE,
    ziele               VARCHAR(40) NOT NULL DEFAULT 'MUSCLE_GAIN,FAT_LOSS,HEALTH',
    leichter_id         VARCHAR(40),
    schwerer_id         VARCHAR(40),
    CHECK ((lastart = 'BODYWEIGHT') = (gewichtsstufen IS NULL)),
    CHECK ((lastart = 'BODYWEIGHT') = (startfaktor IS NULL))
);

INSERT INTO uebung (id, name, muskelgruppe, ausstattung, lastart, gewichtsstufen, startfaktor,
                    nur_fortgeschritten, ziele, leichter_id, schwerer_id) VALUES
-- Beine vorne (Kniebeuge-Muster)
('barbell_back_squat', 'Barbell Back Squat', 'quads', 'BARBELL', 'TOTAL', 'BARBELL', 0.500, TRUE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('goblet_squat', 'Goblet Squat', 'quads', 'DUMBBELL', 'TOTAL', 'DUMBBELL', 0.150, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('dumbbell_lunge', 'Dumbbell Lunge', 'quads', 'DUMBBELL', 'PER_HAND', 'DUMBBELL', 0.080, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('leg_press', 'Leg Press', 'quads', 'MACHINE', 'TOTAL', 'MACHINE', 0.800, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('leg_extension', 'Leg Extension', 'quads', 'MACHINE', 'TOTAL', 'MACHINE', 0.250, FALSE, 'MUSCLE_GAIN,HEALTH', NULL, NULL),
('bodyweight_squat', 'Bodyweight Squat', 'quads', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, 'split_squat'),
('split_squat', 'Split Squat', 'quads', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', 'bodyweight_squat', 'bulgarian_split_squat'),
('bulgarian_split_squat', 'Bulgarian Split Squat', 'quads', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', 'split_squat', 'box_pistol_squat'),
('box_pistol_squat', 'Pistol Squat to Box', 'quads', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, TRUE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', 'bulgarian_split_squat', NULL),
('step_up', 'Step-Up', 'quads', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'FAT_LOSS,HEALTH', NULL, NULL),
-- Beine hinten / Po (Hüftstreck-Muster)
('romanian_deadlift', 'Romanian Deadlift', 'glutes_hamstrings', 'BARBELL', 'TOTAL', 'BARBELL', 0.450, TRUE, 'MUSCLE_GAIN,FAT_LOSS', NULL, NULL),
('barbell_hip_thrust', 'Barbell Hip Thrust', 'glutes_hamstrings', 'BARBELL', 'TOTAL', 'BARBELL', 0.500, TRUE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('dumbbell_romanian_deadlift', 'Dumbbell Romanian Deadlift', 'glutes_hamstrings', 'DUMBBELL', 'PER_HAND', 'DUMBBELL', 0.120, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('leg_curl', 'Leg Curl', 'glutes_hamstrings', 'MACHINE', 'TOTAL', 'MACHINE', 0.200, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('kettlebell_swing', 'Kettlebell Swing', 'glutes_hamstrings', 'KETTLEBELL', 'TOTAL', 'KETTLEBELL', 0.150, FALSE, 'FAT_LOSS,HEALTH', NULL, NULL),
('glute_bridge', 'Glute Bridge', 'glutes_hamstrings', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, 'single_leg_glute_bridge'),
('single_leg_glute_bridge', 'Single-Leg Glute Bridge', 'glutes_hamstrings', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', 'glute_bridge', 'single_leg_hip_thrust'),
('single_leg_hip_thrust', 'Single-Leg Hip Thrust', 'glutes_hamstrings', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', 'single_leg_glute_bridge', NULL),
('good_morning_bodyweight', 'Bodyweight Good Morning', 'glutes_hamstrings', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'FAT_LOSS,HEALTH', NULL, NULL),
-- Brust
('barbell_bench_press', 'Barbell Bench Press', 'chest', 'BARBELL', 'TOTAL', 'BARBELL', 0.450, TRUE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('dumbbell_bench_press', 'Dumbbell Bench Press', 'chest', 'DUMBBELL', 'PER_HAND', 'DUMBBELL', 0.120, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('incline_dumbbell_press', 'Incline Dumbbell Press', 'chest', 'DUMBBELL', 'PER_HAND', 'DUMBBELL', 0.100, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('chest_press_machine', 'Chest Press Machine', 'chest', 'MACHINE', 'TOTAL', 'MACHINE', 0.350, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('cable_fly', 'Cable Fly', 'chest', 'CABLE', 'PER_HAND', 'CABLE', 0.060, FALSE, 'MUSCLE_GAIN', NULL, NULL),
('knee_push_up', 'Knee Push-Up', 'chest', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, 'push_up'),
('push_up', 'Push-Up', 'chest', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', 'knee_push_up', 'decline_push_up'),
('decline_push_up', 'Decline Push-Up', 'chest', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', 'push_up', 'archer_push_up'),
('archer_push_up', 'Archer Push-Up', 'chest', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, TRUE, 'MUSCLE_GAIN,FAT_LOSS', 'decline_push_up', NULL),
('wide_push_up', 'Wide Push-Up', 'chest', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
-- Rücken
('barbell_row', 'Barbell Row', 'back', 'BARBELL', 'TOTAL', 'BARBELL', 0.400, TRUE, 'MUSCLE_GAIN,FAT_LOSS', NULL, NULL),
('one_arm_dumbbell_row', 'One-Arm Dumbbell Row', 'back', 'DUMBBELL', 'PER_HAND', 'DUMBBELL', 0.150, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('lat_pulldown', 'Lat Pulldown', 'back', 'MACHINE', 'TOTAL', 'MACHINE', 0.450, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('seated_cable_row', 'Seated Cable Row', 'back', 'MACHINE', 'TOTAL', 'MACHINE', 0.400, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('assisted_pull_up', 'Assisted Pull-Up', 'back', 'MACHINE', 'ASSISTED', 'ASSIST', 0.600, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('superman', 'Superman', 'back', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, 'inverted_row'),
('inverted_row', 'Inverted Row', 'back', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', 'superman', 'negative_pull_up'),
('negative_pull_up', 'Negative Pull-Up', 'back', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS', 'inverted_row', 'pull_up'),
('pull_up', 'Pull-Up', 'back', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS', 'negative_pull_up', NULL),
('reverse_snow_angel', 'Reverse Snow Angel', 'back', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'FAT_LOSS,HEALTH', NULL, NULL),
-- Schultern
('overhead_press', 'Barbell Overhead Press', 'shoulders', 'BARBELL', 'TOTAL', 'BARBELL', 0.300, TRUE, 'MUSCLE_GAIN,FAT_LOSS', NULL, NULL),
('dumbbell_shoulder_press', 'Dumbbell Shoulder Press', 'shoulders', 'DUMBBELL', 'PER_HAND', 'DUMBBELL', 0.080, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('lateral_raise', 'Lateral Raise', 'shoulders', 'DUMBBELL', 'PER_HAND', 'DUMBBELL', 0.040, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('shoulder_press_machine', 'Shoulder Press Machine', 'shoulders', 'MACHINE', 'TOTAL', 'MACHINE', 0.250, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('face_pull', 'Face Pull', 'shoulders', 'CABLE', 'TOTAL', 'CABLE', 0.150, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('pike_push_up', 'Pike Push-Up', 'shoulders', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, 'elevated_pike_push_up'),
('elevated_pike_push_up', 'Elevated Pike Push-Up', 'shoulders', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, TRUE, 'MUSCLE_GAIN,FAT_LOSS', 'pike_push_up', NULL),
('prone_y_raise', 'Prone Y-Raise', 'shoulders', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
-- Bizeps
('dumbbell_curl', 'Dumbbell Curl', 'biceps', 'DUMBBELL', 'PER_HAND', 'DUMBBELL', 0.060, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('hammer_curl', 'Hammer Curl', 'biceps', 'DUMBBELL', 'PER_HAND', 'DUMBBELL', 0.070, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('barbell_curl', 'Barbell Curl', 'biceps', 'BARBELL', 'TOTAL', 'BARBELL', 0.250, TRUE, 'MUSCLE_GAIN', NULL, NULL),
('cable_curl', 'Cable Curl', 'biceps', 'CABLE', 'TOTAL', 'CABLE', 0.120, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('underhand_inverted_row', 'Underhand Inverted Row', 'biceps', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, 'chin_up'),
('chin_up', 'Chin-Up', 'biceps', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS', 'underhand_inverted_row', NULL),
-- Trizeps
('triceps_pushdown', 'Triceps Pushdown', 'triceps', 'CABLE', 'TOTAL', 'CABLE', 0.150, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('overhead_dumbbell_extension', 'Overhead Dumbbell Extension', 'triceps', 'DUMBBELL', 'TOTAL', 'DUMBBELL', 0.100, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('skull_crusher', 'Skull Crusher', 'triceps', 'BARBELL', 'TOTAL', 'BARBELL', 0.250, TRUE, 'MUSCLE_GAIN', NULL, NULL),
('bench_dip', 'Bench Dip', 'triceps', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, 'parallel_bar_dip'),
('parallel_bar_dip', 'Parallel Bar Dip', 'triceps', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, TRUE, 'MUSCLE_GAIN,FAT_LOSS', 'bench_dip', NULL),
('diamond_push_up', 'Diamond Push-Up', 'triceps', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS', NULL, NULL),
-- Rumpf (nur Übungen mit Wiederholungen, keine Haltezeiten)
('dead_bug', 'Dead Bug', 'core', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, 'lying_leg_raise'),
('lying_leg_raise', 'Lying Leg Raise', 'core', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', 'dead_bug', 'hanging_knee_raise'),
('hanging_knee_raise', 'Hanging Knee Raise', 'core', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS', 'lying_leg_raise', NULL),
('bird_dog', 'Bird Dog', 'core', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'FAT_LOSS,HEALTH', NULL, NULL),
('crunch', 'Crunch', 'core', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL),
('mountain_climber', 'Mountain Climber', 'core', 'BODYWEIGHT', 'BODYWEIGHT', NULL, NULL, FALSE, 'FAT_LOSS,HEALTH', NULL, NULL),
('cable_crunch', 'Cable Crunch', 'core', 'CABLE', 'TOTAL', 'CABLE', 0.250, FALSE, 'MUSCLE_GAIN,FAT_LOSS', NULL, NULL),
('dumbbell_side_bend', 'Dumbbell Side Bend', 'core', 'DUMBBELL', 'PER_HAND', 'DUMBBELL', 0.120, FALSE, 'MUSCLE_GAIN,FAT_LOSS,HEALTH', NULL, NULL);

ALTER TABLE uebung ADD CONSTRAINT fk_uebung_leichter FOREIGN KEY (leichter_id) REFERENCES uebung(id);
ALTER TABLE uebung ADD CONSTRAINT fk_uebung_schwerer FOREIGN KEY (schwerer_id) REFERENCES uebung(id);

-- 3) Verfügbare Ausstattung im Profil (bestehende Profile: Fitnessstudio)
ALTER TABLE profil ADD COLUMN ausstattung VARCHAR(15) NOT NULL DEFAULT 'GYM'
    CHECK (ausstattung IN ('GYM', 'HOME', 'BODYWEIGHT'));

-- 4) Planübung: Katalog-IDs sind länger als ExerciseDB-IDs; konkretes Wiederholungsziel
ALTER TABLE plan_uebung ALTER COLUMN exercise_id TYPE VARCHAR(40);
ALTER TABLE plan_uebung ALTER COLUMN gewicht_kg TYPE NUMERIC(6,2);
-- bis zu 10 Übungen pro Einheit (Anzahl hängt vom Trainingsniveau ab)
ALTER TABLE plan_uebung DROP CONSTRAINT plan_uebung_position_nr_check;
ALTER TABLE plan_uebung ADD CONSTRAINT plan_uebung_position_nr_check CHECK (position_nr BETWEEN 1 AND 10);
ALTER TABLE plan_uebung ADD COLUMN wiederholungsziel INTEGER CHECK (wiederholungsziel BETWEEN 1 AND 100);

-- 5) Trainingsergebnisse: bestes Satzergebnis je Planübung (vollständiger Verlauf bleibt erhalten)
CREATE TABLE trainingsergebnis (
    id                     BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    nutzer_id              BIGINT NOT NULL REFERENCES nutzer(id) ON DELETE CASCADE,
    uebung_id              VARCHAR(40) NOT NULL,
    plan_uebung_id         BIGINT NOT NULL UNIQUE REFERENCES plan_uebung(id) ON DELETE CASCADE,
    trainingsdatum         DATE NOT NULL,
    gewicht_kg             NUMERIC(6,2) CHECK (gewicht_kg IS NULL OR gewicht_kg BETWEEN 0 AND 500),
    wiederholungen         INTEGER NOT NULL CHECK (wiederholungen BETWEEN 1 AND 200),
    vorgabe_geschafft      BOOLEAN NOT NULL,
    obergrenze_alle_saetze BOOLEAN NOT NULL,
    erstellt_am            TIMESTAMP WITH TIME ZONE NOT NULL,
    aktualisiert_am        TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_ergebnis_nutzer_uebung ON trainingsergebnis (nutzer_id, uebung_id);

-- Je Nutzer und Übung: Verweis auf letztes und bestes Ergebnis
CREATE TABLE uebung_stand (
    id                   BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    nutzer_id            BIGINT NOT NULL REFERENCES nutzer(id) ON DELETE CASCADE,
    uebung_id            VARCHAR(40) NOT NULL,
    letztes_ergebnis_id  BIGINT NOT NULL REFERENCES trainingsergebnis(id) ON DELETE CASCADE,
    bestes_ergebnis_id   BIGINT NOT NULL REFERENCES trainingsergebnis(id) ON DELETE CASCADE,
    CONSTRAINT uq_stand UNIQUE (nutzer_id, uebung_id)
);

-- 6) Wochensimulation (nur für vom Admin freigeschaltete Nutzer)
ALTER TABLE nutzer ADD COLUMN darf_simulieren BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE nutzer ADD COLUMN zeit_versatz_tage INTEGER NOT NULL DEFAULT 0
    CHECK (zeit_versatz_tage BETWEEN 0 AND 3650);
