import test from 'node:test';
import assert from 'node:assert/strict';
import { change, inRange, tone, toGoal } from './weightTrend.js';

const entries = [
  { date: '2026-09-01', weight: 82 },
  { date: '2026-11-01', weight: 80 },
  { date: '2026-12-10', weight: 78.4 },
];

test('range keeps only entries of the chosen period', () => {
  assert.equal(inRange(entries, '2026-12-14', 56).length, 2);
  assert.equal(inRange(entries, '2026-12-14', null).length, 3);
});

test('change needs two entries', () => {
  assert.equal(change(entries), -3.6);
  assert.equal(change(entries.slice(0, 1)), null);
});

test('colour follows the training goal', () => {
  assert.equal(tone(-1.6, 'fat_loss'), 'good');
  assert.equal(tone(-1.6, 'muscle_gain'), 'bad');
  assert.equal(tone(1.2, 'muscle_gain'), 'good');
  assert.equal(tone(1.2, 'health'), 'neutral');
  assert.equal(tone(null, 'fat_loss'), 'neutral');
});

test('distance to goal weight', () => {
  assert.equal(toGoal(78.4, 76), 2.4);
  assert.equal(toGoal(78.4, null), null);
});
