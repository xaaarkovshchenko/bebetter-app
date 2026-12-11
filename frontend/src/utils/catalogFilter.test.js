import test from 'node:test';
import assert from 'node:assert/strict';
import { EMPTY_FILTER, activeFilterCount, filterCatalog, groupByMuscle } from './catalogFilter.js';

const items = [
  { exerciseId: 'push_up', name: 'Push-Up', muscleGroup: 'chest', equipment: 'bodyweight', advancedOnly: false, favorite: true, fits: true },
  { exerciseId: 'barbell_bench_press', name: 'Barbell Bench Press', muscleGroup: 'chest', equipment: 'barbell', advancedOnly: true, favorite: false, fits: false },
  { exerciseId: 'leg_press', name: 'Leg Press', muscleGroup: 'quads', equipment: 'machine', advancedOnly: false, favorite: false, fits: true },
];
const ids = list => list.map(i => i.exerciseId);

test('without filters everything is shown', () => {
  assert.deepEqual(ids(filterCatalog(items)), ['push_up', 'barbell_bench_press', 'leg_press']);
  assert.equal(activeFilterCount(EMPTY_FILTER), 0);
});

test('search matches all words in any order, ignoring case and hyphens', () => {
  assert.deepEqual(ids(filterCatalog(items, { ...EMPTY_FILTER, query: 'press BENCH' })), ['barbell_bench_press']);
  assert.deepEqual(ids(filterCatalog(items, { ...EMPTY_FILTER, query: 'pushup' })), []);
  assert.deepEqual(ids(filterCatalog(items, { ...EMPTY_FILTER, query: 'push up' })), ['push_up']);
});

test('filters combine', () => {
  const f = { ...EMPTY_FILTER, group: 'chest', level: 'beginner' };
  assert.deepEqual(ids(filterCatalog(items, f)), ['push_up']);
  assert.equal(activeFilterCount(f), 2);
  assert.deepEqual(ids(filterCatalog(items, { ...EMPTY_FILTER, equipment: 'machine' })), ['leg_press']);
  assert.deepEqual(ids(filterCatalog(items, { ...EMPTY_FILTER, level: 'advanced' })), ['barbell_bench_press']);
  assert.deepEqual(ids(filterCatalog(items, { ...EMPTY_FILTER, favoritesOnly: true })), ['push_up']);
  assert.deepEqual(ids(filterCatalog(items, { ...EMPTY_FILTER, fitsOnly: true })), ['push_up', 'leg_press']);
});

test('groups keep catalog order', () => {
  assert.deepEqual(groupByMuscle(items).map(([g, list]) => [g, list.length]), [['chest', 2], ['quads', 1]]);
});
