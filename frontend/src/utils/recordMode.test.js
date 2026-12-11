import test from 'node:test';
import assert from 'node:assert/strict';
import { headlineRecord, otherRecord } from './recordMode.js';

const rec = {
  best: { weight: 60, reps: 30, date: '2026-12-07' },
  heaviest: { weight: 90, reps: 10, date: '2026-12-09' },
};

test('headline record follows the mode', () => {
  assert.equal(headlineRecord(rec, 'e1rm').weight, 60);
  assert.equal(headlineRecord(rec, 'weight').weight, 90);
  assert.equal(headlineRecord({ best: rec.best }, 'weight').weight, 60);
});

test('other record only when it differs', () => {
  assert.deepEqual(otherRecord(rec, 'e1rm'), { label: 'Heaviest', result: rec.heaviest });
  assert.deepEqual(otherRecord(rec, 'weight'), { label: 'Best set', result: rec.best });
  assert.equal(otherRecord({ best: rec.best, heaviest: { ...rec.best } }, 'e1rm'), null);
});
