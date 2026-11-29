import axios from 'axios'
import { effacerSession, lireSession, toucherSession } from '@/services/session'

const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8085/api',
  headers: { 'Content-Type': 'application/json' },
  timeout: 15000,
})

// Le jeton de la session est joint à chaque requête ; chaque appel compte comme une activité
api.interceptors.request.use((config) => {
  const session = lireSession()
  if (session?.token) {
    config.headers.Authorization = `Bearer ${session.token}`
    toucherSession()
  }
  return config
})

// 401 : jeton absent ou expiré -> retour à la connexion
api.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response?.status === 401 && !error.config?.url?.includes('/auth/')) {
      effacerSession()
      if (window.location.pathname !== '/connexion') {
        window.location.href = '/connexion?expiree=1'
      }
    }
    return Promise.reject(error)
  }
)

export default api
