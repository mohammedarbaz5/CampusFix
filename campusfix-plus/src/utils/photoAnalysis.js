import { CATEGORIES } from '../constants/categories.js';
import { PRIORITIES } from '../constants/priorities.js';

export function suggestionAt(analysis, index) {
  if (!Number.isInteger(index) || index < 0 || analysis?.status === 'POOR_QUALITY') return null;
  const draft = analysis?.suggestions?.[index];
  if (!draft?.title || !draft.description || !['custom_yolo', 'general_yolo', 'opencv'].includes(draft.source)
      || !Object.hasOwn(CATEGORIES, draft.suggested_category)
      || !Object.hasOwn(PRIORITIES, draft.suggested_priority) || draft.suggested_priority === 'CRITICAL') return null;
  return draft;
}

export function defaultSuggestion(analysis) {
  const index = analysis?.recommendation?.selection;
  const draft = suggestionAt(analysis, index);
  return analysis?.status === 'REVIEW' && draft?.source === 'custom_yolo' && draft.strength === 'strong'
    ? index : null;
}

export function draftFields(draft) {
  return {
    title: draft.title,
    description: draft.description,
    category: draft.suggested_category,
    priority: draft.suggested_priority,
  };
}

// Keep the local File, preview data URL and unselected drafts out of both API payloads.
export function analysisRecord(analysis, files) {
  if (!analysis) return null;
  const evidenceIndex = files.indexOf(analysis.evidenceFile);
  if (evidenceIndex < 0) return null;
  const { success, status, version, analyzed_at, device, processing_time_ms, image_quality,
    object_detection, defect_detection, damage_analysis, recommendation, warnings } = analysis;
  return {
    success, status, version, analyzed_at, device, processing_time_ms, image_quality,
    object_detection, defect_detection, damage_analysis, recommendation, warnings,
    evidence_index: evidenceIndex,
    selected_suggestion: suggestionAt(analysis, analysis.selectedIndex),
  };
}
