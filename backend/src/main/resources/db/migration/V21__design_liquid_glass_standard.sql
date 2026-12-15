-- Liquid Glass ist das Standarddesign; Night Lime bleibt wählbar.
-- Bisher gab es nur ein Design, also hat noch niemand bewusst gewählt: alle bestehenden Konten wechseln.
ALTER TABLE nutzer_einstellung ALTER COLUMN design SET DEFAULT 'liquid-glass';
UPDATE nutzer_einstellung SET design = 'liquid-glass' WHERE design = 'night-lime';
