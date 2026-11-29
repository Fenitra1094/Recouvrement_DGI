// Formats et libellés partagés par les pages de l'espace DGI

export const COULEURS_IMPOTS = { TVA: '#c2410c', IR: '#0e7490', IS: '#7c3aed', IRSA: '#be185d' }
export const couleurImpot = (code) => COULEURS_IMPOTS[code] || '#475467'

// Situation d'un contribuable ou d'une obligation (même calcul que l'espace contribuable)
export const SITUATIONS = {
  A_JOUR: { libelle: 'À jour', ton: 'ok' },
  A_PAYER: { libelle: 'À échoir', ton: '' },
  PAYEE: { libelle: 'Réglée', ton: 'ok' },
  ECHEANCE_PROCHE: { libelle: 'Échéance proche', ton: 'alerte' },
  EN_RETARD: { libelle: 'En retard', ton: 'danger' },
  NON_DECLAREE: { libelle: 'Non déclarée', ton: 'danger' },
  EN_ATTENTE_ENCAISSEMENT: { libelle: 'Chèque en attente', ton: 'info' },
}
export const situation = (code) => SITUATIONS[code] || { libelle: code || '—', ton: '' }

export const NIVEAUX_RELANCE = {
  RELANCE_1: { libelle: '1re relance', ton: 'info' },
  RELANCE_2: { libelle: '2e relance', ton: 'alerte' },
  MISE_EN_DEMEURE: { libelle: 'Mise en demeure', ton: 'danger' },
}
export const niveauRelance = (code) => NIVEAUX_RELANCE[code] || { libelle: code || '—', ton: '' }

const MOIS = ['Janvier', 'Février', 'Mars', 'Avril', 'Mai', 'Juin', 'Juillet', 'Août', 'Septembre', 'Octobre', 'Novembre', 'Décembre']
export function libellePeriode(l) {
  const p = l?.periode || ''
  let m
  if ((m = p.match(/^M(\d{1,2})$/))) return `${MOIS[Number(m[1]) - 1]} ${l.annee ?? ''}`.trim()
  if ((m = p.match(/^T([1-4])$/))) return `${m[1]}${m[1] === '1' ? 'er' : 'e'} trimestre ${l.annee ?? ''}`.trim()
  if ((m = p.match(/^A(\d{4})$/))) return `Exercice ${m[1]}`
  return `${p} ${l?.annee ?? ''}`.trim()
}

export const montant = (v) => Number(v || 0).toLocaleString('fr-FR', { maximumFractionDigits: 0 })
export const date = (iso) => (iso ? new Date(iso).toLocaleDateString('fr-FR') : '—')
export const dateHeure = (iso) => (iso
  ? new Date(iso).toLocaleString('fr-FR', { day: '2-digit', month: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit' })
  : '—')
