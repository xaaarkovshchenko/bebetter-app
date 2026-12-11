-- Suchbegriffe der in V14 neuen Übungen an die Namen in ExerciseDB V1 angepasst
-- (Maschinen heißen dort "Machine ..." statt "lever ...", "air bike" gibt es nicht).
UPDATE uebung u SET medien_suche = s.begriff FROM (VALUES
    ('bicycle_crunch', 'bicycle crunch'),
    ('hip_abduction_machine', 'machine seated hip abduction'),
    ('incline_chest_press_machine', 'machine incline chest press'),
    ('machine_lateral_raise', 'machine lateral raise'),
    ('machine_row', 'machine seated row'),
    ('pec_deck', 'machine seated fly'),
    ('preacher_curl_machine', 'machine preacher curl'),
    ('reverse_pec_deck', 'machine seated reverse fly'),
    ('seated_leg_curl', 'machine seated leg curl'),
    ('t_bar_row', 'machine t bar row'),
    ('triceps_dip_machine', 'machine seated dip')
) AS s (id, begriff) WHERE u.id = s.id;

-- Diese Übungen sofort neu suchen lassen (sonst erst nach 7 Tagen).
DELETE FROM uebung_medien
WHERE uebung_id IN ('bicycle_crunch', 'hip_abduction_machine', 'incline_chest_press_machine',
                    'machine_lateral_raise', 'machine_row', 'pec_deck', 'preacher_curl_machine',
                    'reverse_pec_deck', 'seated_leg_curl', 't_bar_row', 'triceps_dip_machine');
