import FormField from '../../components/ui/FormField';
import Input from '../../components/ui/Input';
import Select from '../../components/ui/Select';
import Textarea from '../../components/ui/Textarea';
import { ALL_DEPARTMENTS, DEPARTMENT_META } from '../../constants/departments';

const departments = ALL_DEPARTMENTS.map(value => ({ value, label: DEPARTMENT_META[value].label }));

export default function RequestAccount({ staff, errors }) {
  return (
    <>
      <div className="grid gap-4 sm:grid-cols-2">
        <FormField label="Department" required={staff} error={errors.department}>
          <Select name="department" defaultValue="" required={staff} error={errors.department}
            options={[{ value: '', label: 'Select department' }, ...departments]} />
        </FormField>
        <FormField label="Designation" required error={errors.designation}>
          <Input name="designation" autoComplete="organization-title" placeholder="Enter designation"
            maxLength={120} required error={errors.designation} />
        </FormField>
      </div>
      <FormField label={staff ? 'Reason for Account Request' : 'Reason for Administrative Access'}
        required error={errors.reason}>
        <Textarea name="reason" rows={3} maxLength={1500} required error={errors.reason}
          placeholder={staff ? 'Enter reason for account request' : 'Enter reason for administrative access'} />
      </FormField>
    </>
  );
}
