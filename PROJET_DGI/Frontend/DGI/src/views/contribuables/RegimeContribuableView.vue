<template>
  <DgiLayout v-slot="{ role }">
    <div class="d-flex justify-content-between align-items-start flex-wrap gap-3 mb-4">
      <div>
        <h3 class="fw-bold mb-0">🗂️ Régime & assujettissements</h3>
        <p class="text-muted mb-0 small">
          Aucune demande en ligne : le contribuable se présente au centre avec ses pièces, le chef de centre les examine
          et enregistre lui-même le changement. Chaque changement est tracé à son nom.
          Le passage de l'IS au régime du réel est automatique dès que le chiffre d'affaires déclaré dépasse le seuil.
        </p>
      </div>
    </div>

    <!-- ===== Recherche ===== -->
    <form class="card border-0 shadow-sm mb-4" @submit.prevent="rechercher">
      <div class="card-body d-flex flex-wrap gap-2 align-items-end">
        <div class="flex-grow-1" style="min-width: 240px">
          <label class="form-label small fw-semibold text-muted mb-1">NIF du contribuable</label>
          <div class="input-group">
            <span class="input-group-text bg-white"><i class="bi bi-search"></i></span>
            <input v-model.trim="nifSaisi" class="form-control" placeholder="Ex. 3009876543" />
          </div>
        </div>
        <button class="btn btn-primary fw-semibold" :disabled="!nifSaisi || chargement">
          <span v-if="chargement" class="spinner-border spinner-border-sm me-1"></span>Ouvrir le dossier
        </button>
        <button v-if="dossier" type="button" class="btn btn-outline-secondary" @click="fermerDossier">
          <i class="bi bi-journal-text me-1"></i>Journal de tous les changements
        </button>
      </div>
    </form>

    <div v-if="erreur" class="alert alert-warning">{{ erreur }}</div>
    <div v-if="succes" class="alert alert-success d-flex justify-content-between">
      <span><i class="bi bi-check2-circle me-1"></i>{{ succes }}</span>
      <button class="btn-close" @click="succes = ''"></button>
    </div>

    <!-- ===== Dossier d'un contribuable ===== -->
    <template v-if="dossier">
      <div class="row g-3 mb-4">
        <div class="col-lg-8">
          <div class="card border-0 shadow-sm h-100">
            <div class="card-body">
              <div class="d-flex justify-content-between flex-wrap gap-2">
                <div>
                  <div class="fw-bold fs-5">{{ dossier.raisonSociale }}</div>
                  <div class="text-muted">NIF <code>{{ dossier.nif }}</code> · {{ dossier.centreNom }}</div>
                </div>
                <span :class="['badge align-self-start px-3 py-2', dossier.statutCode === 'CESSATION' ? 'bg-dark' : 'bg-success']">
                  {{ dossier.statutLibelle }}
                </span>
              </div>
              <hr />
              <div class="row g-3">
                <div class="col-sm-6">
                  <div class="small text-muted text-uppercase fw-bold">Régime actuel</div>
                  <div class="fs-5 fw-bold">{{ dossier.regimeLibelle }} <span class="badge bg-light text-dark border">{{ dossier.regimeCode }}</span></div>
                </div>
                <div class="col-sm-6">
                  <div class="small text-muted text-uppercase fw-bold">Chiffre d'affaires annuel déclaré</div>
                  <div class="fs-5 fw-bold">{{ formatMontant(dossier.chiffreAffairesAnnuel) }} Ar</div>
                  <div class="small" :class="depasseSeuil ? 'text-danger fw-semibold' : 'text-muted'">
                    Seuil IS / réel : {{ formatMontant(dossier.seuilChiffreAffaires) }} Ar
                    <template v-if="depasseSeuil"> — au-dessus du seuil</template>
                  </div>
                </div>
                <div class="col-12">
                  <div class="small text-muted text-uppercase fw-bold">Centre fiscal de rattachement</div>
                  <div class="fw-bold">
                    {{ dossier.centreNom }} <span class="badge bg-light text-dark border">{{ dossier.centreNiveau || '?' }}</span>
                  </div>
                  <div class="small text-muted">
                    Seuils : CF &lt; {{ formatMontant(dossier.seuilCentreSre) }} Ar ≤ SRE &lt; {{ formatMontant(dossier.seuilCentreDge) }} Ar ≤ DGE
                    — d'après son CA, ce contribuable relève du <strong>{{ dossier.niveauSelonCa }}</strong>.
                  </div>
                  <div v-if="centreTropHaut" class="small text-warning-emphasis fw-semibold mt-1">
                    <i class="bi bi-info-circle me-1"></i>Son CA relève d'un centre inférieur : un transfert peut être enregistré
                    par le chef de centre, après examen des pièces justifiant la baisse.
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>

        <!-- Actions du chef de centre -->
        <div class="col-lg-4">
          <div class="card border-0 shadow-sm h-100">
            <div class="card-body">
              <div class="small text-muted text-uppercase fw-bold mb-2"><i class="bi bi-person-badge me-1"></i>Actions du chef de centre</div>
              <template v-if="role === 'CHEF_CENTRE'">
                <div class="d-grid gap-2">
                  <button v-for="op in operationsDisponibles" :key="op.cle" type="button"
                          :class="['btn btn-sm text-start fw-semibold', operation === op.cle ? 'btn-dark' : 'btn-outline-' + op.couleur]"
                          @click="ouvrirOperation(op.cle)">
                    <i :class="['bi', op.icone, 'me-2']"></i>{{ op.libelle }}
                  </button>
                </div>
              </template>
              <p v-else class="small text-muted mb-0">
                Consultation seule. Les changements de régime, d'impôts, la cessation et la reprise sont réservés
                au chef de centre du contribuable, après examen des pièces.
              </p>
            </div>
          </div>
        </div>
      </div>

      <!-- Formulaire de l'opération -->
      <div v-if="operation && role === 'CHEF_CENTRE'" class="card border-0 shadow-sm mb-4 formulaire">
        <div class="card-header bg-white py-3 d-flex justify-content-between align-items-center">
          <h5 class="mb-0 fw-bold"><i :class="['bi', OPERATIONS[operation].icone, 'me-2']"></i>{{ OPERATIONS[operation].libelle }}</h5>
          <button class="btn-close" @click="operation = null"></button>
        </div>
        <form class="card-body" @submit.prevent="enregistrer">
          <p class="small text-muted">{{ OPERATIONS[operation].aide }}</p>
          <div class="row g-3">
            <div v-if="OPERATIONS[operation].champs.includes('regime')" class="col-md-4">
              <label class="form-label small fw-semibold">Nouveau régime</label>
              <select v-model="form.regime" class="form-select" required>
                <option value="IS">IS — Impôt Synthétique</option>
                <option value="IR">IR — Régime du réel (IR + TVA)</option>
              </select>
            </div>
            <div v-if="OPERATIONS[operation].champs.includes('centre')" class="col-md-4">
              <label class="form-label small fw-semibold">Nouveau centre</label>
              <select v-model="form.codeCentre" class="form-select" required>
                <option v-for="cf in autresCentres" :key="cf.code" :value="cf.code">
                  {{ cf.niveau }} — {{ cf.nom }}{{ cf.niveau === dossier.niveauSelonCa ? ' (selon le CA)' : '' }}
                </option>
              </select>
            </div>
            <div v-if="OPERATIONS[operation].champs.includes('impot')" class="col-md-4">
              <label class="form-label small fw-semibold">Impôt</label>
              <select v-model="form.codeImpot" class="form-select" required>
                <option value="IRSA">IRSA — Impôt sur les revenus salariaux</option>
              </select>
            </div>
            <div class="col-md-4">
              <label class="form-label small fw-semibold">{{ OPERATIONS[operation].libelleDate }}</label>
              <input v-model="form.dateEffet" type="date" class="form-control" required />
            </div>
            <div class="col-12">
              <label class="form-label small fw-semibold">Motif</label>
              <textarea v-model.trim="form.motif" class="form-control" rows="2" required
                        :placeholder="OPERATIONS[operation].exempleMotif"></textarea>
            </div>
            <div class="col-12">
              <label class="form-label small fw-semibold">Pièces justificatives présentées</label>
              <textarea v-model.trim="form.pieces" class="form-control" rows="2" required
                        :placeholder="OPERATIONS[operation].exemplePieces"></textarea>
            </div>
            <div class="col-12">
              <div class="form-check">
                <input id="verif" v-model="form.verifie" type="checkbox" class="form-check-input" />
                <label for="verif" class="form-check-label small">
                  J'ai reçu le contribuable et examiné les pièces originales. Ce changement sera enregistré à mon nom :
                  <strong>{{ auth.user?.nomComplet }} ({{ auth.user?.matricule }})</strong>.
                </label>
              </div>
            </div>
          </div>
          <div class="d-flex gap-2 mt-3">
            <button class="btn btn-primary fw-semibold" :disabled="!form.verifie || envoi">
              <span v-if="envoi" class="spinner-border spinner-border-sm me-1"></span>Enregistrer le changement
            </button>
            <button type="button" class="btn btn-outline-secondary" @click="operation = null">Annuler</button>
          </div>
        </form>
      </div>

      <!-- Assujettissements -->
      <div class="card border-0 shadow-sm mb-4">
        <div class="card-header bg-white py-3">
          <h5 class="mb-0 fw-bold">📋 Impôts du contribuable (assujettissements)</h5>
          <small class="text-muted">Un impôt terminé reste dû pour toutes les périodes jusqu'à sa date de fin.</small>
        </div>
        <div class="card-body p-0">
          <table class="table align-middle mb-0">
            <thead class="table-light small text-uppercase text-muted">
              <tr><th>Impôt</th><th>Périodicité</th><th>Du</th><th>Au</th><th>État</th><th>Dépend du régime</th></tr>
            </thead>
            <tbody>
              <tr v-for="a in dossier.assujettissements" :key="a.id" :class="{ 'text-muted': a.etat === 'ANNULE' }">
                <td><span class="badge bg-light text-dark border">{{ a.code }}</span> {{ a.libelle }}</td>
                <td>{{ a.periodicite === 'MENSUELLE' ? 'Mensuelle' : 'Annuelle' }}</td>
                <td>{{ formatDate(a.dateDebut) }}</td>
                <td>{{ a.dateFin ? formatDate(a.dateFin) : '—' }}</td>
                <td><span :class="['badge', ETATS[a.etat].badge]">{{ ETATS[a.etat].libelle }}</span></td>
                <td>{{ a.lieAuRegime ? 'Oui' : 'Non' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </template>

    <!-- ===== Journal (d'un contribuable, ou de tous) ===== -->
    <div class="card border-0 shadow-sm">
      <div class="card-header bg-white py-3 d-flex justify-content-between align-items-center flex-wrap gap-2">
        <div>
          <h5 class="mb-0 fw-bold">🔎 {{ dossier ? 'Historique des changements du dossier' : 'Journal de tous les changements' }}</h5>
          <small class="text-muted">Trace non modifiable : qui a changé quoi, quand, pourquoi et sur quelles pièces.</small>
        </div>
        <div class="btn-group btn-group-sm">
          <button v-for="o in ORIGINES" :key="o.cle" type="button"
                  :class="['btn', filtreOrigine === o.cle ? 'btn-dark' : 'btn-outline-secondary']" @click="filtreOrigine = o.cle">
            {{ o.libelle }}
          </button>
        </div>
      </div>
      <div class="card-body p-0">
        <div class="table-responsive">
          <table class="table table-hover align-middle mb-0">
            <thead class="table-light small text-uppercase text-muted">
              <tr>
                <th>Enregistré le</th><th v-if="!dossier">Contribuable</th><th>Changement</th><th>Effet</th>
                <th>Motif et pièces</th><th>Auteur</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="m in mouvementsFiltres" :key="m.id">
                <td class="text-nowrap small">{{ formatDateHeure(m.dateChangement) }}</td>
                <td v-if="!dossier">
                  <a href="#" class="fw-semibold text-decoration-none" @click.prevent="ouvrir(m.nif)">{{ m.raisonSociale }}</a>
                  <div class="small text-muted">{{ m.nif }}</div>
                </td>
                <td>
                  <span :class="['badge', TYPES[m.typeOperation]?.badge || 'bg-secondary']">{{ TYPES[m.typeOperation]?.libelle || m.typeOperation }}</span>
                  <div class="small mt-1">
                    <template v-if="m.ancienRegime || m.nouveauRegime">{{ m.ancienRegime || '—' }} → {{ m.nouveauRegime || '—' }}</template>
                    <template v-if="m.impot">{{ m.impot }}</template>
                    <template v-if="m.ancienCentre || m.nouveauCentre">{{ m.ancienCentre || '—' }} → {{ m.nouveauCentre || '—' }}</template>
                  </div>
                </td>
                <td class="text-nowrap">{{ formatDate(m.dateEffet) }}</td>
                <td class="small">
                  <div>{{ m.motif }}</div>
                  <div class="text-muted"><i class="bi bi-paperclip"></i> {{ m.piecesJustificatives || '—' }}</div>
                </td>
                <td class="small">
                  <template v-if="m.origine === 'AUTOMATIQUE'"><span class="badge bg-info-subtle text-info-emphasis"><i class="bi bi-cpu me-1"></i>Système</span></template>
                  <template v-else><i class="bi bi-person-badge me-1"></i>{{ m.agentNom }}<div class="text-muted">{{ m.agentMatricule }}</div></template>
                </td>
              </tr>
              <tr v-if="!mouvementsFiltres.length">
                <td :colspan="dossier ? 5 : 6" class="text-center text-muted py-4">Aucun changement enregistré.</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>
  </DgiLayout>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import DgiLayout from '@/layouts/DgiLayout.vue'
import api from '@/services/api'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const nifSaisi = ref(route.query.nif || '')
const dossier = ref(null)
const journal = ref([])
const chargement = ref(false)
const envoi = ref(false)
const erreur = ref('')
const succes = ref('')

onMounted(() => (nifSaisi.value ? ouvrir(nifSaisi.value) : chargerJournal()))

async function chargerJournal() {
  try {
    const { data } = await api.get('/dgi/dossiers/journal')
    journal.value = data
  } catch {
    erreur.value = 'Impossible de charger le journal des changements.'
  }
}

function rechercher() {
  if (nifSaisi.value) ouvrir(nifSaisi.value)
}

async function ouvrir(nif) {
  chargement.value = true
  erreur.value = ''
  succes.value = ''
  operation.value = null
  try {
    const { data } = await api.get(`/dgi/dossiers/${encodeURIComponent(nif)}`)
    dossier.value = data
    nifSaisi.value = nif
    router.replace({ query: { nif } })
  } catch (e) {
    erreur.value = e.response?.data?.message || 'Contribuable introuvable.'
  } finally {
    chargement.value = false
  }
}

function fermerDossier() {
  dossier.value = null
  router.replace({ query: {} })
  chargerJournal()
}

const depasseSeuil = computed(() =>
  dossier.value && Number(dossier.value.chiffreAffairesAnnuel) > Number(dossier.value.seuilChiffreAffaires))

// ---------- Opérations du chef de centre ----------
const OPERATIONS = {
  'changement-regime': {
    libelle: 'Changer de régime', icone: 'bi-arrow-left-right', couleur: 'primary', champs: ['regime'],
    libelleDate: "Date d'effet (1er janvier)",
    aide: "Ferme les impôts de l'ancien régime au 31 décembre précédent et ouvre ceux du nouveau. Les périodes antérieures restent dues.",
    exempleMotif: "Ex. : baisse du chiffre d'affaires 2025 à 180 000 000 Ar, sous le seuil",
    exemplePieces: 'Ex. : bilan et compte de résultat 2025, relevés bancaires',
  },
  'changement-centre': {
    libelle: 'Changer de centre fiscal', icone: 'bi-building', couleur: 'secondary', champs: ['centre'],
    libelleDate: "Date d'effet",
    aide: "Transfert vers un centre inférieur après une baisse justifiée du chiffre d'affaires. Le passage vers un centre supérieur est automatique. Après le transfert, seul le chef du nouveau centre pourra modifier ce dossier.",
    exempleMotif: "Ex. : CA 2025 tombé à 150 000 000 Ar, sous le seuil du SRE",
    exemplePieces: 'Ex. : bilan et compte de résultat 2025',
  },
  'ajout-impot': {
    libelle: 'Ajouter un impôt (IRSA)', icone: 'bi-plus-circle', couleur: 'success', champs: ['impot'],
    libelleDate: 'Date de début',
    aide: "Le contribuable devient employeur : l'IRSA sera attendu chaque mois à partir de cette date.",
    exempleMotif: 'Ex. : embauche de 3 salariés',
    exemplePieces: 'Ex. : contrats de travail, déclaration CNaPS',
  },
  'fin-impot': {
    libelle: "Fin d'un impôt (IRSA)", icone: 'bi-dash-circle', couleur: 'warning', champs: ['impot'],
    libelleDate: 'Date de fin',
    aide: "Plus aucune période attendue après cette date. Les périodes jusqu'à cette date restent à déclarer et à payer.",
    exempleMotif: 'Ex. : départ du dernier salarié',
    exemplePieces: 'Ex. : certificat de fin de contrat, dernière déclaration CNaPS',
  },
  cessation: {
    libelle: "Cessation d'activité", icone: 'bi-door-closed', couleur: 'danger', champs: [],
    libelleDate: 'Date de cessation',
    aide: "Ferme tous les impôts à cette date. Rien n'est effacé : les déclarations et dettes antérieures restent dues et relancées.",
    exempleMotif: "Ex. : fermeture définitive de l'établissement",
    exemplePieces: 'Ex. : radiation du registre du commerce, procès-verbal de dissolution',
  },
  reprise: {
    libelle: "Reprise d'activité", icone: 'bi-door-open', couleur: 'success', champs: ['regime'],
    libelleDate: 'Date de reprise',
    aide: 'Rouvre les impôts du régime choisi à partir de cette date.',
    exempleMotif: "Ex. : réouverture de l'activité",
    exemplePieces: 'Ex. : nouvelle inscription au registre du commerce',
  },
}
const operationsDisponibles = computed(() => {
  if (!dossier.value) return []
  const cesse = dossier.value.statutCode === 'CESSATION'
  const cles = cesse ? ['reprise'] : ['changement-regime', 'changement-centre', 'ajout-impot', 'fin-impot', 'cessation']
  return cles.map((cle) => ({ cle, ...OPERATIONS[cle] }))
})

const operation = ref(null)
const form = reactive({ regime: '', codeImpot: 'IRSA', codeCentre: '', dateEffet: '', motif: '', pieces: '', verifie: false })

const NIVEAUX = ['CF', 'SRE', 'DGE']
const centreTropHaut = computed(() =>
  dossier.value && NIVEAUX.indexOf(dossier.value.niveauSelonCa) < NIVEAUX.indexOf(dossier.value.centreNiveau))
const autresCentres = computed(() => (dossier.value?.centres || []).filter((cf) => cf.nom !== dossier.value.centreNom))

function ouvrirOperation(cle) {
  operation.value = cle
  const annee = new Date().getFullYear()
  const suggere = autresCentres.value.find((cf) => cf.niveau === dossier.value.niveauSelonCa) || autresCentres.value[0]
  Object.assign(form, {
    regime: dossier.value.regimeCode === 'IS' ? 'IR' : 'IS',
    codeImpot: 'IRSA',
    codeCentre: suggere?.code || '',
    dateEffet: cle === 'changement-regime' ? `${annee}-01-01` : new Date().toISOString().slice(0, 10),
    motif: '', pieces: '', verifie: false,
  })
}

async function enregistrer() {
  envoi.value = true
  erreur.value = ''
  succes.value = ''
  try {
    const { data } = await api.post(`/dgi/dossiers/${encodeURIComponent(dossier.value.nif)}/${operation.value}`, {
      matriculeAgent: auth.user?.matricule,
      regime: form.regime,
      codeImpot: form.codeImpot,
      codeCentre: form.codeCentre,
      dateEffet: form.dateEffet,
      motif: form.motif,
      pieces: form.pieces,
    })
    succes.value = `${OPERATIONS[operation.value].libelle} : changement enregistré à votre nom. Le contribuable en est notifié.`
    dossier.value = data
    operation.value = null
  } catch (e) {
    erreur.value = e.response?.data?.message || "L'enregistrement a échoué."
  } finally {
    envoi.value = false
  }
}

// ---------- Journal ----------
const ORIGINES = [
  { cle: 'TOUS', libelle: 'Tous' },
  { cle: 'CHEF_CENTRE', libelle: 'Chef de centre' },
  { cle: 'AUTOMATIQUE', libelle: 'Automatiques' },
]
const filtreOrigine = ref('TOUS')
const mouvementsFiltres = computed(() =>
  (dossier.value ? dossier.value.mouvements : journal.value)
    .filter((m) => filtreOrigine.value === 'TOUS' || m.origine === filtreOrigine.value))

const TYPES = {
  PASSAGE_AUTOMATIQUE_IS_IR: { libelle: 'Passage automatique au réel', badge: 'bg-info text-dark' },
  CHANGEMENT_REGIME: { libelle: 'Changement de régime', badge: 'bg-primary' },
  PASSAGE_AUTOMATIQUE_CENTRE: { libelle: 'Passage automatique de centre', badge: 'bg-info text-dark' },
  CHANGEMENT_CENTRE: { libelle: 'Changement de centre', badge: 'bg-secondary' },
  AJOUT_IMPOT: { libelle: "Ajout d'un impôt", badge: 'bg-success' },
  FIN_IMPOT: { libelle: "Fin d'un impôt", badge: 'bg-warning text-dark' },
  CESSATION: { libelle: "Cessation d'activité", badge: 'bg-dark' },
  REPRISE_ACTIVITE: { libelle: "Reprise d'activité", badge: 'bg-success' },
}
const ETATS = {
  EN_COURS: { libelle: 'En cours', badge: 'bg-success' },
  A_VENIR: { libelle: 'À venir', badge: 'bg-warning text-dark' },
  TERMINE: { libelle: 'Terminé', badge: 'bg-secondary' },
  ANNULE: { libelle: 'Annulé (jamais commencé)', badge: 'bg-light text-muted border' },
}

const formatMontant = (v) => Number(v || 0).toLocaleString('fr-FR', { maximumFractionDigits: 0 })
const formatDate = (iso) => (iso ? new Date(iso).toLocaleDateString('fr-FR') : '—')
const formatDateHeure = (iso) => (iso ? new Date(iso).toLocaleString('fr-FR', { dateStyle: 'short', timeStyle: 'short' }) : '—')
</script>

<style scoped>
.formulaire { border-left: 4px solid #2563eb !important; }
</style>
