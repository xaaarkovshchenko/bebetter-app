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

// ---- Einzelne Sätze ----
import {
  addSet, bestSet, initialSetMode, initialSets, setErrors, setsPayload,
} from './markValidation.js';

const planned = { ...weighted, sets: 3, loadType: 'TOTAL' };

test('set mode follows the saved result, otherwise the last choice', () => {
  assert.equal(initialSetMode(planned, null), 'best');
  assert.equal(initialSetMode(planned, 'sets'), 'sets');
  assert.equal(initialSetMode({ ...planned, result: { weight: 20, reps: 8, sets: [] } }, 'sets'), 'best');
  assert.equal(initialSetMode({ ...planned, result: { weight: 20, reps: 8, sets: [{ number: 1, weight: 20, reps: 8 }] } }, null), 'sets');
});

test('rows start with the planned sets or the saved sets', () => {
  assert.deepEqual(initialSets(planned), [
    { weight: 20, reps: 9, done: false }, { weight: 20, reps: 9, done: false }, { weight: 20, reps: 9, done: false }]);
  const saved = { ...planned, result: { sets: [{ number: 1, weight: 22.5, reps: 7 }, { number: 2, weight: 20, reps: 9 }] } };
  assert.deepEqual(initialSets(saved), [{ weight: 22.5, reps: 7, done: true }, { weight: 20, reps: 9, done: true }]);
  assert.equal(addSet(initialSets(planned)).length, 4);
});

test('only ticked sets are checked and sent', () => {
  const sets = [{ weight: '60', reps: '8', done: true }, { weight: '', reps: '', done: false },
    { weight: '57,5', reps: '8', done: true }];
  assert.deepEqual(setErrors(sets, planned), {});
  assert.deepEqual(setsPayload(1, planned, sets), {
    sessionId: 1, planExerciseId: 7, done: true,
    sets: [{ weight: 60, reps: 8 }, { weight: 57.5, reps: 8 }],
  });
  assert.ok(setErrors(sets.map(s => ({ ...s, done: false })), planned).none);
  assert.ok(setErrors([{ weight: '60', reps: '0', done: true }], planned)[0]);
  assert.deepEqual(setsPayload(1, bodyweight, [{ weight: '', reps: '12', done: true }]).sets, [{ reps: 12 }]);
});

test('best set uses the same rule as records', () => {
  const sets = [{ weight: '50', reps: '10', done: true }, { weight: '55', reps: '8', done: true },
    { weight: '57.5', reps: '5', done: true }, { weight: '100', reps: '10', done: false }];
  assert.deepEqual(bestSet(sets, 'TOTAL'), { weight: 55, reps: 8 });
  assert.deepEqual(bestSet([{ weight: '', reps: '12', done: true }, { weight: '', reps: '15', done: true }], 'BODYWEIGHT'),
    { weight: null, reps: 15 });
  assert.deepEqual(bestSet([{ weight: '20', reps: '8', done: true }, { weight: '15', reps: '6', done: true }], 'ASSISTED'),
    { weight: 15, reps: 6 });
  assert.equal(bestSet([], 'TOTAL'), null);
});
