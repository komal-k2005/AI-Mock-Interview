import axios from 'axios';

const API_BASE_URL = import.meta.env.VITE_API_URL || 'http://localhost:8080';

const api = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
});

api.interceptors.request.use((config) => {
  const token = localStorage.getItem('token');
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  try {
    const rawUser = localStorage.getItem('user');
    if (rawUser) {
      const user = JSON.parse(rawUser);
      const userId = user.firebaseUid || user.userId || user.email;
      if (userId) {
        config.headers['X-User-Id'] = userId;
      }
      if (user.email) {
        config.headers['X-User-Email'] = user.email;
      }
    }
  } catch {
    // Ignore malformed localStorage user JSON
  }
  return config;
});

// Auth APIs
export const authAPI = {
  register: (data) => api.post('/api/auth/register', data),
  login: (data) => api.post('/api/auth/login', data),
  googleAuth: (data) => api.post('/api/auth/google', data),
  verifyEmail: (email) => api.get(`/api/auth/verify-email/${email}`),
};

// Interview APIs
export const interviewAPI = {
  getAll: () => api.get('/api/interviews'),
  create: (data) => api.post('/api/interviews', data),
  analyzeProfile: (data) => api.post('/api/interviews/analyze-profile', data),
  parseResume: (file) => {
    const formData = new FormData();
    formData.append('file', file);
    return api.post('/api/interviews/parse-resume', formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
    });
  },
  getById: (id) => api.get(`/api/interviews/${id}`),
  getQuestions: (id) => api.get(`/api/interviews/${id}/questions`),
  complete: (id) => api.post(`/api/interviews/${id}/complete`),
  delete: (id) => api.delete(`/api/interviews/${id}`),
};

// Question APIs
export const questionAPI = {
  submitAnswer: (id, data) => api.post(`/api/questions/${id}/answer`, data),
  getHint: (id) => api.get(`/api/questions/${id}/hint`),
  getSampleAnswer: (id) => api.get(`/api/questions/${id}/sample-answer`),
};

// Dashboard APIs
export const dashboardAPI = {
  getData: () => api.get('/api/dashboard'),
};

export default api;
