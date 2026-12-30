import { useState, useEffect, useRef } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../../hooks/useAuth';
import { useToast } from '../../hooks/useToast';
import * as complaintService from '../../services/complaintService';
import { analyzeImage, checkVisionHealth } from '../../services/visionService';
import AIAnalysisCard from '../../components/ui/AIAnalysisCard';
import { analysisRecord, defaultSuggestion, draftFields, suggestionAt } from '../../utils/photoAnalysis';
import realtimeService from '../../services/realtimeService';
import PageHeader from '../../components/ui/PageHeader';
import Card from '../../components/ui/Card';
import Button from '../../components/ui/Button';
import { CATEGORIES, CATEGORY_META } from '../../constants/categories';
import { PRIORITIES, PRIORITY_META } from '../../constants/priorities';
import { EMPTY_LOCATION, locationErrors } from '../../constants/campus';
import Step2Location from './components/report/Step2Location';
import DuplicatePanel from './components/report/DuplicatePanel';
import useDuplicateCheck from '../../hooks/useDuplicateCheck';
import {
  Camera,
  Upload,
  RefreshCw,
  Sparkles,
  CheckCircle2,
  AlertCircle,
  ArrowRight,
  ArrowLeft,
  Check,
  MapPin,
  XCircle,
} from 'lucide-react';

const VISION_LABELS = {
  checking: 'Checking photo assistance…',
  offline: 'Photo assistance unavailable',
  basic: 'Basic photo checks available',
  ready: 'Photo assistance available',
};

const INITIAL_FORM = {
  title: '',
  description: '',
  category: CATEGORIES.OTHER,
  priority: PRIORITIES.MEDIUM,
  location: EMPTY_LOCATION,
};

