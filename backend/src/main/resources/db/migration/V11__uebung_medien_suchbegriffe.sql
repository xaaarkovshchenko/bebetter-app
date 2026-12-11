-- Bessere Suchbegriffe für Übungen ohne oder mit unpassendem GIF (abgeglichen mit der ExerciseDB-V1-Liste).
UPDATE uebung u SET medien_suche = s.begriff FROM (VALUES
    ('barbell_hip_thrust', 'barbell glute bridge'),
    ('single_leg_hip_thrust', 'single leg bridge with outstretched leg'),
    ('superman', 'hyperextension'),
    ('reverse_snow_angel', 'dumbbell reverse fly'),
    ('elevated_pike_push_up', 'exercise ball pike push up'),
    ('pike_push_up', 'pike to cobra push up'),
    ('bird_dog', 'kneeling plank tap shoulder'),
    ('bodyweight_squat', 'air squat')
) AS s (id, begriff) WHERE u.id = s.id;

-- Übungen ohne Treffer und die geänderten Begriffe sofort neu suchen lassen
-- (frühere Läufe über die Suchschnittstelle haben z. B. Maschinenübungen als "kein Treffer" gespeichert).
DELETE FROM uebung_medien
WHERE gif_url IS NULL
   OR uebung_id IN ('barbell_hip_thrust', 'single_leg_hip_thrust', 'superman', 'reverse_snow_angel',
                    'elevated_pike_push_up', 'pike_push_up', 'bird_dog', 'bodyweight_squat');
