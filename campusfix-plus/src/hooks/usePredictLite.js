import { useEffect, useState } from 'react';
import { readInsights } from '../services/predictLiteService';

export default function usePredictLite(path, params, revision = 0) {
  const [result, setResult] = useState({});
  const [attempt, setAttempt] = useState(0);
  const query = new URLSearchParams(Object.entries(params).filter(([, value]) => value !== '' && value != null)).toString();
  const key = [path, query, revision, attempt].join('|');

  useEffect(() => {
    const controller = new AbortController();
    readInsights(path, new URLSearchParams(query), controller.signal)
      .then(data => { if (!controller.signal.aborted) setResult({ key, path, query, data }); })
      .catch(error => { if (!controller.signal.aborted) setResult({ key, error: error.message }); });
    return () => controller.abort();
  }, [key, path, query]);

  const current = result.key === key;
  const previous = result.path === path && result.query === query ? result.data : null;
  return { ...(current ? result : { data: previous }), loading: !current, retry: () => setAttempt(n => n + 1) };
}
