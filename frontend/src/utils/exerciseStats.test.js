import test from 'node:test';
import assert from 'node:assert/strict';
import {
  currentExerciseId, historyStats, isNewBest, score, sessionSummary, trend, volume, nextOpenExercise,
} from './exerciseStats.js';

const set = (weight, reps, date = '2026-12-10') => ({ weight, reps, date });

test('score uses weight × (1 + reps ÷ 30), bodyweight uses reps', () => {
  assert.equal(score(set(60, 15), 'TOTAL'), 90);
  assert.equal(score(set(null, 12), 'BODYWEIGHT'), 12);
  assert.equal(score(null, 'TOTAL'), null);
});

test('trend compares with last time', () => {
  assert.equal(trend(set(42.5, 10), set(40, 10), 'TOTAL'), 'up');
  assert.equal(trend(set(40, 10), set(40, 10), 'TOTAL'), 'same');
  assert.equal(trend(set(40, 8), set(40, 10), 'TOTAL'), 'down');
  assert.equal(trend(set(20, 8), set(25, 8), 'ASSISTED'), 'up');   // less assistance is better
  assert.equal(trend(set(40, 10), null, 'TOTAL'), null);
});

test('new best only when an earlier result exists', () => {
  const today = set(45, 10, '2026-12-12');
  assert.equal(isNewBest({ result: today, best: { ...today }, previous: set(40, 10) }), true);
  assert.equal(isNewBest({ result: today, best: { ...today }, previous: null }), false);
  assert.equal(isNewBest({ result: today, best: set(50, 10), previous: set(40, 10) }), false);
});

test('volume counts both hands for dumbbells and ignores bodyweight', () => {
  assert.equal(volume({ result: set(20, 10), sets: 3, loadType: 'PER_HAND' }), 1200);
  assert.equal(volume({ result: set(50, 10), sets: 3, loadType: 'TOTAL' }), 1500);
  assert.equal(volume({ result: set(null, 15), sets: 3, loadType: 'BODYWEIGHT' }), 0);
});

test('session summary adds up recorded exercises only', () => {
  const session = {
    exercises: [
      { result: set(50, 10, '2026-12-12'), best: set(50, 10, '2026-12-12'), previous: set(45, 10), sets: 3, loadType: 'TOTAL', kcal: 30 },
      { result: set(null, 15), best: set(null, 20), previous: set(null, 15), sets: 2, loadType: 'BODYWEIGHT', kcal: 12 },
      { result: null, sets: 3, loadType: 'TOTAL', kcal: null },
    ],
  };
  assert.deepEqual(sessionSummary(session),
    { exercises: 2, sets: 5, volume: 1500, newBests: 1, improved: 1, kcal: 42 });
  assert.equal(sessionSummary({ exercises: [{ result: set(1, 1), sets: 1, loadType: 'TOTAL', kcal: null }] }).kcal, null);
});

test('current exercise is the first one without entry in an open session', () => {
  const s = { available: true, exercises: [{ planExerciseId: 1, mark: {} }, { planExerciseId: 2, mark: null }] };
  assert.equal(currentExerciseId(s), 2);
  assert.equal(currentExerciseId({ ...s, available: false }), null);
});

test('history stats for the chosen weeks', () => {
  const points = [
    { date: '2026-09-01', value: 50, kcal: 20 },
    { date: '2026-11-20', value: 60, kcal: 25 },
    { date: '2026-12-10', value: 66, kcal: 26 },
  ];
  const s = historyStats(points, '2026-12-12', 4);
  assert.equal(s.points.length, 2);
  assert.equal(s.top, 66);
  assert.equal(s.gain, 6);
  assert.equal(s.gainPercent, 10);
  assert.equal(s.kcal, 51);
  assert.equal(historyStats([], '2026-12-12', 4).gain, null);
});

test('next open exercise skips recorded ones and wraps around', () => {
  const session = { exercises: [
    { planExerciseId: 1, mark: null }, { planExerciseId: 2, mark: {} },
    { planExerciseId: 3, mark: null }, { planExerciseId: 4, mark: {} },
  ] };
  assert.equal(nextOpenExercise(session, 1).planExerciseId, 3);
  assert.equal(nextOpenExercise(session, 3).planExerciseId, 1);
  assert.equal(nextOpenExercise({ exercises: [{ planExerciseId: 1, mark: null }] }, 1), null);
});
