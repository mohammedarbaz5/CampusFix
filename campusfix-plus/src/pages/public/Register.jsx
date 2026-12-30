import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { ArrowRight, CheckCircle2, UserPlus } from 'lucide-react';
import { academicDepartments, submitAccountRequest } from '../../services/authService';
import { useAuth } from '../../hooks/useAuth';
import { useToast } from '../../hooks/useToast';
import usePasswordPolicy from '../../hooks/usePasswordPolicy';
import Card from '../../components/ui/Card';
import FormField from '../../components/ui/FormField';
import Input from '../../components/ui/Input';
import Select from '../../components/ui/Select';
import PasswordInput from '../../components/ui/PasswordInput';
import Button from '../../components/ui/Button';
import RequestAccount from './RequestAccount';

const types = ['Student', 'Staff', 'Admin'];

export default function Register() {
  const [params, setParams] = useSearchParams();
  const active = types.findIndex(type => type.toLowerCase() === params.get('type'));
  const selected = active < 0 ? 0 : active;
  const [submitting, setSubmitting] = useState(false);

  function select(index) {
    setParams(index === 0 ? {} : { type: types[index].toLowerCase() }, { replace: true });
  }

  function move(event) {
    const index = {
      ArrowRight: (selected + 1) % types.length,
      ArrowLeft: (selected + types.length - 1) % types.length,
      Home: 0,
      End: types.length - 1,
    }[event.key];
    if (index === undefined || submitting) return;
    event.preventDefault();
    event.currentTarget.children[index].focus();
    select(index);
  }

  return (
    <div className="mx-auto max-w-xl px-4 py-8 sm:px-6 sm:py-10">
      <Card className="p-5 sm:p-8">
        <h1 className="flex items-center gap-2.5 text-2xl font-extrabold tracking-tight text-slate-900">
          <UserPlus className="h-6 w-6 shrink-0 text-primary-700" aria-hidden="true" />
          Create an Account
        </h1>
        <div role="tablist" aria-label="Account type" onKeyDown={move}
          className="my-5 grid grid-cols-3 gap-1 rounded-xl bg-slate-100 p-1">
          {types.map((type, index) => (
            <button key={type} type="button" role="tab" id={'tab-' + type}
              aria-selected={selected === index} aria-controls={'panel-' + type}
              tabIndex={selected === index ? 0 : -1} disabled={submitting}
              onClick={() => select(index)}
              className={`rounded-lg py-2.5 text-sm font-semibold transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary-600 ${selected === index
                ? 'bg-primary-600 text-white shadow-sm'
                : 'text-slate-600 hover:bg-white hover:text-primary-700'}`}>
              {type}
            </button>
          ))}
        </div>
        {types.map((type, index) => (
          <div key={type} id={'panel-' + type} role="tabpanel" aria-labelledby={'tab-' + type} hidden={selected !== index}>
            {selected === index && <AccountForm type={type} submitting={submitting} setSubmitting={setSubmitting} />}
          </div>
        ))}
        <p className="mt-5 text-center text-sm text-slate-600">
          Already have an account? <Link to="/login" className="font-semibold text-primary-700 hover:underline">Log in</Link>
        </p>
      </Card>
    </div>
  );
}

