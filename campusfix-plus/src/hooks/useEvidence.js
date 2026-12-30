import { useEffect, useState } from 'react';
import api from '../services/apiClient';

// Fetch restricted photos with the bearer token. Never place it in an image URL.
export function useEvidence(sources) {
  const keys = JSON.stringify(sources);
  const [resolved, setResolved] = useState({});
  useEffect(() => {
    const controller = new AbortController();
    const urls = [];
    queueMicrotask(() => { if (!controller.signal.aborted) setResolved({}); });
    for (const src of new Set(JSON.parse(keys))) {
      if (!src) continue;
      const path = src.startsWith('/evidence/') ? src : '/evidence/' + src;
      if (!/^\/evidence\/[a-f0-9-]{36}$/i.test(path)) continue;
      api.get(path, { responseType: 'blob', signal: controller.signal }).then(({ data }) => {
        if (controller.signal.aborted) return;
        const url = URL.createObjectURL(data);
        urls.push(url);
        setResolved(prev => ({ ...prev, [src]: url }));
      }).catch(() => {
        if (!controller.signal.aborted) setResolved(prev => ({ ...prev, [src]: null }));
      });
    }
    return () => {
      controller.abort();
      urls.forEach(url => URL.revokeObjectURL(url));
    };
  }, [keys]);
  return src => /^(https?:|data:image\/|blob:)/.test(src) ? src : resolved[src];
}
