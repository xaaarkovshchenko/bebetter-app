import test from 'node:test';
import assert from 'node:assert/strict';
import {
  initialResultForm, markPayload, resultErrors, resultPayload,
  stepValue, weightStep,
} from './markValidation.js';

const weighted = { planExerciseId: 7, bodyweight: false, weight: 20, repTarget: 9, reps: '8-12' };
const bodyweight = { planExerciseId: 8, bodyweight: true, weight: null, repTarget: 12, reps: '12-15' };

test('reps outside the target range are allowed', () => {
  assert.deepEqual(resultErrors({ weight: '20', reps: '6' }, weighted), {});
});

test('weight is required for weighted exercises, not for bodyweight', () => {
  assert.ok(resultErrors({ weight: '', reps: '10' }, weighted).weight);
  assert.deepEqual(resultErrors({ weight: '', reps: '10' }, bodyweight), {});
});

test('invalid values are rejected', () => {
  assert.ok(resultErrors({ weight: '20', reps: '0' }, weighted).reps);
  assert.ok(resultErrors({ weight: '20', reps: '201' }, weighted).reps);
  assert.ok(resultErrors({ weight: '20', reps: 'ten' }, weighted).reps);
  assert.ok(resultErrors({ weight: '600', reps: '10' }, weighted).weight);
  assert.ok(resultErrors({ weight: '3.333', reps: '10' }, weighted).weight);
});

test('payload uses decimal comma and omits weight for bodyweight', () => {
  assert.deepEqual(resultPayload(1, weighted, { weight: '22,5', reps: '10' }),
    { sessionId: 1, planExerciseId: 7, done: true, reps: 10, weight: 22.5 });
  assert.deepEqual(resultPayload(1, bodyweight, { weight: '', reps: '15' }),
    { sessionId: 1, planExerciseId: 8, done: true, reps: 15 });
});

test('form starts with saved result or with the target', () => {
  assert.deepEqual(initialResultForm(weighted), { weight: 20, reps: 9 });
  const saved = { ...weighted, result: { weight: 22.5, reps: 7, targetMet: false, allSetsTopRange: false } };
  assert.deepEqual(initialResultForm(saved), { weight: 22.5, reps: 7 });
});

test('done-only payload still works', () => {
  assert.deepEqual(markPayload(1, weighted, true), { sessionId: 1, planExerciseId: 7, done: true });
  assert.throws(() => markPayload(1, weighted, 'yes'));
});

test('stepper changes weight and reps, never below zero', () => {
  assert.equal(weightStep('PER_HAND'), 1);
  assert.equal(weightStep('TOTAL'), 2.5);
  assert.equal(stepValue('7', 1, true), '8');
  assert.equal(stepValue('22,5', 2.5, true), '25');
  assert.equal(stepValue('1', -2.5, true), '0');
  assert.equal(stepValue('', 1), '1');
  assert.equal(stepValue('10', -1), '9');
});
