import test from 'node:test';
import assert from 'node:assert/strict';
import { formatVolume, formatWeight, fromUnit, toUnit } from './units.js';

test('kg stays kg, lb is converted with one decimal', () => {
  assert.equal(toUnit(78.4, 'kg'), 78.4);
  assert.equal(toUnit(78.4, 'lb'), 172.8);
  assert.equal(toUnit(null, 'lb'), null);
});

test('input in lb is stored as kg and survives a round trip', () => {
  assert.equal(fromUnit('172,8', 'lb'), 78.4);
  assert.equal(fromUnit('78.4', 'kg'), 78.4);
  assert.equal(fromUnit('', 'kg'), null);
  assert.equal(fromUnit('abc', 'kg'), null);
});

test('weights and volume are formatted for the chosen unit', () => {
  assert.equal(formatWeight(78.4, 'kg'), '78.4 kg');
  assert.equal(formatWeight(undefined, 'kg'), '–');
  assert.equal(formatVolume(850, 'kg'), '850 kg');
  assert.equal(formatVolume(48200, 'kg'), '48.2 t');
  assert.equal(formatVolume(1000, 'lb'), '2,205 lb');
});