function AccountForm({ type, submitting, setSubmitting }) {
  const student = type === 'Student';
  const { register } = useAuth();
  const { toast } = useToast();
  const navigate = useNavigate();
  const [sent, setSent] = useState(false);
  const [errors, setErrors] = useState({});
  const [departments, setDepartments] = useState(null);
  const policy = usePasswordPolicy(student);

  useEffect(() => {
    if (!student) return;
    let active = true;
    academicDepartments().then(rows => {
      if (active) setDepartments(rows.map(({ code, name }) => ({ value: code, label: name })));
    }).catch(() => { if (active) setDepartments([]); });
    return () => { active = false; };
  }, [student]);

  async function submit(event) {
    event.preventDefault();
    const form = event.currentTarget;
    const data = Object.fromEntries(new FormData(form));
    const invalid = {};
    for (const control of form.elements) {
      if (control.required && !control.value.trim()) {
        invalid[control.name] = control.name === 'department' ? 'Select a department.' : control.placeholder + '.';
      }
    }
    if (data.email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(data.email)) invalid.email = 'Enter a valid email address.';
    if (student) {
      if (!policy.valid(data.password)) invalid.password = policy.hint;
      if (data.confirmPassword !== data.password) invalid.confirmPassword = 'Passwords do not match.';
    }
    setErrors(invalid);
    if (Object.keys(invalid).length) {
      Array.from(form.elements).find(control => invalid[control.name])?.focus();
      return;
    }

    setSubmitting(true);
    try {
      if (student) {
        const account = await register(data);
        toast.success(`Account created! Welcome, ${account.name}.`);
        navigate('/student/dashboard', { replace: true });
      } else {
        await submitAccountRequest({ ...data, requestedType: type.toUpperCase() });
        setSent(true);
      }
    } catch (err) {
      setErrors({ form: err.message });
    } finally {
      setSubmitting(false);
    }
  }

  if (sent) return (
    <div role="status" className="flex items-start gap-3 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-900">
      <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0" aria-hidden="true" />
      Your account request has been submitted successfully. Please wait for Super Admin approval.
    </div>
  );

  return (
    <form onSubmit={submit} noValidate aria-busy={submitting} className="space-y-4"
      onChange={event => {
        const name = event.target.name;
        if (errors[name] || errors.form) setErrors({ ...errors, [name]: undefined, form: undefined });
      }}>
      {!student && (
        <div>
          <h2 className="text-lg font-bold text-slate-900">
            {type === 'Staff' ? 'Staff Account Request' : 'Administrator Account Request'}
          </h2>
          <p className="mt-1 text-sm leading-relaxed text-slate-600">
            {type === 'Staff'
              ? 'Submit your details to request a staff account. Your request will be reviewed by the Super Admin.'
              : 'Administrator accounts require Super Admin approval. Submit your details to request authorized access.'}
          </p>
        </div>
      )}
      <FormField label="Full Name" required error={errors.name}>
        <Input name="name" autoComplete="name" placeholder="Enter full name" maxLength={120} required error={errors.name} />
      </FormField>
      <div className="grid gap-4 sm:grid-cols-2">
        <FormField label={student ? 'Campus Email' : 'Official Email'} required error={errors.email}>
          <Input name="email" type="email" autoComplete="email" maxLength={254} required error={errors.email}
            placeholder={student ? 'Enter campus email' : 'Enter official email'} />
        </FormField>
        {student ? (
          <FormField label="Student ID / Roll No." required error={errors.rollNumber}>
            <Input name="rollNumber" placeholder="Enter roll number" maxLength={64} required error={errors.rollNumber} />
          </FormField>
        ) : (
          <FormField label="Employee ID" required={type === 'Staff'} error={errors.employeeId}>
            <Input name="employeeId" placeholder="Enter employee ID" maxLength={64} required={type === 'Staff'} error={errors.employeeId} />
          </FormField>
        )}
      </div>
      {student ? (
        <>
          <FormField label="Academic Department" required htmlFor="academic-department"
            error={departments?.length === 0 ? 'Departments unavailable. Reload to retry.' : errors.department}>
            <Select name="department" required defaultValue="" options={departments ?? []} error={errors.department}
              disabled={!departments?.length} placeholder={departments ? 'Select department' : 'Loading departments…'} />
          </FormField>
          <div className="grid gap-4 sm:grid-cols-2">
            <FormField label="Password" required error={errors.password}>
              <PasswordInput name="password" required placeholder="Enter password" error={errors.password} />
            </FormField>
            <FormField label="Confirm Password" required error={errors.confirmPassword}>
              <PasswordInput name="confirmPassword" required placeholder="Confirm password" error={errors.confirmPassword} />
            </FormField>
          </div>
          {!errors.password && <p className="text-xs text-slate-600">{policy.hint}</p>}
        </>
      ) : <RequestAccount staff={type === 'Staff'} errors={errors} />}
      {errors.form && <p role="alert" className="rounded-lg border border-rose-200 bg-rose-50 p-3 text-sm text-rose-700">{errors.form}</p>}
      <Button type="submit" disabled={student && (!departments?.length || !policy.ready)} loading={submitting}
        fullWidth className="min-h-11" iconRight={ArrowRight}>
        {student ? 'Create Student Account' : `Submit ${type} Account Request`}
      </Button>
    </form>
  );
}
