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
