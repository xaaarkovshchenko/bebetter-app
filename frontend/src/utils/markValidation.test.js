import test from 'node:test';
import assert from 'node:assert/strict';
import {
  initialResultForm, markPayload, resultErrors, resultPayload, upperReps,
} from './markValidation.js';

const weighted = { planExerciseId: 7, bodyweight: false, weight: 20, repTarget: 9, reps: '8-12' };
const bodyweight = { planExerciseId: 8, bodyweight: true, weight: null, repTarget: 12, reps: '12-15' };

test('upper repetition limit from range', () => {
  assert.equal(upperReps('8-12'), 12);
  assert.equal(upperReps('12-15'), 15);
  assert.equal(upperReps(''), null);
});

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
  assert.deepEqual(resultPayload(1, weighted, { weight: '22,5', reps: '10', done: true, allSets: false }),
    { sessionId: 1, planExerciseId: 7, done: true, reps: 10, allSetsTopRange: false, weight: 22.5 });
  assert.deepEqual(resultPayload(1, bodyweight, { weight: '', reps: '15', done: true, allSets: true }),
    { sessionId: 1, planExerciseId: 8, done: true, reps: 15, allSetsTopRange: true });
});

test('form starts with saved result or with the target', () => {
  assert.deepEqual(initialResultForm(weighted), { weight: 20, reps: 9, done: true, allSets: false });
  const saved = { ...weighted, result: { weight: 22.5, reps: 7, targetMet: false, allSetsTopRange: false } };
  assert.deepEqual(initialResultForm(saved), { weight: 22.5, reps: 7, done: false, allSets: false });
});

test('done-only payload still works', () => {
  assert.deepEqual(markPayload(1, weighted, true), { sessionId: 1, planExerciseId: 7, done: true });
  assert.throws(() => markPayload(1, weighted, 'yes'));
});
