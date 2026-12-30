import { useState, forwardRef } from 'react';
import { Eye, EyeOff } from 'lucide-react';

export default forwardRef(function PasswordInput({ error, ...props }, ref) {
  const [visible, setVisible] = useState(false);
  return (
    <div className="relative">
      <input ref={ref} className="input-base pr-10" type={visible ? 'text' : 'password'}
        autoComplete="new-password" aria-invalid={Boolean(error)} {...props} />
      <button type="button" aria-label={visible ? 'Hide password' : 'Show password'}
        className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-500" onClick={() => setVisible(!visible)}>
        {visible ? <EyeOff size={16} /> : <Eye size={16} />}
      </button>
    </div>
  );
});
