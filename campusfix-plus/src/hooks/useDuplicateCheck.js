import { useRef, useState } from 'react';
import { checkDuplicate, uploadEvidenceFile } from '../services/complaintService';

export default function useDuplicateCheck(form, evidence, analysis) {
  const uploads = useRef(new WeakMap());
  const attempt = useRef(null);
  const [supporting, setSupporting] = useState(false);
  const [checking, setChecking] = useState(false);
  const [panel, setPanel] = useState(null);
  const [note, setNote] = useState('');
  const current = panel?.form === form && panel.files === evidence && panel.analysis === analysis ? panel : null;

  async function prepare(files, aiAnalysis) {
    if (attempt.current?.form !== form || attempt.current.files !== evidence || attempt.current.analysis !== analysis) {
      attempt.current = { form, files: evidence, analysis, key: crypto.randomUUID() };
      setNote('');
    }
    const uploaded = [];
    let degraded = current?.degraded;
    setChecking(true);
    try {
      for (const file of files) {
        if (!uploads.current.has(file)) uploads.current.set(file, await uploadEvidenceFile(file));
        uploaded.push(uploads.current.get(file));
      }
      if (!current) {
        let result;
        try {
          result = await checkDuplicate(form, uploaded, aiAnalysis);
        } catch (error) {
          if (error.status >= 400 && error.status < 500) throw error;
          result = { matches: [], failed: true };
        }
        if (result.matches.length || result.failed) {
          setPanel({ ...result, form, files: evidence, analysis });
          return null;
        }
        degraded = result.degraded;
      }
      return { evidence: uploaded, submissionKey: attempt.current.key, difference: current ? note.trim() : '', degraded };
    } finally {
      setChecking(false);
    }
  }
  return { supporting, setSupporting, checking, current, prepare, note, setNote };
}
