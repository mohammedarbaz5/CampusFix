import test from 'node:test';
import assert from 'node:assert/strict';
import { CAMPUS, EMPTY_LOCATION, formatLocation, locationErrors, locationPayload } from '../src/constants/campus.js';

test('both blocks require a listed floor and a valid room', () => {
  assert.ok(locationErrors(EMPTY_LOCATION).buildingId);
  assert.ok(locationErrors({ buildingId: 'unknown' }).buildingId);
  for (const buildingId of ['FIRST_YEAR_BLOCK', 'MAIN_BLOCK']) {
    assert.deepEqual(Object.keys(locationErrors({ buildingId })), ['floorId', 'room']);
    for (const floorId of ['GROUND_FLOOR', 'FIRST_FLOOR', 'SECOND_FLOOR', 'THIRD_FLOOR']) {
      const location = { buildingId, floorId, room: ' b-12/a ', landmark: ' East door ' };
      assert.deepEqual(locationErrors(location), {});
      assert.deepEqual(locationPayload(location), { buildingId, floorId, room: 'B-12/A', landmark: 'East door' });
      assert.equal(formatLocation(location), formatLocation(locationPayload(location)));
      for (const room of [' ', '1--2', 'A B', '/1', 'A'.repeat(33)])
        assert.ok(locationErrors({ ...location, room }).room);
      assert.ok(locationErrors({ ...location, floorId: 'FIFTH_FLOOR' }).floorId);
    }
  }
});

test('standalone sites never send stale floor or room fields', () => {
  assert.equal(CAMPUS.buildings.length, 4);
  for (const buildingId of ['CANTEEN', 'MASJID_HALL']) {
    const draft = { buildingId, room: '101', floorId: 'GROUND_FLOOR', landmark: ' ' };
    assert.deepEqual(locationErrors({ buildingId }), {});
    assert.deepEqual(locationPayload(draft), { buildingId });
    assert.equal(formatLocation(draft), formatLocation({ buildingId }));
    for (const landmark of ['x'.repeat(151), 'two\nlines'])
      assert.ok(locationErrors({ buildingId, landmark }).landmark);
  }
});

test('structured and historical locations produce readable labels', () => {
  assert.equal(formatLocation({ buildingId: 'MAIN_BLOCK', floorId: 'FIRST_FLOOR', room: 'a-101' }),
    'Main Block — First Floor — Room A-101');
  assert.equal(formatLocation({ buildingId: 'MASJID_HALL', landmark: 'East entrance' }), 'Masjid Hall — East entrance');
  assert.equal(formatLocation({ buildingId: 'CANTEEN' }), 'Canteen');
  assert.equal(formatLocation({ buildingName: 'Old Library', floor: 'Ground', room: 'Reception' }),
    'Old Library — Ground — Reception');
  assert.equal(formatLocation({ building: 'Legacy block' }), 'Legacy block');
  assert.equal(formatLocation('South wing'), 'South wing');
  assert.equal(formatLocation(null), 'Location unavailable');
});
