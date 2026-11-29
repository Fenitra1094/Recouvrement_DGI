<template>
  <DgiLayout>
    <div class="ui-tete">
      <div>
        <h1>Contribuables</h1>
        <p>Les contribuables de votre centre fiscal, avec leur situation calculée à ce jour. Cliquez sur une ligne pour ouvrir la fiche.</p>
      </div>
      <div class="ui-tete-actions">
        <button class="ui-btn" :disabled="chargement" @click="charger">
          <i :class="['bi', 'bi-arrow-clockwise', { 'ui-tourne': chargement }]"></i> Actualiser
        </button>
      </div>
    </div>

    <div v-if="erreur" class="ui-message erreur">{{ erreur }}</div>

    <!-- ===== Indicateurs ===== -->
    <div class="ui-kpis">
      <div class="ui-kpi phare">
        <small>Reste dû (sélection)</small>
        <strong>{{ montant(totalReste) }}<em>Ar</em></strong>
        <span>{{ filtres_resultat.length }} contribuable(s) affiché(s)</span>
      </div>
      <div class="ui-kpi">
        <small>En retard de paiement</small>
        <strong class="rouge">{{ compte('EN_RETARD') }}</strong>
        <span>au moins une obligation impayée</span>
      </div>
      <div class="ui-kpi">
        <small>Déclarations manquantes</small>
        <strong class="orange">{{ compte('NON_DECLAREE') }}</strong>
        <span>au moins une période non déclarée</span>
      </div>
      <div class="ui-kpi">
        <small>À jour</small>
        <strong class="vert">{{ compte('A_JOUR') }}</strong>
        <span>aucune obligation en défaut</span>
      </div>
    </div>

    <!-- ===== Filtres ===== -->
    <section class="ui-filtres">
      <label class="ui-champ ui-champ-large">
        <span>Recherche</span>
        <div class="ui-recherche">
          <i class="bi bi-search"></i>
          <input v-model="filtres.recherche" type="search" placeholder="NIF, raison sociale, téléphone…" />
        </div>
      </label>
      <label class="ui-champ">
        <span>Régime</span>
        <select v-model="filtres.regime">
          <option value="">Tous</option>
          <option value="IS">IS — Impôt Synthétique</option>
          <option value="IR">IR — Régime du réel</option>
        </select>
      </label>
      <label class="ui-champ">
        <span>Statut</span>
        <select v-model="filtres.statut">
          <option value="">Tous</option>
          <option value="ACTIF">Actif</option>
          <option value="CESSATION">Cessation</option>
        </select>
      </label>
      <div class="ui-champ">
        <span>Situation</span>
        <div class="ui-puces">
          <button v-for="s in SEGMENTS" :key="s.cle" :class="{ actif: filtres.situation === s.cle }" @click="filtres.situation = s.cle">
            {{ s.libelle }}<span class="nb">{{ compte(s.cle) }}</span>
          </button>
        </div>
      </div>
      <button v-if="filtresActifs" class="ui-lien" @click="reinitialiser"><i class="bi bi-x-lg"></i> Effacer</button>
    </section>

    <!-- ===== Liste ===== -->
    <section class="ui-carte">
      <div v-if="chargement && !liste.length" class="ui-vide"><span class="spinner-border spinner-border-sm"></span> Chargement…</div>
      <div v-else-if="!filtres_resultat.length" class="ui-vide"><i class="bi bi-funnel"></i>Aucun contribuable ne correspond à ces filtres.</div>
      <div v-else class="ui-table-zone">
        <table class="ui-table">
          <thead>
            <tr>
              <th>Contribuable</th><th>Centre</th><th>Régime</th><th>Situation</th>
              <th class="num">Reste dû</th><th class="num">Retard max</th><th>Défauts</th><th></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="c in filtres_resultat" :key="c.nif" class="cliquable" @click="ouvrir(c.nif)">
              <td>
                <span class="principal">{{ c.raisonSociale }}</span>
                <span class="secondaire ui-mono">NIF {{ c.nif }}</span>
              </td>
              <td>
                <span class="ui-badge">{{ niveauCentre(c.centreCode) }}</span>
                <span class="secondaire">{{ c.centreNom }}</span>
              </td>
              <td><span class="ui-badge nuit">{{ c.regimeCode }}</span></td>
              <td>
                <span :class="['ui-badge', situation(c.situation).ton]"><i class="ui-point"></i>{{ situation(c.situation).libelle }}</span>
                <span v-if="c.statutCode === 'CESSATION'" class="secondaire">Cessation d'activité</span>
              </td>
              <td class="num">
                <strong :class="{ rouge: Number(c.resteAPayer) > 0 }">{{ montant(c.resteAPayer) }} Ar</strong>
              </td>
              <td class="num">{{ c.joursRetardMax ? c.joursRetardMax + ' j' : '—' }}</td>
              <td>
                <span v-if="c.nbEnRetard" class="ui-badge danger">{{ c.nbEnRetard }} impayée(s)</span>
                <span v-if="c.nbNonDeclarees" class="ui-badge alerte ms-1">{{ c.nbNonDeclarees }} non décl.</span>
                <span v-if="!c.nbEnRetard && !c.nbNonDeclarees" class="text-muted">—</span>
              </td>
              <td class="num"><i class="bi bi-chevron-right text-muted"></i></td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </DgiLayout>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import DgiLayout from '@/layouts/DgiLayout.vue'
