import { test } from 'node:test';
import assert from 'node:assert/strict';
import { formatDate, formatNumber, initialLanguage, language, locale, pickLanguage, setLanguage, telegramLanguage } from './locale.js';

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

// So hängt Telegram die Daten an die Adresse, wenn die Seite per Knopf im Bot geöffnet wird
const tgHash = lang => '#tgWebAppData=' + encodeURIComponent(
  'query_id=AA1&user=' + encodeURIComponent(JSON.stringify({ id: 1, first_name: 'A', language_code: lang })) + '&auth_date=1&hash=x')
  + '&tgWebAppVersion=8.0&tgWebAppPlatform=ios';

test('telegramLanguage liest die Sprache aus den Telegram-Daten der Adresse', () => {
  assert.equal(telegramLanguage(tgHash('uk')), 'uk');
  assert.equal(telegramLanguage(tgHash('ru')), 'ru');
  assert.equal(telegramLanguage(tgHash('pt-br')), null);
  assert.equal(telegramLanguage(''), null);
  assert.equal(telegramLanguage('#/training'), null);
  assert.equal(telegramLanguage('#tgWebAppData=kaputt%7B'), null);
  assert.equal(telegramLanguage('', { initDataUnsafe: { user: { language_code: 'de' } } }), 'de');
});

test('initialLanguage: eigene Wahl vor Telegram vor Gerät, sonst Englisch', () => {
  assert.equal(initialLanguage({ stored: 'de', telegram: 'uk', device: ['ru'] }), 'de');
  assert.equal(initialLanguage({ stored: null, telegram: 'uk', device: ['ru'] }), 'uk');
  assert.equal(initialLanguage({ stored: null, telegram: null, device: ['ru-RU'] }), 'ru');
  assert.equal(initialLanguage({ stored: 'xx', telegram: null, device: ['fr'] }), 'en');
});
