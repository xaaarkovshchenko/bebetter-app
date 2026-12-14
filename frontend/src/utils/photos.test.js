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

import { loadMotivationPhoto, saveMotivationPhoto } from './photos.js';

function memoryStorage() {
  const data = new Map();
  return { getItem: k => data.get(k) ?? null, setItem: (k, v) => data.set(k, v), removeItem: k => data.delete(k) };
}

test('motivation photo is stored per user and can be removed', () => {
  const s = memoryStorage();
  const photo = { id: 1, medium: 'https://images.pexels.com/m.jpg', large: 'https://images.pexels.com/l.jpg',
    photographer: 'Jane', extra: 'dropped' };
  saveMotivationPhoto(s, 7, photo);
  assert.deepEqual(loadMotivationPhoto(s, 7),
    { id: 1, medium: 'https://images.pexels.com/m.jpg', large: 'https://images.pexels.com/l.jpg', photographer: 'Jane' });
  assert.equal(loadMotivationPhoto(s, 8), null);
  saveMotivationPhoto(s, 7, null);
  assert.equal(loadMotivationPhoto(s, 7), null);
});

test('broken or non-https stored data is ignored', () => {
  const s = memoryStorage();
  s.setItem('bebetter.motivationPhoto.1', '{oops');
  assert.equal(loadMotivationPhoto(s, 1), null);
  s.setItem('bebetter.motivationPhoto.1', JSON.stringify({ medium: 'javascript:alert(1)' }));
  assert.equal(loadMotivationPhoto(s, 1), null);
});