import api from '@/services/api'
import { montant, situation } from '@/utils/format'

const router = useRouter()
const liste = ref([])
const chargement = ref(false)
const erreur = ref('')

onMounted(charger)

async function charger() {
  chargement.value = true
  erreur.value = ''
  try {
    const { data } = await api.get('/dgi/contribuables', { timeout: 60000 })
    liste.value = data
  } catch {
    erreur.value = 'Impossible de charger les contribuables. Vérifiez que le serveur est démarré.'
  } finally {
    chargement.value = false
  }
}

const SEGMENTS = [
  { cle: '', libelle: 'Toutes' },
  { cle: 'EN_RETARD', libelle: 'En retard' },
  { cle: 'NON_DECLAREE', libelle: 'Non déclarées' },
  { cle: 'ECHEANCE_PROCHE', libelle: 'Échéance proche' },
  { cle: 'A_JOUR', libelle: 'À jour' },
]

const DEFAUT = { recherche: '', regime: '', statut: '', situation: '' }
const filtres = reactive({ ...DEFAUT })
const filtresActifs = computed(() => Object.keys(DEFAUT).some((k) => filtres[k] !== DEFAUT[k]))
const reinitialiser = () => Object.assign(filtres, DEFAUT)

const centres = computed(() => {
  const vus = new Map()
  liste.value.forEach((c) => c.centreCode && vus.set(c.centreCode, { code: c.centreCode, nom: c.centreNom }))
  return [...vus.values()]
})
const niveauCentre = (code) => (code || '').split('_')[0] || '—'

function correspond(c, sansSituation = false) {
  const q = filtres.recherche.trim().toLowerCase()
  return (!q || `${c.nif} ${c.raisonSociale} ${c.telephone || ''} ${c.email || ''}`.toLowerCase().includes(q))
    && (!filtres.regime || c.regimeCode === filtres.regime)
    && (!filtres.statut || c.statutCode === filtres.statut)
    && (sansSituation || !filtres.situation || c.situation === filtres.situation)
}
const filtres_resultat = computed(() => liste.value.filter((c) => correspond(c)))
// Nombre de contribuables par situation, avec les autres filtres appliqués
const compte = (cle) => liste.value.filter((c) => correspond(c, true) && (!cle || c.situation === cle)).length
const totalReste = computed(() => filtres_resultat.value.reduce((s, c) => s + Number(c.resteAPayer || 0), 0))

const ouvrir = (nif) => router.push(`/dgi/contribuables/${nif}`)
</script>

<style scoped>
.rouge { color: var(--ui-danger); }
</style>
