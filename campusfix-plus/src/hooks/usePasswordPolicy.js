import { useState, useEffect } from 'react';
import { publicApi } from '../services/apiClient';

export default function usePasswordPolicy(enabled = true) {
  const [exact, setExact] = useState(null);
  const [failed, setFailed] = useState(false);
  useEffect(() => {
    if (!enabled) return;
    let active = true;
    publicApi.get('/auth/password-policy').then(({ data }) => {
      if (active) setExact(data.exactSix);
    }).catch(() => { if (active) setFailed(true); });
    return () => { active = false; };
  }, [enabled]);

  const hint = failed ? 'Password policy unavailable. Reload to retry.'
    : exact === null ? 'Loading password policy…'
    : exact ? 'Password must contain exactly 6 characters.'
    : 'Use at least 10 characters and at most 72 UTF-8 bytes.';
  function valid(value) {
    if (exact === null || !value.trim() || value.includes('\0')) return false;
    const length = Array.from(value).length;
    return exact ? length === 6 : length >= 10 && new TextEncoder().encode(value).length <= 72;
  }
  return { hint, valid, ready: exact !== null };
}
