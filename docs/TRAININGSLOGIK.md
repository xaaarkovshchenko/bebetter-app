# Trainingslogik v2

Stand: Dezember 2026. Ersetzt die ExerciseDB-Anbindung und die 5-%-Regel aus der Uni-Abgabe.

## Übungskatalog
- Eigene Tabelle `uebung` (Flyway V8) mit 67 Übungen in 8 Muskelgruppen: quads, glutes_hamstrings,
  chest, back, shoulders, biceps, triceps, core.
- Je Übung: Ausstattung, Lastart (`TOTAL`, `PER_HAND`, `BODYWEIGHT`, `ASSISTED`), Gewichtsstufen,
  Startfaktor, Ziele, „nur Fortgeschrittene“ und Varianten-Kette (leichter/schwerer, z. B.
  Knie-Liegestütz → Liegestütz → Decline → Archer).
- Profil hat zusätzlich die Ausstattung: Fitnessstudio, Zuhause (Kurzhanteln/Kettlebell) oder nur Körpergewicht.

## Wochenaufbau
- 3 Ganzkörper-Einheiten A/B/C, jede Muskelgruppe ≥ 2× pro Woche (Schoenfeld et al. 2016; ACSM).
- Anfänger 5, Fortgeschrittene 6 Übungen pro Einheit (`WeekTemplate`, technisch 4–7 möglich).
- Übungsauswahl pro Woche zufällig, aber reproduzierbar (Seed aus Nutzer und Woche).
- Button „Alternative“: andere Übung derselben Muskelgruppe, solange noch nichts eingetragen ist.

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
- Lieblingsübungen, eigene verfügbare Gewichte zu Hause, Übungsbilder.
- KI-Ernährung (Gemini) als eigener Service.
