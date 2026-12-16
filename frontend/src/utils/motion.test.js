import test from 'node:test';
import assert from 'node:assert/strict';
import { countFrame, easeOutCubic } from './motion.js';

test('easeOutCubic beginnt bei 0 und endet bei 1', () => {
  assert.equal(easeOutCubic(0), 0);
  assert.equal(easeOutCubic(1), 1);
  assert.ok(easeOutCubic(0.5) > 0.5);
});

test('countFrame zählt vom Start zum Ziel und bleibt in den Grenzen', () => {
  assert.equal(countFrame(0, 200, 0), 0);
  assert.equal(countFrame(0, 200, 1), 200);
  assert.equal(countFrame(0, 200, 2), 200);
  assert.equal(countFrame(50, 10, 1), 10);
  assert.ok(countFrame(0, 100, 0.5) > 50);
});
