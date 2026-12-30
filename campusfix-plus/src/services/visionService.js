/**
 * visionService.js
 * Client service connecting CampusFix+ React frontend to the Python FastAPI
 * Computer Vision microservice (Ultralytics YOLO + OpenCV + PyTorch).
 */

import axios from 'axios';

const VISION_BASE_URL = import.meta.env.VITE_VISION_API_URL || 'http://localhost:8000';

const visionClient = axios.create({
  baseURL: VISION_BASE_URL,
  timeout: 30000, // 30 seconds to support cold start inference
});

/**
 * Uploads an image file to the AI microservice for comprehensive damage and quality analysis.
 *
 * @param {File} file - The raw image File object (JPG, PNG, WebP)
 * @returns {Promise<Object>} Analysis results including detections, damage indicators, image quality, and suggested triage
 */
export async function analyzeImage(file, signal) {
  if (!file) {
    throw new Error('Please select an image file to analyze.');
  }

  const formData = new FormData();
  formData.append('file', file);

  try {
    const { data } = await visionClient.post('/api/v1/vision/analyze', formData, { signal });
    if (!data?.success || !Array.isArray(data.image_quality?.feedback) || !data.recommendation
        || !Array.isArray(data.suggestions) || !Array.isArray(data.warnings)) {
      throw new Error('Invalid photo analysis response.');
    }
    return data;
  } catch (err) {
    if (signal?.aborted) throw err;
    if (err.code === 'ERR_NETWORK' || !err.response || [503, 504].includes(err.response.status)) {
      const error = new Error(
        'Photo analysis is unavailable. You can still submit a report manually.'
      );
      error.isServiceUnavailable = true;
      throw error;
    }

    const serverDetail = err.response?.data?.detail;
    const error = new Error([400, 413, 422].includes(err.response.status) && typeof serverDetail === 'string'
      ? serverDetail : 'We couldn’t analyze this photo. Try a different image or continue manually.');
    error.status = err.response?.status;
    error.detail = serverDetail;
    throw error;
  }
}

/**
 * Checks the operational health and model readiness of the Computer Vision microservice.
 *
 * @returns {Promise<{ isOnline: boolean, data?: Object, error?: string }>}
 */
export async function checkVisionHealth() {
  try {
    const res = await visionClient.get('/health', { timeout: 3000 });
    return {
      isOnline: res.status === 200 && ['healthy', 'degraded'].includes(res.data?.status),
      data: res.data,
    };
  } catch (err) {
    return {
      isOnline: false,
      error: err.message,
    };
  }
}

export function formatConfidence(value) {
  return Number.isFinite(value) ? Math.round(value * 100) + '%' : 'Unavailable';
}

export { VISION_BASE_URL };

