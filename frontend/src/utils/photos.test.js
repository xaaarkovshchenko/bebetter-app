import test from 'node:test';
import assert from 'node:assert/strict';
import { cleanQuery, photoCredit, photoErrorMessage, photoSearchPath } from './photos.js';

test('cleanQuery trims and collapses spaces', () => {
  assert.equal(cleanQuery('  healthy   salad '), 'healthy salad');
  assert.equal(cleanQuery(null), '');
});

test('photoSearchPath encodes query and options', () => {
  assert.equal(photoSearchPath(' oats & berries '), '/photos/search?query=oats+%26+berries&perPage=12');
  assert.equal(photoSearchPath('gym', { perPage: 6, orientation: 'landscape' }),
    '/photos/search?query=gym&perPage=6&orientation=landscape');
});

test('photoCredit names the photographer and Pexels', () => {
  assert.equal(photoCredit({ photographer: 'Jane Doe' }), 'Photo by Jane Doe on Pexels');
  assert.equal(photoCredit({}), 'Photo from Pexels');
});

test('photoErrorMessage explains limit and missing setup', () => {
  assert.match(photoErrorMessage({ status: 429 }), /Too many/);
  assert.equal(photoErrorMessage({ status: 503, message: 'Photo search is not set up.' }), 'Photo search is not set up.');
  assert.match(photoErrorMessage({}), /failed/);
});

import { imageProvider, loadMealPhoto, saveMealPhoto } from './photos.js';

function memoryStorage() {
  const data = new Map();
  return { getItem: k => data.get(k) ?? null, setItem: (k, v) => data.set(k, v), removeItem: k => data.delete(k) };
}

test('meal photo is stored per user and dish, and can be reset', () => {
  const s = memoryStorage();
  const photo = { id: 1, medium: 'https://images.pexels.com/m.jpg', photographer: 'Jane', extra: 'dropped' };
  saveMealPhoto(s, 7, 'Oats with Berries', photo);
  assert.deepEqual(loadMealPhoto(s, 7, ' oats  with berries '),
    { id: 1, medium: 'https://images.pexels.com/m.jpg', photographer: 'Jane' });
  assert.equal(loadMealPhoto(s, 8, 'Oats with Berries'), null);
  assert.equal(loadMealPhoto(s, 7, 'Soup'), null);
  saveMealPhoto(s, 7, 'Oats with Berries', null);
  assert.equal(loadMealPhoto(s, 7, 'Oats with Berries'), null);
});

test('broken or unsafe stored meal photos are ignored', () => {
  const s = memoryStorage();
  s.setItem('bebetter.mealPhotos.1', '{oops');
  assert.equal(loadMealPhoto(s, 1, 'x'), null);
  s.setItem('bebetter.mealPhotos.1', JSON.stringify({ x: { medium: 'javascript:alert(1)' } }));
  assert.equal(loadMealPhoto(s, 1, 'x'), null);
});

test('imageProvider keeps Pixabay credit for older images', () => {
  assert.equal(imageProvider('https://pixabay.com/photos/rice-1/').name, 'Pixabay');
  assert.equal(imageProvider('https://www.pexels.com/photo/rice-1/').name, 'Pexels');
});
