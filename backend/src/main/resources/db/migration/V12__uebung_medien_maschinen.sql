-- ExerciseDB V1 nennt Hebelmaschinen inzwischen "Machine ..." statt "lever ...";
-- "air squat" gibt es dort nicht, die Kniebeuge ohne Gewicht heißt "quads (bodyweight squat)".
UPDATE uebung u SET medien_suche = s.begriff FROM (VALUES
    ('chest_press_machine', 'machine chest press'),
    ('shoulder_press_machine', 'machine shoulder press'),
    ('leg_curl', 'machine lying leg curl'),
    ('leg_extension', 'machine leg extension'),
    ('bodyweight_squat', 'quads bodyweight squat')
) AS s (id, begriff) WHERE u.id = s.id;

-- Diese Übungen und alle ohne Treffer sofort neu suchen lassen. Tote GIF-Adressen (404)
-- erkennt der Hintergrundjob beim Start selbst und sucht dafür den nächstbesten Treffer.
DELETE FROM uebung_medien
WHERE gif_url IS NULL
   OR uebung_id IN ('chest_press_machine', 'shoulder_press_machine', 'leg_curl', 'leg_extension',
                    'bodyweight_squat');
