import { defineStore } from 'pinia'
import api from '../services/api'
import { effacerSession, enregistrerSession, lireSession } from '../services/session'

export const useAuthStore = defineStore('auth', {
  state: () => {
    const session = lireSession()
    return { user: session?.user || null, token: session?.token || null }
  },

  getters: {
    isLoggedIn: (state) => !!state.user && !!state.token,
    // 'AGENT' ou 'CHEF_CENTRE' : rôle réel du compte, vérifié aussi par le serveur
    role: (state) => (state.user?.role || '').replace('ROLE_', '') || null,
  },

  actions: {
    /** Connexion d'un agent DGI : `identifiant` accepte l'email OU le matricule. */
    async loginDgi(identifiant, motDePasse) {
      const { data } = await api.post('/auth/dgi/login', { email: identifiant, motDePasse })
      if (!data.token) throw new Error('Le serveur n\'a pas renvoyé de jeton de connexion.')
      const user = {
        matricule: data.nif,
        email: data.email,
        nomComplet: data.raisonSociale,
        role: data.role,
        centreFiscal: data.centreFiscal,
        centreCode: data.centreCode,
      }
      this.user = user
      this.token = data.token
      enregistrerSession(user, data.token, data.expireLe)
      return data
    },

    /** Session encore valide ? Sinon déconnecte (expiration du jeton ou inactivité). */
    verifierSession() {
      if (this.user && !lireSession()) this.logout()
      return this.isLoggedIn
    },

    logout() {
      this.user = null
      this.token = null
      effacerSession()
      try { localStorage.removeItem('dgi_role') } catch { /* ignoré */ }
    },
  },
})