export default function StudentAiReport() {
  const { user } = useAuth();
  const { toast } = useToast();

  // Stages: 'capture' | 'analyzing' | 'report' | 'success'
  const [stage, setStage] = useState('capture');

  // Vision service status
  const [visionStatus, setVisionStatus] = useState('checking');
  const visionOnline = visionStatus === 'ready' || visionStatus === 'basic';

  // Image handling
  const [selectedFile, setSelectedFile] = useState(null);
  const [previewUrl, setPreviewUrl] = useState(null);
  const requestRef = useRef(null);

  // Live Camera states
  const [isCameraActive, setIsCameraActive] = useState(false);
  const [cameraError, setCameraError] = useState(null);
  const videoRef = useRef(null);
  const canvasRef = useRef(null);
  const streamRef = useRef(null);
  const cameraRequest = useRef(0);
  const fileInputRef = useRef(null);

  // Analysis result
  const [analysis, setAnalysis] = useState(null);
  const [analysisError, setAnalysisError] = useState(null);

  // Form submission state
  const [form, setForm] = useState(INITIAL_FORM);
  const [errors, setErrors] = useState({});

  const check = useDuplicateCheck(form, selectedFile, analysis);
  const [submitting, setSubmitting] = useState(false);
  const [createdComplaint, setCreatedComplaint] = useState(null);

  // Check vision service status on mount
  useEffect(() => {
    async function checkHealth() {
      const res = await checkVisionHealth();
      setVisionStatus(previous => previous !== 'checking' ? previous : !res.isOnline ? 'offline'
        : res.data?.models?.custom_yolo?.available ? 'ready' : 'basic');
    }
    checkHealth();
  }, []);

  useEffect(() => () => {
    if (previewUrl) URL.revokeObjectURL(previewUrl);
  }, [previewUrl]);

  useEffect(() => () => {
    requestRef.current?.abort();
    cameraRequest.current++;
    streamRef.current?.getTracks().forEach(track => track.stop());
  }, []);

  useEffect(() => {
    if (isCameraActive && videoRef.current) videoRef.current.srcObject = streamRef.current;
  }, [isCameraActive]);

  // Camera controls
  const startCamera = async () => {
    setCameraError(null);
    const request = ++cameraRequest.current;
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: 'environment', width: { ideal: 1280 }, height: { ideal: 720 } }
      });
      if (request !== cameraRequest.current) {
        stream.getTracks().forEach(track => track.stop());
        return;
      }
      streamRef.current = stream;
      setIsCameraActive(true);
    } catch (err) {
      if (request !== cameraRequest.current) return;
      console.error('Camera access error:', err);
      let msg = 'Could not access device camera. Please check camera permissions.';
      if (err.name === 'NotAllowedError') msg = 'Camera access was denied. Please allow permissions in browser settings.';
      if (err.name === 'NotFoundError') msg = 'No camera found on your device. Please use Image Upload instead.';
      setCameraError(msg);
      toast.error(msg);
    }
  };

  function stopCamera() {
    cameraRequest.current++;
    if (streamRef.current) {
      streamRef.current.getTracks().forEach((track) => track.stop());
      streamRef.current = null;
    }
    setIsCameraActive(false);
  }

  const captureFrame = () => {
    const video = videoRef.current;
    const canvas = canvasRef.current;
    if (!video?.videoWidth || !canvas) return;
    const request = cameraRequest.current;

    canvas.width = video.videoWidth || 640;
    canvas.height = video.videoHeight || 480;
    const ctx = canvas.getContext('2d');
    ctx.drawImage(video, 0, 0, canvas.width, canvas.height);

    canvas.toBlob((blob) => {
      if (blob && request === cameraRequest.current) {
        const file = new File([blob], `camera_capture_${Date.now()}.jpg`, { type: 'image/jpeg' });
        applySelectedFile(file);
        stopCamera();
      }
    }, 'image/jpeg', 0.92);
  };

  // Image Selection Handler
  const handleFileChange = (e) => {
    const files = e.target.files;
    if (files && files.length > 0) {
      stopCamera();
      applySelectedFile(files[0]);
    }
  };

  const applySelectedFile = (file) => {
    const allowed = ['image/jpeg', 'image/png', 'image/webp'];
    if (!allowed.includes(file.type)) {
      toast.error('Invalid image type. Please choose a JPG, PNG, or WebP photo.');
      return;
    }
    if (file.size > 5 * 1024 * 1024) {
      toast.error('File size exceeds 5 MB. Please select a smaller image.');
      return;
    }

    clearSelectedImage();
    setSelectedFile(file);
    setPreviewUrl(URL.createObjectURL(file));
  };

  const clearSelectedImage = () => {
    const selected = suggestionAt(analysis, analysis?.selectedIndex);
    if (selected) {
      const draft = draftFields(selected);
      setForm(prev => {
        const updated = { ...prev };
        for (const key of Object.keys(draft)) {
          if (prev[key] === draft[key]) updated[key] = INITIAL_FORM[key];
        }
        return updated;
      });
    }
    setSelectedFile(null);
    setPreviewUrl(null);
    setAnalysis(null);
    setAnalysisError(null);
  };

  // Analyze with FastAPI Vision microservice
  const handleStartAnalysis = async () => {
    if (!selectedFile) {
      toast.error('Please capture or upload an evidence image first.');
      return;
    }

    setStage('analyzing');
    setAnalysisError(null);
    const request = new AbortController();
    requestRef.current = request;
    try {
      const data = await analyzeImage(selectedFile, request.signal);
      if (request.signal.aborted) return;
      const untouched = !form.title && !form.description && form.category === INITIAL_FORM.category
        && form.priority === INITIAL_FORM.priority;
      const selectedIndex = untouched ? defaultSuggestion(data) : null;
      const draft = suggestionAt(data, selectedIndex);
      setAnalysis({ ...data, evidenceFile: selectedFile, selectedIndex });
      if (draft) setForm(prev => ({ ...prev, ...draftFields(draft) }));
      setVisionStatus(data.defect_detection?.available ? 'ready' : 'basic');
      setStage('report');
    } catch (err) {
      if (request.signal.aborted) return;
      setAnalysisError(err.message);
      if (err.isServiceUnavailable) setVisionStatus('offline');
      setStage('capture');
    }
  };

  function continueManually() {
    requestRef.current?.abort();
    setAnalysis(null);
    setAnalysisError(null);
    setStage('report');
  }

  function applySuggestion(index) {
    const draft = suggestionAt(analysis, index);
    if (!draft || submitting || check.supporting) return;
    setForm(prev => ({ ...prev, ...draftFields(draft) }));
    setAnalysis(prev => ({ ...prev, selectedIndex: index }));
  }

  // Submit verified complaint
  const handleSubmitComplaint = async (e) => {
    e.preventDefault();
    if (submitting || check.supporting) return;
    if (!form.title.trim()) {
      toast.error('Complaint title is mandatory.');
      return;
    }
    if (!form.description.trim()) {
      toast.error('Complaint description is mandatory.');
      return;
    }

    const invalid = locationErrors(form.location);
    setErrors(invalid);
    if (Object.keys(invalid).length) return;

    setSubmitting(true);
    try {
      const aiAnalysis = analysisRecord(analysis, [selectedFile]);
      const prepared = await check.prepare([selectedFile], aiAnalysis);
      if (!prepared) return;
      const payload = {
        title: form.title.trim(),
        description: form.description.trim(),
        category: form.category,
        priority: form.priority,
        location: form.location,
        reportedBy: user.id,
        reportedByName: user.name,
        reportedByEmail: user.email,
        ...prepared,
        aiAnalysis,
      };

      const created = await complaintService.createComplaint(payload);
      if (prepared.degraded) toast.info('Advanced matching was limited. We used the available evidence.');
      setCreatedComplaint(created);
      setStage('success');
      toast.success(`Complaint #${created.id} registered on campus network!`);

      // 3. Emit real-time notification to campus maintenance and administrators
      if (realtimeService?.emitComplaintUpdate) {
        realtimeService.emitComplaintUpdate({
          id: created.id,
          title: created.title,
          category: created.category,
          priority: created.priority,
          status: 'SUBMITTED',
          reported_by: user.id,
        });
      }
    } catch (err) {
      console.error('Complaint creation error:', err);
      toast.error(err.message || 'Failed to submit complaint.');
    } finally {
      setSubmitting(false);
    }
  };

  // Reset workflow
  const resetWorkflow = () => {
    clearSelectedImage();
    stopCamera();
    setStage('capture');
    setAnalysis(null);
    setAnalysisError(null);
    setCreatedComplaint(null);
    setErrors({});
    setForm(INITIAL_FORM);
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="AI-Powered Issue Reporting"
        subtitle="Take or upload a photo, then check the suggested report details."
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <span
              className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-semibold ${
                visionOnline
                  ? 'bg-emerald-50 text-emerald-700 ring-1 ring-emerald-200'
                  : 'bg-amber-50 text-amber-700 ring-1 ring-amber-200'
              }`}
            >
              <span className={`w-2 h-2 rounded-full ${visionOnline ? 'bg-emerald-500 animate-pulse' : 'bg-amber-500'}`} />
              {VISION_LABELS[visionStatus]}
            </span>
            <Link to="/student/report">
              <Button variant="outline" size="sm">
                Manual Reporting
              </Button>
            </Link>
          </div>
        }
      />

      {/* STAGE: SUCCESS */}
      {stage === 'success' && createdComplaint && (
        <Card className="p-8 text-center max-w-xl mx-auto space-y-5">
          <div className="w-16 h-16 bg-emerald-100 text-emerald-600 rounded-2xl flex items-center justify-center mx-auto shadow-inner">
            <CheckCircle2 className="w-9 h-9" />
          </div>
          <div>
            <h2 className="text-xl font-bold text-slate-900">Complaint Successfully Registered!</h2>
            <p className="text-sm text-slate-500 mt-1">
              Ticket ID: <span className="font-mono font-bold text-indigo-600">{createdComplaint.id}</span>
            </p>
          </div>

          <div className="bg-slate-50 border border-slate-200 rounded-xl p-4 text-left text-xs space-y-2">
            <div className="flex justify-between">
              <span className="text-slate-500">Category:</span>
              <span className="font-semibold text-slate-800">{createdComplaint.category}</span>
            </div>
            <div className="flex justify-between">
              <span className="text-slate-500">Priority SLA:</span>
              <span className="font-semibold text-slate-800">{createdComplaint.priority}</span>
            </div>
            <div className="flex justify-between">
              <span className="text-slate-500">Location:</span>
              <span className="min-w-0 break-words pl-3 text-right font-semibold text-slate-800">
                {createdComplaint.locationLabel}
              </span>
            </div>
            <div className="flex justify-between">
              <span className="text-slate-500">Photo review</span>
              <span className="font-semibold text-slate-800">{analysis ? 'Included' : 'Skipped'}</span>
            </div>
          </div>

          <div className="flex flex-col sm:flex-row items-center justify-center gap-3 pt-2">
            <Button variant="outline" onClick={resetWorkflow}>
              Inspect Another Issue
            </Button>
            <Link to={`/student/complaints`}>
              <Button variant="primary" icon={<ArrowRight className="w-4 h-4" />}>
                View My Complaints
              </Button>
            </Link>
          </div>
        </Card>
      )}

      {/* STAGE: CAPTURE & UPLOAD */}
      {stage === 'capture' && (
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
          <div className="lg:col-span-7 space-y-4">
            <Card className="p-6">
              <div className="flex items-center justify-between mb-4">
                <h2 className="text-sm font-bold text-slate-900 flex items-center gap-2">
                  <Camera className="w-4 h-4 text-red-600" /> Image Evidence Capture
                </h2>
                {selectedFile && (
                  <Button variant="ghost" size="sm" onClick={clearSelectedImage} className="text-slate-400 hover:text-rose-600">
                    <XCircle className="w-4 h-4 mr-1" /> Remove Photo
                  </Button>
                )}
              </div>

              {/* Live Camera View */}
              {isCameraActive && (
                <div className="space-y-3">
                  <div className="relative rounded-xl overflow-hidden bg-black aspect-video flex items-center justify-center border border-slate-800 shadow-md">
                    <video ref={videoRef} autoPlay playsInline muted className="w-full h-full object-cover" />
                    <div className="absolute top-3 left-3 bg-red-600/90 text-white text-[10px] font-bold px-2 py-0.5 rounded-full flex items-center gap-1.5 animate-pulse">
                      <span className="w-2 h-2 rounded-full bg-white" /> LIVE CAMERA
                    </div>
                  </div>
                  <canvas ref={canvasRef} className="hidden" />

                  <div className="flex items-center justify-between gap-3 pt-1">
                    <Button variant="secondary" size="sm" onClick={stopCamera}>
                      Cancel Camera
                    </Button>
                    <Button
                      variant="primary"
                      className="bg-red-600 hover:bg-red-700 text-white flex-1"
                      onClick={captureFrame}
                      icon={<Camera className="w-4 h-4" />}
                    >
                      Capture Photo
                    </Button>
                  </div>
                </div>
              )}

              {/* Normal Selection Area (when camera is inactive) */}
              {!isCameraActive && (
                <div>
                  {!selectedFile ? (
                    <div className="border-2 border-dashed border-slate-200 hover:border-red-300 rounded-2xl p-8 text-center transition-colors bg-slate-50/50">
                      <div className="w-12 h-12 bg-red-50 text-red-600 rounded-xl flex items-center justify-center mx-auto mb-3 shadow-xs">
                        <Sparkles className="w-6 h-6" />
                      </div>
                      <h3 className="text-sm font-bold text-slate-900">Select Campus Evidence Photo</h3>
                      <p className="text-xs text-slate-500 mt-1 max-w-sm mx-auto">
                        Take a live photo or upload an image of structural damage, water seepage, electrical issues, or furniture faults.
                      </p>

                      <div className="flex flex-col sm:flex-row items-center justify-center gap-3 mt-5">
                        <Button
                          variant="primary"
                          className="bg-red-600 hover:bg-red-700 text-white w-full sm:w-auto"
                          icon={<Camera className="w-4 h-4" />}
                          onClick={startCamera}
                        >
                          Open Camera
                        </Button>

                        <Button
                          variant="outline"
                          className="w-full sm:w-auto"
                          icon={<Upload className="w-4 h-4" />}
                          onClick={() => fileInputRef.current?.click()}
                        >
                          Upload Image File
                        </Button>
                        <input
                          ref={fileInputRef}
                          type="file"
                          accept="image/jpeg,image/png,image/webp"
                          className="hidden"
                          onChange={handleFileChange}
                        />
                      </div>
                      <p className="text-[11px] text-slate-400 mt-3">Supported formats: JPG, PNG, WebP (Max 5 MB)</p>
                    </div>
                  ) : (
                    /* Image Selected Preview */
                    <div className="space-y-4">
                      <div className="relative rounded-xl overflow-hidden bg-slate-900 aspect-video flex items-center justify-center border border-slate-200 shadow-sm">
                        <img src={previewUrl} alt="Selected preview" className="w-full h-full object-contain" />
                        <div className="absolute bottom-2 left-2 bg-black/70 backdrop-blur-xs text-white text-[11px] px-2.5 py-1 rounded-md">
                          {selectedFile.name} ({(selectedFile.size / 1024).toFixed(1)} KB)
                        </div>
                      </div>

                      <div className="flex flex-wrap items-center justify-between gap-3 pt-2">
                        <div className="flex items-center gap-2">
                          <Button variant="outline" size="sm" onClick={() => fileInputRef.current?.click()}>
                            <RefreshCw className="w-3.5 h-3.5 mr-1" /> Replace Image
                          </Button>
                          <input
                            ref={fileInputRef}
                            type="file"
                            accept="image/jpeg,image/png,image/webp"
                            className="hidden"
                            onChange={handleFileChange}
                          />
                        </div>

                        <Button
                          variant="primary"
                          className="bg-red-600 hover:bg-red-700 text-white shadow-sm font-semibold"
                          icon={<Sparkles className="w-4 h-4" />}
                          onClick={handleStartAnalysis}
                        >
                          Analyze with AI Vision
                        </Button>
                        <Button type="button" variant="ghost" size="sm" onClick={continueManually}>
                          Continue without analysis
                        </Button>
                      </div>
                    </div>
                  )}
                </div>
              )}

              {analysisError && <p role="alert" className="mt-3 text-sm text-rose-700">{analysisError}</p>}
              {cameraError && (
                <div className="mt-4 p-3 rounded-lg bg-rose-50 border border-rose-200 text-rose-700 text-xs flex items-start gap-2">
                  <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
                  <span>{cameraError}</span>
                </div>
              )}
            </Card>
          </div>

          {/* Guidelines Sidebar */}
          <div className="lg:col-span-5 space-y-4">
            <Card className="p-5 space-y-3">
              <h4 className="text-xs font-bold uppercase tracking-wider text-slate-500">Photography Tips</h4>
              <div className="text-xs text-slate-600 space-y-2">
                <p>💡 <strong>Adequate Light:</strong> Avoid dark or heavily backlit environments.</p>
                <p>🔍 <strong>Clear Framing:</strong> Center the damaged area (e.g., crack or leak) in the frame.</p>
                <p>📐 <strong>Context:</strong> Capture some surrounding context so maintenance technicians can locate the issue quickly.</p>
              </div>
            </Card>
          </div>
        </div>
      )}

      {/* STAGE: ANALYZING */}
      {stage === 'analyzing' && (
        <Card className="p-12 text-center max-w-lg mx-auto space-y-5">
          <div className="relative w-16 h-16 mx-auto">
            <div className="absolute inset-0 rounded-full border-4 border-red-200 animate-ping opacity-50" />
            <div className="w-16 h-16 rounded-full border-4 border-red-600 border-t-transparent animate-spin flex items-center justify-center">
              <Sparkles className="w-6 h-6 text-red-600 animate-pulse" />
            </div>
          </div>
          <div>
            <h3 className="text-base font-bold text-slate-900">Checking your photo…</h3>
            <p className="text-xs text-slate-500 mt-1">
              Looking for visible issues and preparing suggestions for you to review.
            </p>
            <Button type="button" size="sm" variant="outline" className="mt-4" onClick={continueManually}>
              Continue without analysis
            </Button>
          </div>
        </Card>
      )}

      {/* STAGE: REPORT & EDITABLE COMPLAINT FORM */}
      {stage === 'report' && selectedFile && (
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
          <div className="min-w-0 space-y-4 lg:col-span-5">
            {analysis ? (
              <AIAnalysisCard analysis={analysis} originalImage={previewUrl} draftMode
                disabled={submitting || check.supporting} onAccept={applySuggestion} onReject={continueManually} />
            ) : (
              <Card className="space-y-3 p-4">
                <img src={previewUrl} className="aspect-video w-full rounded-xl bg-slate-900 object-contain" alt="Selected report photo" />
                <p className="text-xs text-slate-600">Your photo will be attached without analysis.</p>
              </Card>
            )}
          </div>

          {/* Right Column: Editable Complaint & Campus Location */}
          <div className="min-w-0 lg:col-span-7">
            <Card className="p-6">
              <h3 className="text-base font-bold text-slate-900 mb-1">Verify & Submit Maintenance Ticket</h3>
              <p className="text-xs text-slate-500 mb-6">
                Describe the issue you observed, check the priority and confirm your campus location.
              </p>

              <form onSubmit={handleSubmitComplaint}>
                <fieldset disabled={submitting || check.supporting} className="min-w-0 space-y-4">
                  {/* Title */}
                  <div>
                    <label htmlFor="photo-title" className="block text-xs font-semibold text-slate-700 mb-1">Complaint Title *</label>
                    <input
                      id="photo-title" type="text" maxLength={200}
                      required
                      value={form.title}
                      onChange={(e) => setForm({ ...form, title: e.target.value })}
                      className="w-full text-xs rounded-lg border border-slate-300 p-2.5 focus:ring-2 focus:ring-red-500"
                    />
                  </div>

                  {/* Category & Priority */}
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                    <div>
                      <label htmlFor="photo-category" className="block text-xs font-semibold text-slate-700 mb-1">
                        Category
                      </label>
                      <select
                        id="photo-category" value={form.category}
                        onChange={(e) => setForm({ ...form, category: e.target.value })}
                        className="w-full text-xs rounded-lg border border-slate-300 p-2.5 bg-white focus:ring-2 focus:ring-red-500"
                      >
                        {Object.keys(CATEGORIES).map((key) => (
                          <option key={key} value={key}>
                            {CATEGORY_META[key]?.label || key}
                          </option>
                        ))}
                      </select>
                    </div>

                    <div>
                      <label htmlFor="photo-priority" className="block text-xs font-semibold text-slate-700 mb-1">
                        Priority
                      </label>
                      <select
                        id="photo-priority" value={form.priority}
                        onChange={(e) => setForm({ ...form, priority: e.target.value })}
                        className="w-full text-xs rounded-lg border border-slate-300 p-2.5 bg-white focus:ring-2 focus:ring-red-500"
                      >
                        {Object.keys(PRIORITIES).map((key) => (
                          <option key={key} value={key}>
                            {PRIORITY_META[key]?.label || key}
                          </option>
                        ))}
                      </select>
                    </div>
                  </div>

                  {/* Description */}
                  <div>
                    <label htmlFor="photo-description" className="block text-xs font-semibold text-slate-700 mb-1">Detailed Description *</label>
                    <textarea
                      id="photo-description" rows={4} maxLength={10000}
                      required
                      value={form.description}
                      onChange={(e) => setForm({ ...form, description: e.target.value })}
                      className="w-full text-xs rounded-lg border border-slate-300 p-2.5 focus:ring-2 focus:ring-red-500"
                    />
                  </div>

                  {/* Campus Location Selection */}
                  <div className="pt-2 border-t border-slate-100">
                    <h4 className="text-xs font-bold text-slate-900 flex items-center gap-1.5 mb-3">
                      <MapPin className="w-3.5 h-3.5 text-red-600" /> Campus Location Details
                    </h4>

                    <Step2Location location={form.location} errors={errors} onChange={location => {
                      setForm({ ...form, location });
                      if (Object.keys(errors).length) setErrors(locationErrors(location));
                    }} />
                  </div>
                  <DuplicatePanel check={check} />

                  <div className="flex flex-wrap items-center justify-between gap-3 pt-5 border-t border-slate-100">
                    <Button variant="outline" type="button" onClick={() => setStage('capture')} icon={<ArrowLeft className="w-4 h-4" />}>
                      Back to Photo
                    </Button>
                    <Button
                      variant="primary"
                      type="submit"
                      loading={submitting}
                      className="bg-red-600 hover:bg-red-700 text-white font-semibold"
                      icon={<Check className="w-4 h-4" />}
                    >
                      {check.current ? 'Continue as New Complaint' : 'Confirm & Submit Complaint'}
                    </Button>
                  </div>
                </fieldset>
              </form>
            </Card>
          </div>
        </div>
      )}
    </div>
  );
}
