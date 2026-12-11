# Trainingslogik v2

Stand: Dezember 2026. Ersetzt die ExerciseDB-Anbindung und die 5-%-Regel aus der Uni-Abgabe.

## Übungskatalog
- Eigene Tabelle `uebung` (Flyway V8, erweitert in V14) mit 160 Übungen in 8 Muskelgruppen: quads, glutes_hamstrings,
  chest, back, shoulders, biceps, triceps, core.
- Je Übung: Ausstattung, Lastart (`TOTAL`, `PER_HAND`, `BODYWEIGHT`, `ASSISTED`), Gewichtsstufen,
  Startfaktor, Ziele, „nur Fortgeschrittene“ und Varianten-Kette (leichter/schwerer, z. B.
  Knie-Liegestütz → Liegestütz → Decline → Archer).
- Profil hat zusätzlich die Ausstattung: Fitnessstudio, Zuhause (Kurzhanteln/Kettlebell) oder nur Körpergewicht.

## Übungs-GIFs
- Bilder kommen aus der freien ExerciseDB V1 (oss.exercisedb.dev, nicht kommerziell, Quellenangabe im Footer).
- Je Übung steht in `uebung.medien_suche` (V9) ein Suchbegriff. Das Backend sucht kurz nach dem Start
  und danach stündlich fehlende Bilder (eine Anfrage pro Übung, 0,7 s Abstand) und speichert den Treffer
  in `uebung_medien`. Ohne Netz oder bei Rate-Limit läuft alles ohne Bilder weiter.
- Abschalten: `exercise-media.enabled=false`; andere Adresse: `EXERCISE_MEDIA_URL`.

## Übungskatalog-Seite
- Seite „Catalog“: alle Übungen nach Muskelgruppe, mit Suche und Filtern (Muskelgruppe, Gerät, Level,
  nur Favoriten, passt zu meiner Ausstattung). Endpunkt `GET /catalog`.
- Details: GIF, Ausführungsanleitung (Schritte aus ExerciseDB, Spalte `uebung_medien.anleitung`, V13),
  persönlicher Vorschlag, Bestleistung, Stern.
- „Use today instead of …“ (`POST /catalog/{id}/use-today`): ersetzt im heutigen Training die erste
  Übung derselben Muskelgruppe ohne Eintrag. Nur für Übungen, die zu Ausstattung und Level passen
  (gleiche Regeln wie der Alternative-Button).

## Wochenaufbau
- 3 Ganzkörper-Einheiten A/B/C, jede Muskelgruppe ≥ 2× pro Woche (Schoenfeld et al. 2016; ACSM).
- Anfänger 5, Fortgeschrittene 6 Übungen pro Einheit (`WeekTemplate`, technisch 4–7 möglich).
- Übungsauswahl pro Woche zufällig, aber reproduzierbar (Seed aus Nutzer und Woche).
- Button „Alternative“: andere Übung derselben Muskelgruppe, solange noch nichts eingetragen ist.
- Stern oben links auf der Übungskarte: Lieblingsübung (Tabelle `lieblingsuebung`, V10; gespeichert wird die
  Grundübung der Varianten-Kette). Im Alternative-Dialog stehen Lieblingsübungen zuerst.

## Sätze und Wiederholungen
| Ziel | Sätze × Wdh. |
|---|---|
| Muskelaufbau | 3 × 8–12 |
| Fettabbau | 3 × 12–15 |
| Gesundheit | 2 × 12–15 |

## Startgewicht
Startfaktor der Übung × effektive Körpermasse × Faktoren für Level, Geschlecht, Alter und Ziel,
auf die nächste verfügbare Gewichtsstufe abgerundet. BMI über 25 zählt nur zur Hälfte, BMI unter 18,5 mit 0,9.

## Ergebnis eintragen
Bester Satz als Gewicht + Wiederholungen aus demselben Satz, „erledigt“ und „alle Sätze am oberen Ende“.
Gespeichert werden **letztes Ergebnis** und **Bestleistung** getrennt; die ganze Historie bleibt erhalten.
Vergleichswert: Gewicht × (1 + Wdh./30), ungerundet; bei Gleichstand bleibt die alte Bestleistung.
Körpergewicht: mehr Wiederholungen. Assistiert: weniger Unterstützung, dann mehr Wiederholungen.

## Progression (Doppelprogression)
- Oben in allen Sätzen erreicht → nächste Gewichtsstufe (Muskelaufbau ≈ +5 %), Wiederholungen wieder unten.
- Im Bereich → gleiches Gewicht, eine Wiederholung mehr als Ziel.
- Unter dem Bereich → eine Stufe leichter.
- Verpasste Trainings → keine Steigerung; erst nach ≥ 3 Wochen Pause ca. −10 %.
- Körpergewicht: am oberen Ende → schwerere Variante; deutlich darunter → leichtere Variante.

## Wochen-Simulation
Admin gibt einzelnen Konten unter „Accounts“ die Simulation frei. Diese Nutzer können auf der
Trainingsseite eine Woche vorspulen oder zur echten Woche zurückkehren (Zeitversatz je Nutzer).

## Offen / nächste Schritte
- Vorschlag Anfänger → Fortgeschritten (≥ 12 Wochen + ≥ 24 Trainings und in 4 Wochen < 50 % gesteigert).
- Eigene verfügbare Gewichte zu Hause.
- KI-Ernährung (Gemini) als eigener Service.
