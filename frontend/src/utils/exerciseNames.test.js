// Übungsnamen aus der API werden in die gewählte Sprache gesetzt, unbekannte bleiben wie geliefert.
import { test, after } from 'node:test';
import assert from 'node:assert/strict';
import i18n, { translateExerciseNames } from '../i18n/index.js';

after(() => i18n.changeLanguage('en'));

test('Namen in Listen und verschachtelten Objekten werden übersetzt', async () => {
  await i18n.changeLanguage('de');
  const data = { sessions: [{ exercises: [{ exerciseId: 'pull_up', name: 'Pull-Up', sets: 3 }] }], other: { exerciseId: 'old_42', name: 'Old' } };
  translateExerciseNames(data);
  assert.equal(data.sessions[0].exercises[0].name, 'Klimmzug');
  assert.equal(data.sessions[0].exercises[0].nameEn, 'Pull-Up');
  assert.equal(data.other.name, 'Old');
});

test('Englisch lässt den Namen unverändert', async () => {
  await i18n.changeLanguage('en');
  const item = translateExerciseNames({ exerciseId: 'pull_up', name: 'Pull-Up' });
  assert.equal(item.name, 'Pull-Up');
});

test('Russisch und Ukrainisch kennen alle Übungen', async () => {
  const en = (await import('../i18n/locales/en/exercises.json', { with: { type: 'json' } })).default;
  for (const lng of ['ru', 'uk', 'de']) {
    await i18n.changeLanguage(lng);
    for (const id of Object.keys(en)) assert.notEqual(i18n.t(`exercises:${id}`), '', `${lng}: ${id}`);
  }
});
