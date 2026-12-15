import test from 'node:test';
import assert from 'node:assert/strict';
import { formatVolume, formatWeight, parseKg, roundKg } from './units.js';

test('weights are rounded to one decimal in kg', () => {
  assert.equal(roundKg(78.44), 78.4);
  assert.equal(roundKg(null), null);
  assert.equal(roundKg('abc'), null);
});

test('input is read as kg, comma allowed', () => {
  assert.equal(parseKg('78,4'), 78.4);
  assert.equal(parseKg('78.4'), 78.4);
  assert.equal(parseKg(''), null);
  assert.equal(parseKg('abc'), null);
});

test('weights and volume are formatted in kg and t', () => {
  assert.equal(formatWeight(78.4), '78.4 kg');
  assert.equal(formatWeight(undefined), '–');
  assert.equal(formatVolume(850), '850 kg');
  assert.equal(formatVolume(48200), '48.2 t');
});
