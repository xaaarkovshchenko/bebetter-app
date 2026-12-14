// Prüft die Übersetzungsdateien: jede Sprache hat dieselben Texte wie Englisch,
// Russisch und Ukrainisch alle Pluralformen, und Platzhalter wie {{date}} stimmen überein.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readdirSync, readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const dir = fileURLToPath(new URL('../i18n/locales/', import.meta.url));
const PLURALS = { en: ['one', 'other'], de: ['one', 'other'], ru: ['one', 'few', 'many', 'other'],
  uk: ['one', 'few', 'many', 'other'] };
const SUFFIX = /_(zero|one|two|few|many|other)$/;

function flat(obj, prefix = '') {
  return Object.entries(obj).flatMap(([k, v]) =>
    (v && typeof v === 'object' ? flat(v, `${prefix}${k}.`) : [[`${prefix}${k}`, v]]));
}
const load = (lng, ns) => Object.fromEntries(flat(JSON.parse(readFileSync(`${dir}${lng}/${ns}.json`, 'utf8'))));
const placeholders = text => [...String(text).matchAll(/\{\{(\w+)\}\}/g)].map(m => m[1]).sort().join(',');

const namespaces = readdirSync(`${dir}en`).map(f => f.replace('.json', ''));

for (const lng of ['de', 'ru', 'uk']) {
  test(`${lng}: dieselben Bereiche und Texte wie Englisch`, () => {
    assert.deepEqual(readdirSync(`${dir}${lng}`).sort(), readdirSync(`${dir}en`).sort());
    for (const ns of namespaces.filter(n => n !== 'messages')) {
      const en = load('en', ns);
      const other = load(lng, ns);
      const base = keys => new Set(Object.keys(keys).map(k => k.replace(SUFFIX, '')));
      assert.deepEqual([...base(other)].sort(), [...base(en)].sort(), `${lng}/${ns}.json`);
      for (const key of Object.keys(en)) {
        const stem = key.replace(SUFFIX, '');
        const forms = SUFFIX.test(key) ? PLURALS[lng].map(p => `${stem}_${p}`) : [key];
        for (const form of forms) {
          assert.ok(typeof other[form] === 'string' && other[form].trim(), `${lng}/${ns}: ${form} fehlt`);
          // {{count}} darf in einer Pluralform fehlen (z. B. „Woche mit BeBetter“)
          const want = placeholders(en[key]).split(',').filter(p => p && p !== 'count').join(',');
          const got = placeholders(other[form]).split(',').filter(p => p && p !== 'count').join(',');
          assert.equal(got, want, `${lng}/${ns}: Platzhalter in ${form}`);
        }
      }
    }
  });
}

test('Meldungen: alle drei Sprachen übersetzen dieselben englischen Sätze', () => {
  const de = Object.keys(load('de', 'messages')).sort();
  assert.ok(de.length > 0);
  assert.deepEqual(Object.keys(load('ru', 'messages')).sort(), de);
  assert.deepEqual(Object.keys(load('uk', 'messages')).sort(), de);
});
