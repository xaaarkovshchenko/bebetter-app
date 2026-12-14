import test from 'node:test';
import assert from 'node:assert/strict';
import { cleanQuery, loadMealPhoto, photoErrorMessage, saveMealPhoto } from './photos.js';

function memoryStorage() {
  const data = new Map();
  return { getItem: k => data.get(k) ?? null, setItem: (k, v) => data.set(k, v), removeItem: k => data.delete(k) };
}

test('cleanQuery trims and collapses spaces', () => {
  assert.equal(cleanQuery('  healthy   salad '), 'healthy salad');
  assert.equal(cleanQuery(null), '');
});

test('photoErrorMessage explains limit and missing setup', () => {
  assert.match(photoErrorMessage({ status: 429 }), /Too many/);
  assert.equal(photoErrorMessage({ status: 503, message: 'Photo search is not set up.' }), 'Photo search is not set up.');
  assert.match(photoErrorMessage({}), /failed/);
});

test('meal photo is stored per user and dish, and can be reset', () => {
  const s = memoryStorage();
  const image = { url: '/nutrition/images/5', photographer: 'Ann', sourceUrl: 'https://flickr.com/p/5', license: 'CC BY 2.0',
    licenseUrl: 'https://creativecommons.org/licenses/by/2.0/', extra: 1 };
  saveMealPhoto(s, 7, 'Oats with Berries', image);
  assert.deepEqual(loadMealPhoto(s, 7, ' oats  with berries '),
    { url: '/nutrition/images/5', photographer: 'Ann', sourceUrl: 'https://flickr.com/p/5', license: 'CC BY 2.0',
      licenseUrl: 'https://creativecommons.org/licenses/by/2.0/' });
  assert.equal(loadMealPhoto(s, 8, 'Oats with Berries'), null);
  saveMealPhoto(s, 7, 'Oats with Berries', null);
  assert.equal(loadMealPhoto(s, 7, 'Oats with Berries'), null);
});

test('only images served by the nutrition service are accepted', () => {
  const s = memoryStorage();
  assert.equal(saveMealPhoto(s, 1, 'x', { url: 'https://api.openverse.org/v1/images/x/thumb/' }), null);
  s.setItem('bebetter.mealPhotos.1', JSON.stringify({ x: { url: 'javascript:alert(1)' } }));
  assert.equal(loadMealPhoto(s, 1, 'x'), null);
  s.setItem('bebetter.mealPhotos.1', '{oops');
  assert.equal(loadMealPhoto(s, 1, 'x'), null);
});
