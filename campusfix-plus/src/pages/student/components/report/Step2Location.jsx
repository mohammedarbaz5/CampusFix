import FormField from '../../../../components/ui/FormField';
import Select from '../../../../components/ui/Select';
import Input from '../../../../components/ui/Input';
import { CAMPUS, EMPTY_LOCATION, findBuilding } from '../../../../constants/campus';

export default function Step2Location({ location, onChange, errors }) {
  const building = findBuilding(location.buildingId);
  return (
    <div className="space-y-4">
      <FormField label="Campus location" required error={errors.buildingId}>
        <Select
          name="buildingId" required placeholder="Choose a location"
          value={location.buildingId} error={errors.buildingId}
          onChange={e => onChange({ ...EMPTY_LOCATION, buildingId: e.target.value })}
          options={CAMPUS.buildings.map(b => ({ value: b.id, label: b.name }))}
        />
      </FormField>
      {building?.floors.length > 0 && (
        <div className="grid gap-4 sm:grid-cols-2">
          <FormField label="Floor" required error={errors.floorId}>
            <Select
              name="floorId" required placeholder="Choose a floor"
              value={location.floorId} error={errors.floorId}
              onChange={e => onChange({ ...location, floorId: e.target.value, room: '' })}
              options={building.floors.map(f => ({ value: f.id, label: f.label }))}
            />
          </FormField>
          <FormField label="Room number" required error={errors.room}>
            <Input
              name="room" required disabled={!location.floorId} maxLength={32} placeholder="e.g. 101 or B-204"
              value={location.room} error={errors.room}
              onChange={e => onChange({ ...location, room: e.target.value })}
            />
          </FormField>
        </div>
      )}
      {building && (
        <FormField label="Landmark or directions (optional)" error={errors.landmark}
          hint="Help staff find the exact spot, for example, near the water dispenser.">
          <Input
            name="landmark" maxLength={150} value={location.landmark} error={errors.landmark}
            onChange={e => onChange({ ...location, landmark: e.target.value })}
          />
        </FormField>
      )}
    </div>
  );
}
