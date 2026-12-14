import { test } from 'node:test';
import assert from 'node:assert/strict';
import { formatDate, formatNumber, language, locale, pickLanguage, setLanguage } from './locale.js';

test('pickLanguage nimmt die erste unterstützte Browsersprache', () => {
  assert.equal(pickLanguage(['fr-FR', 'de-AT', 'en']), 'de');
  assert.equal(pickLanguage(['uk']), 'uk');
  assert.equal(pickLanguage(['RU-ru']), 'ru');
  assert.equal(pickLanguage(['fr', 'it']), 'en');
  assert.equal(pickLanguage(), 'en');
});

test('setLanguage wechselt Locale und Zahlenformat, Unbekanntes wird Englisch', () => {
  setLanguage('de');
  assert.equal(locale(), 'de-DE');
  assert.equal(formatNumber(1234.5), '1.234,5');
  assert.equal(formatDate('2026-12-14', { day: 'numeric', month: 'long' }), '14. Dezember');
  setLanguage('xx');
  assert.equal(language(), 'en');
  assert.equal(formatNumber(1234.5), '1,234.5');
});
