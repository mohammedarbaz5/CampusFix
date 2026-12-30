import api from './apiClient';

export async function readInsights(path, params, signal) {
  return (await api.get('/predict-lite/' + path, { params, signal })).data;
}

export async function reviewRecommendation(issue, status, reason) {
  return (await api.post('/predict-lite/recommendations/' + issue.id + '/review', {
    version: issue.version, status, reason,
  })).data;
}
