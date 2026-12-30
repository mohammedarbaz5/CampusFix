import assert from 'node:assert/strict';
import test from 'node:test';
import { analysisRecord, defaultSuggestion, draftFields, suggestionAt } from '../src/utils/photoAnalysis.js';

const draft = {
  title: 'Possible furniture damage', description: 'Please check the marked area of the chair.',
  source: 'custom_yolo', strength: 'strong', suggested_category: 'FURNITURE', suggested_priority: 'MEDIUM',
};
const analysis = {
  success: true, status: 'REVIEW', suggestions: [draft], recommendation: { selection: 0 },
  annotated_image: 'data:image/jpeg;base64,preview', evidenceFile: {}, selectedIndex: 0,
};

test('only a strong campus detection may fill an empty report by default', () => {
  assert.equal(defaultSuggestion(analysis), 0);
  assert.equal(defaultSuggestion(null), null);
  for (const status of ['UNKNOWN', 'UNCERTAIN', 'POOR_QUALITY']) {
    assert.equal(defaultSuggestion({ ...analysis, status }), null);
  }
  for (const change of [{ source: 'opencv' }, { source: 'general_yolo' }, { strength: 'uncertain' }]) {
    assert.equal(defaultSuggestion({ ...analysis, suggestions: [{ ...draft, ...change }] }), null);
  }
  assert.deepEqual(draftFields(draft), {
    title: draft.title, description: draft.description, category: 'FURNITURE', priority: 'MEDIUM',
  });
});

test('manual choices exclude poor photos, invalid fields and critical escalation', () => {
  assert.equal(suggestionAt({ ...analysis, status: 'POOR_QUALITY' }, 0), null);
  assert.equal(suggestionAt(analysis, 1), null);
  for (const change of [{ suggested_priority: 'CRITICAL' }, { suggested_category: 'UNKNOWN' }]) {
    assert.equal(suggestionAt({ ...analysis, suggestions: [{ ...draft, ...change }] }, 0), null);
  }
});

test('stored metadata follows the evidence file without embedding photo bytes or other drafts', () => {
  const file = analysis.evidenceFile;
  const record = analysisRecord(analysis, [{}, file]);
  assert.equal(record.evidence_index, 1);
  assert.equal(record.selected_suggestion, draft);
  for (const key of ['annotated_image', 'evidenceFile', 'suggestions']) assert.ok(!(key in record));
  assert.equal(analysisRecord(analysis, [file]).evidence_index, 0);
  assert.equal(analysisRecord(analysis, [{}]), null);
  assert.equal(analysisRecord(null, [file]), null);
  assert.equal(analysisRecord({ ...analysis, selectedIndex: null }, [file]).selected_suggestion, null);
});
