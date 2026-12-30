import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { changePassword } from '../../services/authService';
import usePasswordPolicy from '../../hooks/usePasswordPolicy';
import FormField from '../../components/ui/FormField';
import PasswordInput from '../../components/ui/PasswordInput';
import Button from '../../components/ui/Button';
import Card from '../../components/ui/Card';

export default function ChangePassword() {
  const policy = usePasswordPolicy();
  const navigate = useNavigate();
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  async function submit(event) {
    event.preventDefault();
    const { current, password, confirm } = Object.fromEntries(new FormData(event.currentTarget));
    if (!policy.valid(password)) return setError(policy.hint);
    if (password !== confirm) return setError('Passwords do not match.');
    setBusy(true);
    try {
      await changePassword(current, password);
      navigate('/login', { replace: true });
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }
  return (
    <div className="mx-auto max-w-lg px-4 py-10">
      <Card className="p-6">
        <h1 className="text-xl font-bold">Change Password</h1>
        <form className="mt-4 space-y-4" onSubmit={submit}>
          <FormField label="Current Password" required>
            <PasswordInput required name="current" placeholder="Enter password" autoComplete="current-password" />
          </FormField>
          <FormField label="New Password" hint={policy.hint} required>
            <PasswordInput required name="password" placeholder="Enter new password" />
          </FormField>
          <FormField label="Confirm Password" required>
            <PasswordInput required name="confirm" placeholder="Confirm password" />
          </FormField>
          {error && <p role="alert" className="text-sm text-rose-700">{error}</p>}
          <Button type="submit" loading={busy}>Update password and sign out</Button>
        </form>
      </Card>
    </div>
  );
}
