import { defineStore } from 'pinia'
import api from '@/services/api'
import { effacerSession, enregistrerSession, lireSession } from '@/services/session'

export const useAuthStore = defineStore('auth', {
  state: () => {
    const session = lireSession()
    return { user: session?.user || null, token: session?.token || null }
  },

  getters: {
    isAuthenticated: (state) => !!state.user && !!state.token,
    contribuableNif: (state) => state.user?.nif || '',
  },

  actions: {
    async loginContribuable(identifiantOrObject, motDePasseParam) {
      let id = identifiantOrObject
      let pwd = motDePasseParam
      if (typeof identifiantOrObject === 'object' && identifiantOrObject !== null) {
        id = identifiantOrObject.identifiant || identifiantOrObject.email
        pwd = identifiantOrObject.motDePasse || identifiantOrObject.password
      }

      const { data } = await api.post('/auth/contribuable/login', { identifiant: id, email: id, motDePasse: pwd })
      if (!data.token) throw new Error('Le serveur n\'a pas renvoyé de jeton de connexion.')

      const { token, expireLe, ...user } = data
      this.user = user
      this.token = token
      enregistrerSession(user, token, expireLe)
      return data
    },

    async register(payload) {
      const response = await api.post('/auth/contribuable/register', payload)
      return response.data
    },

    /** Session encore valide ? Sinon déconnecte (expiration du jeton ou inactivité). */
    verifierSession() {
      if (this.user && !lireSession()) this.logout()
      return this.isAuthenticated
    },

    logout() {
      this.user = null
      this.token = null
      effacerSession()
    },
  },
})
