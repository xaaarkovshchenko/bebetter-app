import test from 'node:test';
import assert from 'node:assert/strict';
import {
  EMPTY_FILTER, PANEL_KEYS, activeFilterCount, filterCatalog, groupByMuscle, sortRecords,
} from './catalogFilter.js';

const items = [
  { exerciseId: 'push_up', name: 'Push-Up', muscleGroup: 'chest', equipment: 'bodyweight', advancedOnly: false, favorite: true, fits: true },
  { exerciseId: 'barbell_bench_press', name: 'Barbell Bench Press', muscleGroup: 'chest', equipment: 'barbell', advancedOnly: true, favorite: false, fits: false },
  { exerciseId: 'leg_curl', name: 'Leg Curl', muscleGroup: 'glutes_hamstrings', equipment: 'machine', advancedOnly: false, favorite: false, fits: true },
  { exerciseId: 'leg_press', name: 'Leg Press', muscleGroup: 'quads', equipment: 'machine', advancedOnly: false, favorite: false, fits: true },
];
const ids = list => list.map(i => i.exerciseId);

test('without filters everything is shown', () => {
  assert.deepEqual(ids(filterCatalog(items)), ['push_up', 'barbell_bench_press', 'leg_curl', 'leg_press']);
  assert.equal(activeFilterCount(EMPTY_FILTER), 0);
});

test('search matches all words in any order, ignoring case and hyphens', () => {
  assert.deepEqual(ids(filterCatalog(items, { ...EMPTY_FILTER, query: 'press BENCH' })), ['barbell_bench_press']);
  assert.deepEqual(ids(filterCatalog(items, { ...EMPTY_FILTER, query: 'pushup' })), []);
  assert.deepEqual(ids(filterCatalog(items, { ...EMPTY_FILTER, query: 'push up' })), ['push_up']);
});

test('filters combine', () => {
  const f = { ...EMPTY_FILTER, category: 'chest', level: 'beginner' };
  assert.deepEqual(ids(filterCatalog(items, f)), ['push_up']);
  assert.equal(activeFilterCount(f), 2);
  assert.equal(activeFilterCount(f, PANEL_KEYS), 1);
  assert.deepEqual(ids(filterCatalog(items, { ...EMPTY_FILTER, category: 'legs' })), ['leg_curl', 'leg_press']);
  assert.deepEqual(ids(filterCatalog(items, { ...EMPTY_FILTER, equipment: 'machine' })), ['leg_curl', 'leg_press']);
  assert.deepEqual(ids(filterCatalog(items, { ...EMPTY_FILTER, level: 'advanced' })), ['barbell_bench_press']);
  assert.deepEqual(ids(filterCatalog(items, { ...EMPTY_FILTER, favoritesOnly: true })), ['push_up']);
  assert.deepEqual(ids(filterCatalog(items, { ...EMPTY_FILTER, fitsOnly: true })), ['push_up', 'leg_curl', 'leg_press']);
});

test('groups keep catalog order', () => {
  assert.deepEqual(groupByMuscle(items).map(([g, list]) => [g, list.length]), [['chest', 2], ['glutes_hamstrings', 1], ['quads', 1]]);
});

test('records are sorted by most trained by default', () => {
  const r = [
    { exerciseId: 'a', name: 'Alpha', trainings: 2, last: { date: '2026-12-01' } },
    { exerciseId: 'b', name: 'Beta', trainings: 5, last: { date: '2026-11-01' } },
    { exerciseId: 'c', name: 'Gamma', trainings: 2, last: { date: '2026-12-09' } },
  ];
  assert.deepEqual(ids(sortRecords(r)), ['b', 'c', 'a']);
  assert.deepEqual(ids(sortRecords(r, 'recent')), ['c', 'a', 'b']);
  assert.deepEqual(ids(sortRecords(r, 'name')), ['a', 'b', 'c']);
});
