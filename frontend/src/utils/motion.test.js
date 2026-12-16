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

test('Schalter: Standard an, „off“ schaltet ab und setzt data-motion', async () => {
  const store = new Map();
  globalThis.localStorage = { getItem: k => store.get(k) ?? null, setItem: (k, v) => store.set(k, v) };
  globalThis.document = { documentElement: { dataset: {} } };
  const { applyMotion, motionSetting, prefersReducedMotion } = await import('./motion.js');
  assert.equal(motionSetting(), true);
  applyMotion(false);
  assert.equal(motionSetting(), false);
  assert.equal(document.documentElement.dataset.motion, 'off');
  assert.equal(prefersReducedMotion(), true);
  applyMotion(true);
  assert.equal(document.documentElement.dataset.motion, 'on');
  delete globalThis.localStorage;
  delete globalThis.document;
});
