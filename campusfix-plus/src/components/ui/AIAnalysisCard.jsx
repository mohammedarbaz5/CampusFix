import { useState } from 'react';
import { Eye, ScanLine } from 'lucide-react';
import { CATEGORY_META } from '../../constants/categories';
import { PRIORITY_META } from '../../constants/priorities';
import { formatConfidence } from '../../services/visionService';
import { suggestionAt } from '../../utils/photoAnalysis';

const SOURCES = {
  general_yolo: 'Object',
  custom_yolo: 'Possible damage',
  opencv: 'Visual pattern',
};

export default function AIAnalysisCard({ analysis, originalImage, onAccept, onReject, draftMode = false, disabled }) {
  const [original, setOriginal] = useState(false);
  const { image_quality: quality, recommendation, suggestions, selectedIndex, annotated_image: marked } = analysis;
  const selected = suggestionAt(analysis, selectedIndex);
  const showMarked = marked && !original;
  const poor = analysis.status === 'POOR_QUALITY';
  const objects = analysis.object_detection?.detections || [];

  return (
    <section className="min-w-0 space-y-4 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm sm:p-5" aria-label="Photo analysis">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h3 className="flex items-center gap-2 text-sm font-bold text-slate-900">
          <ScanLine className="h-4 w-4 text-primary-600" /> Photo review
        </h3>
        {marked && (
          <button type="button" className="inline-flex items-center gap-1.5 text-xs font-semibold text-primary-700"
            onClick={() => setOriginal(value => !value)}>
            <Eye className="h-4 w-4" /> {showMarked ? 'Show original' : 'Show markings'}
          </button>
        )}
      </div>
      <img className="aspect-video w-full rounded-xl bg-slate-900 object-contain"
        src={showMarked ? marked : originalImage} alt={showMarked ? 'Photo with marked regions' : 'Original report photo'} />
      <div className="space-y-1.5 text-xs leading-relaxed text-slate-600">
        <p className="font-semibold text-slate-900">{recommendation.reasoning}</p>
        {quality.feedback?.map(note => <p key={note}>{note}</p>)}
        {analysis.warnings?.map(note => <p key={note} className="text-amber-800">{note}</p>)}
      </div>
      {!poor && suggestions.length > 0 && (
        <div className="space-y-2">
          <h4 className="text-xs font-bold text-slate-800">Choose one area to report</h4>
          <p className="text-xs leading-relaxed text-slate-600">
            {draftMode ? 'Selecting a draft replaces the title, description, category and priority. You can edit all four.'
              : 'Apply a category and priority while keeping your title and description.'}
          </p>
          <div className="max-h-80 space-y-2 overflow-y-auto p-0.5">
            {suggestions.map((draft, index) => {
              if (!suggestionAt(analysis, index)) return null;
              const active = selectedIndex === index;
              return (
                <button key={index} type="button" aria-pressed={active} disabled={disabled || active}
                  onClick={() => onAccept(index)}
                  className={`block w-full rounded-xl border p-3 text-left text-xs transition-colors focus-visible:outline-primary-600 ${
                    active ? 'border-primary-500 bg-primary-50' : 'border-slate-200 hover:border-primary-400'
                  }`}>
                  <span className="flex flex-wrap items-center justify-between gap-1 font-semibold text-slate-600">
                    <span>#{index + 1} · {draft.region} · {SOURCES[draft.source]}</span>
                    {draft.source !== 'opencv' && Number.isFinite(draft.confidence) && (
                      <span>{formatConfidence(draft.confidence)} {draft.source === 'general_yolo' ? 'object score' : 'model score'} · {draft.strength}</span>
                    )}
                  </span>
                  <span className="mt-1.5 block font-bold text-slate-900">{draft.title}</span>
                  <span className="mt-1 block leading-relaxed text-slate-600">{draft.description}</span>
                  <span className="mt-2 flex flex-wrap justify-between gap-1 font-semibold text-primary-700">
                    <span>{CATEGORY_META[draft.suggested_category].label} · {PRIORITY_META[draft.suggested_priority].label}</span>
                    <span>{active ? 'Selected' : draftMode ? 'Use draft' : 'Apply'}</span>
                  </span>
                </button>
              );
            })}
          </div>
        </div>
      )}
      <details className="border-t border-slate-100 pt-3 text-xs leading-relaxed text-slate-600">
        <summary className="cursor-pointer font-semibold text-slate-800">Photo details</summary>
        <p className="mt-2">{quality.resolution?.width} × {quality.resolution?.height} pixels · {quality.quality_status}</p>
        <p>{quality.brightness_status} · {quality.contrast_status?.replaceAll('_', ' ')} · {quality.blur_detected ? 'Blur detected' : 'No blur detected'}</p>
        {objects.length > 0 && <p>Objects in view — {objects.map(o => o.label).join(', ')}</p>}
        {analysis.damage_analysis?.indicators?.map((item, i) => <p key={i}>{item.description}</p>)}
        <p className="mt-2">Object scores measure recognition of an item. A visual pattern can have several causes. Staff will verify the issue.</p>
      </details>
      {onReject && (
        <button type="button" disabled={disabled} className="text-xs font-semibold text-slate-700 underline underline-offset-2" onClick={onReject}>
          {selected ? 'Remove analysis and keep these details' : 'Remove analysis'}
        </button>
      )}
    </section>
  );
}
