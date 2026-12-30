// IDs are shared with ComplaintLocation and the V7 check constraint.
const floors = [
  { id: 'GROUND_FLOOR', label: 'Ground Floor' },
  { id: 'FIRST_FLOOR', label: 'First Floor' },
  { id: 'SECOND_FLOOR', label: 'Second Floor' },
  { id: 'THIRD_FLOOR', label: 'Third Floor' },
];

export const CAMPUS = {
  buildings: [
    { id: 'FIRST_YEAR_BLOCK', name: 'First Year Block', floors },
    { id: 'MAIN_BLOCK', name: 'Main Block', floors },
    { id: 'CANTEEN', name: 'Canteen', floors: [] },
    { id: 'MASJID_HALL', name: 'Masjid Hall', floors: [] },
  ],
};

export const EMPTY_LOCATION = { buildingId: '', floorId: '', room: '', landmark: '' };
export const findBuilding = id => CAMPUS.buildings.find(building => building.id === id);

export function locationErrors({ buildingId, floorId, room = '', landmark = '' }) {
  const errors = {};
  const building = findBuilding(buildingId);
  if (!building) errors.buildingId = 'Choose a campus location.';
  if (building?.floors.length) {
    if (!building.floors.some(f => f.id === floorId)) errors.floorId = 'Choose a floor.';
    if (!room.trim()) errors.room = 'Enter a room number.';
    else if (room.trim().length > 32 || !/^[A-Za-z0-9]+(?:[-/][A-Za-z0-9]+)*$/.test(room.trim()))
      errors.room = 'Use up to 32 letters or digits, with optional hyphens or slashes between them.';
  }
  if (landmark.trim().length > 150 || /\p{Cc}/u.test(landmark.trim()))
    errors.landmark = 'Enter up to 150 characters on one line.';
  return errors;
}

export function locationPayload({ buildingId, floorId, room = '', landmark = '' }) {
  return {
    buildingId,
    ...(findBuilding(buildingId)?.floors.length && { floorId, room: room.trim().toUpperCase() }),
    ...(landmark.trim() && { landmark: landmark.trim() }),
  };
}

// Old records can contain free-text names. Never invent a floor or room for a site.
export function buildingName(location) {
  return findBuilding(location?.buildingId)?.name || location?.buildingName || location?.building || location?.buildingId;
}

export function formatLocation(location) {
  if (typeof location === 'string') return location.trim() || 'Location unavailable';
  const site = findBuilding(location?.buildingId);
  const parts = [buildingName(location)];
  if (!site || site.floors.length) {
    parts.push(floors.find(f => f.id === location?.floorId)?.label || location?.floor || location?.floorId);
    const room = location?.room || location?.roomId;
    if (room) parts.push(site ? 'Room ' + String(room).trim().toUpperCase() : room);
  }
  if (typeof location?.landmark === 'string') parts.push(location.landmark.trim());
  return parts.filter(Boolean).join(' — ') || 'Location unavailable';
}
