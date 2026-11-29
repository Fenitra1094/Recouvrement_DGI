// Session de connexion du navigateur.
// - sessionStorage : effacée à la fermeture du navigateur (pas de connexion qui reste ouverte des jours) ;
// - expiration du jeton JWT fixée par le serveur (1 h pour un contribuable, 8 h pour un agent) ;
// - déconnexion après 30 minutes sans activité.
// Même fichier dans Frontend/CONTRIBUABLE et Frontend/DGI (seule la clé change).

const CLE = 'dgi_contribuable_session'
export const INACTIVITE_MS = 30 * 60 * 1000

function stockage() {
  try { return window.sessionStorage } catch { return null }
}

/** Session valide, ou null (absente, expirée ou inactive depuis trop longtemps). */
export function lireSession() {
  const s = stockage()
  if (!s) return null
  try {
    const session = JSON.parse(s.getItem(CLE) || 'null')
    if (!session?.token) return null
    const maintenant = Date.now()
    if ((session.expireLe && maintenant >= session.expireLe) || maintenant - (session.derniereActivite || 0) > INACTIVITE_MS) {
      effacerSession()
      return null
    }
    return session
  } catch {
    return null
  }
}

export function enregistrerSession(user, token, expireLe) {
  try {
    stockage()?.setItem(CLE, JSON.stringify({ user, token, expireLe, derniereActivite: Date.now() }))
  } catch { /* stockage indisponible : la session reste en mémoire le temps de la page */ }
}

/** Activité de l'utilisateur : repousse la déconnexion pour inactivité. */
export function toucherSession() {
  const s = stockage()
  if (!s) return
  try {
    const session = JSON.parse(s.getItem(CLE) || 'null')
    if (session) {
      session.derniereActivite = Date.now()
      s.setItem(CLE, JSON.stringify(session))
    }
  } catch { /* ignoré */ }
}

export function effacerSession() {
  try { stockage()?.removeItem(CLE) } catch { /* ignoré */ }
}
