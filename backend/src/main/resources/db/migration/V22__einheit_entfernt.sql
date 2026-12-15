-- Die App rechnet nur noch in kg: die Einstellung kg/lb entfällt.
-- Gespeichert wurde schon immer in kg, deshalb gehen keine Werte verloren.
ALTER TABLE nutzer_einstellung DROP COLUMN einheit;
