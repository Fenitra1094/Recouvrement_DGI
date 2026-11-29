<template>
  <DgiLayout v-slot="{ role }">
    <div class="ui-tete">
      <div>
        <h1>Régime & assujettissements</h1>
        <p>
          Aucune demande en ligne : le contribuable se présente au centre avec ses pièces, le chef de centre les examine
          et enregistre lui-même le changement, tracé à son nom. Les passages vers l'IR et vers un centre supérieur sont automatiques.
        </p>
      </div>
    </div>

    <!-- ===== Ouvrir un dossier ===== -->
    <form class="ui-filtres" @submit.prevent="rechercher">
      <label class="ui-champ ui-champ-large">
        <span>NIF du contribuable</span>
        <div class="ui-recherche">
          <i class="bi bi-search"></i>
          <input v-model.trim="nifSaisi" placeholder="Ex. 3009876543" />
        </div>
      </label>
      <button class="ui-btn ui-btn-primaire" :disabled="!nifSaisi || chargement">
        <span v-if="chargement" class="spinner-border spinner-border-sm"></span>
        <i v-else class="bi bi-folder2-open"></i> Ouvrir le dossier
      </button>
      <button v-if="dossier" type="button" class="ui-btn" @click="fermerDossier">
        <i class="bi bi-journal-text"></i> Journal de tous les changements
      </button>
    </form>

    <div v-if="erreur" class="ui-message erreur">{{ erreur }}</div>
    <div v-if="succes" class="ui-message ok d-flex justify-content-between gap-3">
      <span><i class="bi bi-check2-circle"></i> {{ succes }}</span>
      <button class="btn-close" @click="succes = ''"></button>
    </div>

    <!-- ===== Dossier d'un contribuable ===== -->
    <template v-if="dossier">
      <section class="identite">
        <div>
          <h2>{{ dossier.raisonSociale }}</h2>
          <div class="identite-meta">
            <span class="ui-mono">NIF {{ dossier.nif }}</span>
            <router-link :to="`/dgi/contribuables/${dossier.nif}`"><i class="bi bi-person-vcard"></i> Voir la fiche</router-link>
          </div>
        </div>
        <span :class="['ui-badge', dossier.statutCode === 'CESSATION' ? 'nuit' : 'ok']">{{ dossier.statutLibelle }}</span>
      </section>

      <div class="disposition">
        <div class="colonne-principale">
          <!-- Situation : régime, CA, centre -->
          <div class="tuiles">
            <div class="tuile">
              <small>Régime actuel</small>
              <strong>{{ dossier.regimeLibelle }}</strong>
              <span class="ui-badge nuit">{{ dossier.regimeCode }}</span>
            </div>
            <div class="tuile">
              <small>Chiffre d'affaires annuel déclaré</small>
              <strong>{{ formatMontant(dossier.chiffreAffairesAnnuel) }} Ar</strong>
              <span :class="depasseSeuil ? 'texte-danger' : ''">Seuil IS / réel : {{ formatMontant(dossier.seuilChiffreAffaires) }} Ar</span>
            </div>
            <div class="tuile">
              <small>Centre de rattachement</small>
              <strong>{{ dossier.centreNom }}</strong>
              <span>Selon le CA : <b>{{ dossier.niveauSelonCa }}</b> (actuel : {{ dossier.centreNiveau || '?' }})</span>
            </div>
          </div>
          <div v-if="centreTropHaut" class="ui-message alerte">
            <i class="bi bi-info-circle"></i> Son chiffre d'affaires relève d'un centre inférieur : un transfert peut être
            enregistré par le chef de centre, après examen des pièces justifiant la baisse.
          </div>

          <!-- Formulaire de l'opération -->
          <section v-if="operation && role === 'CHEF_CENTRE'" class="ui-carte formulaire">
            <div class="ui-carte-tete">
              <h2><i :class="['bi', OPERATIONS[operation].icone]"></i> {{ OPERATIONS[operation].libelle }}</h2>
              <button class="btn-close" @click="operation = null"></button>
            </div>
            <form class="ui-carte-corps" @submit.prevent="enregistrer">
              <p class="aide">{{ OPERATIONS[operation].aide }}</p>
              <div class="champs">
                <label v-if="OPERATIONS[operation].champs.includes('regime')" class="ui-champ">
                  <span>Nouveau régime</span>
                  <select v-model="form.regime" required>
                    <option value="IS">IS — Impôt Synthétique</option>
                    <option value="IR">IR — Régime du réel (IR + TVA)</option>
                  </select>
                </label>
                <label v-if="OPERATIONS[operation].champs.includes('centre')" class="ui-champ">
                  <span>Nouveau centre</span>
                  <select v-model="form.codeCentre" required>
                    <option v-for="cf in autresCentres" :key="cf.code" :value="cf.code">
                      {{ cf.niveau }} — {{ cf.nom }}{{ cf.niveau === dossier.niveauSelonCa ? ' (selon le CA)' : '' }}
                    </option>
                  </select>
                </label>
                <label v-if="OPERATIONS[operation].champs.includes('impot')" class="ui-champ">
                  <span>Impôt</span>
                  <select v-model="form.codeImpot" required>
                    <option value="IRSA">IRSA — Impôt sur les revenus salariaux</option>
                  </select>
                </label>
                <label class="ui-champ">
                  <span>{{ OPERATIONS[operation].libelleDate }}</span>
                  <input v-model="form.dateEffet" type="date" required />
                </label>
                <label class="ui-champ">
                  <span>N° du dossier papier</span>
                  <input v-model.trim="form.referenceDossier" required
                         :placeholder="`Ex. : ${dossier.centreNiveau || 'CF'}-${new Date().getFullYear()}-0045`" />
                </label>
                <label class="ui-champ plein">
                  <span>Motif</span>
                  <textarea v-model.trim="form.motif" rows="2" required :placeholder="OPERATIONS[operation].exempleMotif"></textarea>
                </label>
              </div>
              <p class="aide petit">Pièces attendues : {{ OPERATIONS[operation].exemplePieces.replace('Ex. : ', '') }}. Elles restent au dossier papier.</p>
              <label class="engagement">
                <input v-model="form.verifie" type="checkbox" />
                <span>J'ai reçu le contribuable et examiné les pièces originales. Ce changement sera enregistré à mon nom :
                  <strong>{{ auth.user?.nomComplet }} ({{ auth.user?.matricule }})</strong>.</span>
              </label>
              <div class="d-flex gap-2 mt-3">
                <button class="ui-btn ui-btn-primaire" :disabled="!form.verifie || envoi">
                  <span v-if="envoi" class="spinner-border spinner-border-sm"></span> Enregistrer le changement
                </button>
                <button type="button" class="ui-btn" @click="operation = null">Annuler</button>
              </div>
            </form>
          </section>

          <!-- Assujettissements -->
          <section class="ui-carte">
            <div class="ui-carte-tete">
              <h2>Impôts du contribuable</h2>
              <small>Un impôt terminé reste dû jusqu'à sa date de fin</small>
            </div>
            <div class="ui-table-zone">
              <table class="ui-table">
                <thead><tr><th>Impôt</th><th>Périodicité</th><th>Du</th><th>Au</th><th>État</th><th>Lié au régime</th></tr></thead>
                <tbody>
                  <tr v-for="a in dossier.assujettissements" :key="a.id" :class="{ annule: a.etat === 'ANNULE' }">
                    <td><span class="ui-impot" :style="{ '--c': couleurImpot(a.code) }">{{ a.code }}</span> {{ a.libelle }}</td>
                    <td>{{ a.periodicite === 'MENSUELLE' ? 'Mensuelle' : 'Annuelle' }}</td>
                    <td>{{ formatDate(a.dateDebut) }}</td>
                    <td>{{ a.dateFin ? formatDate(a.dateFin) : '—' }}</td>
                    <td><span :class="['ui-badge', ETATS[a.etat].ton]">{{ ETATS[a.etat].libelle }}</span></td>
                    <td>{{ a.lieAuRegime ? 'Oui' : 'Non' }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </section>
        </div>

        <!-- Actions -->
        <aside class="ui-carte actions">
          <div class="ui-carte-tete"><h2><i class="bi bi-person-badge"></i> Actions du chef de centre</h2></div>
          <div class="ui-carte-corps">
            <template v-if="role === 'CHEF_CENTRE'">
              <button v-for="op in operationsDisponibles" :key="op.cle" type="button"
                      :class="['action', op.ton, { actif: operation === op.cle }]" @click="ouvrirOperation(op.cle)">
                <i :class="['bi', op.icone]"></i><span>{{ op.libelle }}</span><i class="bi bi-chevron-right fleche"></i>
              </button>
            </template>
            <p v-else class="aide mb-0">
              Consultation seule. Les changements de régime, de centre, d'impôts, la cessation et la reprise sont réservés
              au chef de centre du contribuable, après examen des pièces.
            </p>
          </div>
        </aside>
      </div>
    </template>

    <!-- ===== Journal (d'un contribuable, ou de tous) ===== -->
    <section class="ui-carte">
      <div class="ui-carte-tete">
        <div>
          <h2>{{ dossier ? 'Historique du dossier' : 'Journal de tous les changements' }}</h2>
          <small>Trace non modifiable : qui a changé quoi, quand, pourquoi, et où sont les pièces.</small>
        </div>
      </div>
      <div class="filtres-journal">
        <div v-if="!dossier" class="ui-recherche petit-champ">
          <i class="bi bi-search"></i>
          <input v-model="filtreTexte" type="search" placeholder="Contribuable, NIF, motif, n° de dossier…" />
        </div>
        <select v-model="filtreType" class="petit-champ">
          <option value="">Tous les changements</option>
          <option v-for="(t, code) in TYPES" :key="code" :value="code">{{ t.libelle }}</option>
        </select>
        <div class="ui-puces">
          <button v-for="o in ORIGINES" :key="o.cle" :class="{ actif: filtreOrigine === o.cle }" @click="filtreOrigine = o.cle">{{ o.libelle }}</button>
        </div>
      </div>
      <div v-if="!mouvementsFiltres.length" class="ui-vide"><i class="bi bi-clock-history"></i>Aucun changement enregistré.</div>
      <div v-else class="ui-table-zone">
        <table class="ui-table">
          <thead>
            <tr><th>Enregistré le</th><th v-if="!dossier">Contribuable</th><th>Changement</th><th>Effet</th><th>Motif</th><th>Auteur</th></tr>
          </thead>
          <tbody>
            <tr v-for="m in mouvementsFiltres" :key="m.id">
              <td class="text-nowrap">{{ formatDateHeure(m.dateChangement) }}</td>
              <td v-if="!dossier">
                <a href="#" class="principal lien" @click.prevent="ouvrir(m.nif)">{{ m.raisonSociale }}</a>
                <span class="secondaire ui-mono">{{ m.nif }}</span>
              </td>
              <td>
                <span :class="['ui-badge', TYPES[m.typeOperation]?.ton]">{{ m.typeOperationLibelle || m.typeOperation }}</span>
                <span class="secondaire">
                  <template v-if="m.ancienRegime || m.nouveauRegime">{{ m.ancienRegime || '—' }} → {{ m.nouveauRegime || '—' }}</template>
                  <template v-if="m.impot">{{ m.impot }}</template>
                  <template v-if="m.ancienCentre || m.nouveauCentre">{{ m.ancienCentre || '—' }} → {{ m.nouveauCentre || '—' }}</template>
                </span>
              </td>
              <td class="text-nowrap">{{ formatDate(m.dateEffet) }}</td>
              <td>
                {{ m.motif }}
                <span v-if="m.referenceDossier" class="secondaire"><i class="bi bi-folder2"></i> Dossier papier {{ m.referenceDossier }}</span>
              </td>
              <td>
                <span v-if="m.origine === 'AUTOMATIQUE'" class="ui-badge info"><i class="bi bi-cpu"></i> Système</span>
                <template v-else><span class="principal">{{ m.agentNom }}</span><span class="secondaire ui-mono">{{ m.agentMatricule }}</span></template>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </DgiLayout>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import DgiLayout from '@/layouts/DgiLayout.vue'
import api from '@/services/api'
import { useAuthStore } from '@/stores/auth'
import { couleurImpot } from '@/utils/format'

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
  nifSaisi.value = ''
  router.replace({ query: {} })
  chargerJournal()
}

const depasseSeuil = computed(() =>
  dossier.value && Number(dossier.value.chiffreAffairesAnnuel) > Number(dossier.value.seuilChiffreAffaires))

// ---------- Opérations du chef de centre ----------
const OPERATIONS = {
  'changement-regime': {
    libelle: 'Changer de régime', icone: 'bi-arrow-left-right', ton: 'bleu', champs: ['regime'],
    libelleDate: "Date d'effet (1er janvier)",
    aide: "Ferme les impôts de l'ancien régime au 31 décembre précédent et ouvre ceux du nouveau. Les périodes antérieures restent dues.",
    exempleMotif: "Ex. : baisse du chiffre d'affaires 2025 à 180 000 000 Ar, sous le seuil",
    exemplePieces: 'Ex. : bilan et compte de résultat 2025, relevés bancaires',
  },
  'changement-centre': {
    libelle: 'Changer de centre fiscal', icone: 'bi-building', ton: 'bleu', champs: ['centre'],
    libelleDate: "Date d'effet",
    aide: "Transfert vers un centre inférieur après une baisse justifiée du chiffre d'affaires. Le passage vers un centre supérieur est automatique. Après le transfert, seul le chef du nouveau centre pourra modifier ce dossier.",
    exempleMotif: "Ex. : CA 2025 tombé à 150 000 000 Ar, sous le seuil du SRE",
    exemplePieces: 'Ex. : bilan et compte de résultat 2025',
  },
  'ajout-impot': {
    libelle: 'Ajouter un impôt (IRSA)', icone: 'bi-plus-circle', ton: 'vert', champs: ['impot'],
    libelleDate: 'Date de début',
    aide: "Le contribuable devient employeur : l'IRSA sera attendu chaque mois à partir de cette date.",
    exempleMotif: 'Ex. : embauche de 3 salariés',
    exemplePieces: 'Ex. : contrats de travail, déclaration CNaPS',
  },
  'fin-impot': {
    libelle: "Fin d'un impôt (IRSA)", icone: 'bi-dash-circle', ton: 'orange', champs: ['impot'],
    libelleDate: 'Date de fin',
    aide: "Plus aucune période attendue après cette date. Les périodes jusqu'à cette date restent à déclarer et à payer.",
    exempleMotif: 'Ex. : départ du dernier salarié',
    exemplePieces: 'Ex. : certificat de fin de contrat, dernière déclaration CNaPS',
  },
  cessation: {
    libelle: "Cessation d'activité", icone: 'bi-door-closed', ton: 'rouge', champs: [],
    libelleDate: 'Date de cessation',
    aide: "Ferme tous les impôts à cette date. Rien n'est effacé : les déclarations et dettes antérieures restent dues et relancées.",
    exempleMotif: "Ex. : fermeture définitive de l'établissement",
    exemplePieces: 'Ex. : radiation du registre du commerce, procès-verbal de dissolution',
  },
  reprise: {
    libelle: "Reprise d'activité", icone: 'bi-door-open', ton: 'vert', champs: ['regime'],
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
const form = reactive({ regime: '', codeImpot: 'IRSA', codeCentre: '', dateEffet: '', motif: '', referenceDossier: '', verifie: false })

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
    motif: '', referenceDossier: '', verifie: false,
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
      referenceDossier: form.referenceDossier,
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
const filtreType = ref('')
const filtreTexte = ref('')
const mouvementsFiltres = computed(() => {
  const q = filtreTexte.value.trim().toLowerCase()
  return (dossier.value ? dossier.value.mouvements : journal.value)
    .filter((m) => filtreOrigine.value === 'TOUS' || m.origine === filtreOrigine.value)
    .filter((m) => !filtreType.value || m.typeOperation === filtreType.value)
    .filter((m) => !q || `${m.raisonSociale} ${m.nif} ${m.motif} ${m.referenceDossier || ''}`.toLowerCase().includes(q))
})

const TYPES = {
  PASSAGE_AUTOMATIQUE_IS_IR: { libelle: 'Passage automatique au réel', ton: 'info' },
  PASSAGE_AUTOMATIQUE_CENTRE: { libelle: 'Passage automatique de centre', ton: 'info' },
  CHANGEMENT_REGIME: { libelle: 'Changement de régime', ton: 'nuit' },
  CHANGEMENT_CENTRE: { libelle: 'Changement de centre', ton: 'nuit' },
  AJOUT_IMPOT: { libelle: "Ajout d'un impôt", ton: 'ok' },
  FIN_IMPOT: { libelle: "Fin d'un impôt", ton: 'alerte' },
  CESSATION: { libelle: "Cessation d'activité", ton: 'danger' },
  REPRISE_ACTIVITE: { libelle: "Reprise d'activité", ton: 'ok' },
}
const ETATS = {
  EN_COURS: { libelle: 'En cours', ton: 'ok' },
  A_VENIR: { libelle: 'À venir', ton: 'alerte' },
  TERMINE: { libelle: 'Terminé', ton: '' },
  ANNULE: { libelle: 'Annulé (jamais commencé)', ton: '' },
}

const formatMontant = (v) => Number(v || 0).toLocaleString('fr-FR', { maximumFractionDigits: 0 })
const formatDate = (iso) => (iso ? new Date(iso).toLocaleDateString('fr-FR') : '—')
const formatDateHeure = (iso) => (iso ? new Date(iso).toLocaleString('fr-FR', { dateStyle: 'short', timeStyle: 'short' }) : '—')
</script>

<style scoped>
.identite { display: flex; justify-content: space-between; align-items: center; gap: 1rem; flex-wrap: wrap; margin-bottom: 1.1rem;
  padding: 1.1rem 1.4rem; background: #fff; border: 1px solid var(--ui-trait); border-radius: 14px; position: relative; overflow: hidden; }
.identite::before { content: ''; position: absolute; left: 0; top: 0; bottom: 0; width: 4px; background: var(--ui-or); }
.identite h2 { margin: 0; font-family: 'Source Serif 4', Georgia, serif; font-size: 1.4rem; font-weight: 700; color: var(--ui-nuit); }
.identite-meta { display: flex; gap: 1.2rem; margin-top: .3rem; font-size: .84rem; color: var(--ui-gris); }
.identite-meta a { color: var(--ui-bleu); text-decoration: none; font-weight: 600; }

.disposition { display: grid; grid-template-columns: minmax(0, 1fr) 290px; gap: 1.25rem; align-items: start; margin-bottom: 1.25rem; }
.colonne-principale { display: flex; flex-direction: column; gap: 1.1rem; min-width: 0; }
.colonne-principale .ui-message { margin: 0; }

.tuiles { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 1rem; }
.tuile { display: flex; flex-direction: column; gap: .3rem; padding: 1rem 1.15rem; background: #fff; border: 1px solid var(--ui-trait); border-radius: 14px; min-width: 0; }
.tuile small { font-size: .7rem; font-weight: 700; letter-spacing: .07em; text-transform: uppercase; color: var(--ui-gris-2); }
.tuile strong { font-size: 1.05rem; color: var(--ui-nuit); overflow-wrap: anywhere; }
.tuile span:not(.ui-badge) { font-size: .78rem; color: var(--ui-gris); }
.tuile .ui-badge { align-self: flex-start; }
.texte-danger { color: var(--ui-danger) !important; font-weight: 600; }

.formulaire { border-left: 4px solid var(--ui-or); }
.formulaire h2 .bi { color: var(--ui-or); margin-right: .3rem; }
.aide { font-size: .86rem; color: #475467; line-height: 1.5; }
.aide.petit { font-size: .8rem; color: var(--ui-gris); margin: .8rem 0 0; }
.champs { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 1rem; }
.champs .ui-champ select, .champs .ui-champ input, .champs .ui-champ textarea { min-width: 0; width: 100%; }
.champs .plein { grid-column: 1 / -1; }
.engagement { display: flex; gap: .6rem; align-items: flex-start; margin-top: 1rem; padding: .8rem 1rem; border-radius: 10px;
  background: #f6f1e4; font-size: .84rem; color: #5b4514; }
.engagement input { margin-top: .2rem; }

.actions { position: sticky; top: 76px; }
.action { width: 100%; display: flex; align-items: center; gap: .7rem; padding: .7rem .8rem; margin-bottom: .45rem; border-radius: 10px;
  border: 1px solid var(--ui-trait); background: #fff; color: var(--ui-encre); font-size: .87rem; font-weight: 600; text-align: left;
  transition: border-color .15s, background-color .15s; }
.action > .bi:first-child { width: 30px; height: 30px; flex-shrink: 0; display: grid; place-items: center; border-radius: 8px;
  background: var(--fond); color: var(--c); }
.action span { flex: 1; }
.action .fleche { color: #a3b0c2; font-size: .8rem; }
.action:hover { border-color: #c7d2e0; background: #fbfcfe; }
.action.actif { border-color: var(--ui-nuit); box-shadow: 0 0 0 2px rgba(11, 31, 58, .08); }
.action.bleu { --c: var(--ui-info); --fond: var(--ui-info-fond); }
.action.vert { --c: var(--ui-ok); --fond: var(--ui-ok-fond); }
.action.orange { --c: var(--ui-alerte); --fond: var(--ui-alerte-fond); }
.action.rouge { --c: var(--ui-danger); --fond: var(--ui-danger-fond); }

.filtres-journal { display: flex; flex-wrap: wrap; gap: .75rem; align-items: center; padding: .9rem 1.3rem; border-bottom: 1px solid #f0f3f7; }
.petit-champ { min-width: 220px; }
select.petit-champ, .petit-champ input { padding: .45rem .75rem; border: 1px solid #dbe1ea; border-radius: 9px; font-size: .86rem; background: #fff; }
.petit-champ input { width: 100%; padding-left: 2.2rem; }
.lien { text-decoration: none; }
.lien:hover { text-decoration: underline; }
tr.annule td { opacity: .5; }

@media (max-width: 1199px) {
  .disposition { grid-template-columns: 1fr; }
  .actions { position: static; }
}
@media (max-width: 767px) { .tuiles { grid-template-columns: 1fr; } }
</style>
