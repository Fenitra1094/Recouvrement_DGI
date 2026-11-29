<template>
  <DgiLayout v-slot="{ role }">
    <router-link to="/dgi/contribuables" class="retour"><i class="bi bi-arrow-left"></i> Tous les contribuables</router-link>

    <div v-if="erreur" class="ui-message erreur">{{ erreur }}</div>
    <div v-if="chargement && !fiche" class="ui-vide"><span class="spinner-border spinner-border-sm"></span> Chargement de la fiche…</div>

    <template v-if="fiche">
      <!-- ===== Identité ===== -->
      <section class="identite">
        <div class="identite-gauche">
          <span class="monogramme">{{ initiales }}</span>
          <div>
            <h1>{{ id.raisonSociale }}</h1>
            <div class="identite-meta">
              <span class="ui-mono">NIF {{ id.nif }}</span>
              <span><i class="bi bi-building"></i> {{ id.centreNom }}</span>
              <span><i class="bi bi-diagram-3"></i> {{ fiche.regimeLibelle }} ({{ id.regimeCode }})</span>
            </div>
          </div>
        </div>
        <div class="identite-droite">
          <span :class="['ui-badge', situation(id.situation).ton, 'grand']"><i class="ui-point"></i>{{ situation(id.situation).libelle }}</span>
          <span :class="['ui-badge', id.statutCode === 'CESSATION' ? 'nuit' : 'ok']">{{ id.statutLibelle }}</span>
        </div>
      </section>

      <!-- ===== Indicateurs ===== -->
      <div class="ui-kpis">
        <div class="ui-kpi phare">
          <small>Reste dû à ce jour</small>
          <strong>{{ montant(id.resteAPayer) }}<em>Ar</em></strong>
          <span>principal {{ montant(fiche.soldePrincipal) }} Ar · pénalités {{ montant(fiche.soldePenalites) }} Ar</span>
        </div>
        <div class="ui-kpi">
          <small>Total payé</small>
          <strong class="vert">{{ montant(fiche.totalPaye) }}<em>Ar</em></strong>
          <span>{{ paiementsValides }} paiement(s) validé(s)</span>
        </div>
        <div class="ui-kpi">
          <small>Obligations impayées</small>
          <strong :class="id.nbEnRetard ? 'rouge' : ''">{{ id.nbEnRetard }}</strong>
          <span>retard maximum : {{ id.joursRetardMax ? id.joursRetardMax + ' jours' : '—' }}</span>
        </div>
        <div class="ui-kpi">
          <small>Déclarations manquantes</small>
          <strong :class="id.nbNonDeclarees ? 'orange' : ''">{{ id.nbNonDeclarees }}</strong>
          <span>{{ fiche.relances.length }} relance(s) reçue(s)</span>
        </div>
      </div>

      <!-- ===== Onglets ===== -->
      <nav class="ui-onglets">
        <button v-for="o in ONGLETS" :key="o.cle" :class="{ actif: onglet === o.cle }" @click="onglet = o.cle">
          <i :class="['bi', o.icone]"></i>{{ o.libelle }}<span v-if="o.nb !== undefined" class="nb">{{ o.nb }}</span>
        </button>
      </nav>

      <!-- Filtres communs aux onglets -->
      <section class="ui-filtres">
        <label class="ui-champ">
          <span>Impôt</span>
          <select v-model="filtres.impot">
            <option value="">Tous les impôts</option>
            <option v-for="c in impotsDisponibles" :key="c" :value="c">{{ c }}</option>
          </select>
        </label>
        <label class="ui-champ">
          <span>Année</span>
          <select v-model="filtres.annee">
            <option value="">Toutes les années</option>
            <option v-for="a in anneesDisponibles" :key="a" :value="a">{{ a }}</option>
          </select>
        </label>
        <label v-if="onglet === 'paiements'" class="ui-champ">
          <span>Statut</span>
          <select v-model="filtres.statutPaiement">
            <option value="">Tous</option>
            <option value="VALIDE">Validé</option>
            <option value="EN_ATTENTE">En attente</option>
            <option value="REJETE">Rejeté</option>
          </select>
        </label>
        <label v-if="onglet === 'relances'" class="ui-champ">
          <span>Niveau</span>
          <select v-model="filtres.niveau">
            <option value="">Tous</option>
            <option v-for="(n, code) in NIVEAUX_RELANCE" :key="code" :value="code">{{ n.libelle }}</option>
          </select>
        </label>
        <button v-if="filtresActifs" class="ui-lien" @click="reinitialiser"><i class="bi bi-x-lg"></i> Effacer</button>
      </section>

      <!-- Obligations -->
      <section v-if="onglet === 'obligations'" class="ui-carte">
        <div class="ui-carte-tete">
          <h2>Obligations fiscales</h2>
          <div class="ui-puces">
            <button v-for="s in FILTRES_OBLIG" :key="s.cle" :class="{ actif: filtreOblig === s.cle }" @click="filtreOblig = s.cle">
              {{ s.libelle }}<span class="nb">{{ compteOblig(s.cle) }}</span>
            </button>
          </div>
        </div>
        <div v-if="!obligationsFiltrees.length" class="ui-vide"><i class="bi bi-check2-circle"></i>Aucune obligation pour ce filtre.</div>
        <div v-else class="ui-table-zone">
          <table class="ui-table">
            <thead><tr><th>Impôt</th><th>Période</th><th>Date limite</th><th class="num">Principal</th>
              <th class="num">Pénalités</th><th class="num">Payé</th><th class="num">Reste dû</th><th>Situation</th></tr></thead>
            <tbody>
              <tr v-for="(e, i) in obligationsFiltrees" :key="i">
                <td><span class="ui-impot" :style="{ '--c': couleurImpot(e.impot) }">{{ e.impot }}</span></td>
                <td>{{ libellePeriode(e) }}</td>
                <td>{{ date(e.dateLimite) }}<span v-if="e.joursRetard && e.statut !== 'PAYEE'" class="secondaire">{{ e.joursRetard }} j de retard</span></td>
                <td class="num">{{ e.statut === 'NON_DECLAREE' ? '—' : montant(e.montantInitial) }}</td>
                <td class="num">{{ Number(e.penalites) ? montant(e.penalites) : '—' }}</td>
                <td class="num">{{ Number(e.montantPaye) ? montant(e.montantPaye) : '—' }}</td>
                <td class="num"><strong :class="{ rouge: Number(e.resteAPayer) > 0 }">{{ e.statut === 'NON_DECLAREE' ? 'à déclarer' : montant(e.resteAPayer) }}</strong></td>
                <td><span :class="['ui-badge', situation(e.statut).ton]">{{ situation(e.statut).libelle }}</span></td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <!-- Paiements -->
      <section v-if="onglet === 'paiements'" class="ui-carte">
        <div class="ui-carte-tete"><h2>Paiements</h2><small>Guichet, chèque et banque</small></div>
        <div v-if="!paiementsFiltres.length" class="ui-vide"><i class="bi bi-wallet2"></i>Aucun paiement pour ces filtres.</div>
        <div v-else class="ui-table-zone">
          <table class="ui-table">
            <thead><tr><th>Date</th><th>Référence</th><th>Impôt</th><th>Mode</th><th class="num">Montant</th><th>Statut</th><th>Agent</th></tr></thead>
            <tbody>
              <tr v-for="(p, i) in paiementsFiltres" :key="i">
                <td>{{ date(p.date) }}</td>
                <td><span class="ui-mono">{{ p.reference }}</span><span class="secondaire">BV {{ p.referenceBv }}</span></td>
                <td><span class="ui-impot" :style="{ '--c': couleurImpot(p.impot) }">{{ p.impot }}</span> {{ libellePeriode(p) }}</td>
                <td>{{ p.mode }}</td>
                <td class="num"><strong>{{ montant(p.montant) }} Ar</strong></td>
                <td><span :class="['ui-badge', STATUTS_PAIEMENT[p.statut]?.ton]">{{ STATUTS_PAIEMENT[p.statut]?.libelle || p.statut }}</span></td>
                <td class="ui-mono">{{ p.agent || '—' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <!-- Relances -->
      <section v-if="onglet === 'relances'" class="ui-carte">
        <div class="ui-carte-tete"><h2>Relances reçues</h2><small>Envoyées automatiquement par le système</small></div>
        <div v-if="!relancesFiltrees.length" class="ui-vide"><i class="bi bi-send"></i>Aucune relance pour ces filtres.</div>
        <div v-else class="ui-table-zone">
          <table class="ui-table">
            <thead><tr><th>Date</th><th>Niveau</th><th>Objet</th><th class="num">Montant relancé</th><th>Email</th><th>Lecture</th></tr></thead>
            <tbody>
              <tr v-for="n in relancesFiltrees" :key="n.id">
                <td class="text-nowrap">{{ dateHeure(n.dateEnvoi) }}</td>
                <td><span :class="['ui-badge', niveauRelance(n.niveau).ton]">{{ niveauRelance(n.niveau).libelle }}</span>
                  <span v-if="n.referenceMiseEnDemeure" class="secondaire ui-mono">{{ n.referenceMiseEnDemeure }}</span></td>
                <td>{{ n.titre }}</td>
                <td class="num">{{ Number(n.montantTotal) ? montant(n.montantTotal) + ' Ar' : '—' }}</td>
                <td><span v-if="email(n)" :class="['ui-badge', email(n).statut === 'ENVOYE' ? 'ok' : email(n).statut === 'ECHEC' ? 'danger' : '']">{{ email(n).statut === 'ENVOYE' ? 'Envoyé' : email(n).statut === 'ECHEC' ? 'Échec' : 'En attente' }}</span><span v-else>—</span></td>
                <td><span :class="['ui-badge', n.estLue ? 'ok' : '']">{{ n.estLue ? 'Lue' : 'Non lue' }}</span></td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

    </template>
  </DgiLayout>
</template>

<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import DgiLayout from '@/layouts/DgiLayout.vue'
import api from '@/services/api'
import { NIVEAUX_RELANCE, couleurImpot, date, dateHeure, libellePeriode, montant, niveauRelance, situation } from '@/utils/format'

const route = useRoute()
const fiche = ref(null)
const chargement = ref(false)
const erreur = ref('')
const onglet = ref('obligations')

watch(() => route.params.nif, charger, { immediate: true })

async function charger() {
  if (!route.params.nif) return
  chargement.value = true
  erreur.value = ''
  try {
    const { data } = await api.get(`/dgi/contribuables/${encodeURIComponent(route.params.nif)}/fiche`)
    fiche.value = data
  } catch (e) {
    erreur.value = e.response?.data?.message || 'Impossible de charger la fiche de ce contribuable.'
  } finally {
    chargement.value = false
  }
}

const id = computed(() => fiche.value?.identite || {})
const initiales = computed(() => (id.value.raisonSociale || '?').split(/\s+/).slice(0, 2).map((m) => m[0]).join('').toUpperCase())
const paiementsValides = computed(() => (fiche.value?.paiements || []).filter((p) => p.statut === 'VALIDE').length)

// ---------- Filtres communs : impôt et année ----------
const DEFAUT = { impot: '', annee: '', statutPaiement: '', niveau: '' }
const filtres = reactive({ ...DEFAUT })
const filtresActifs = computed(() => Object.keys(DEFAUT).some((k) => filtres[k] !== DEFAUT[k]))
const reinitialiser = () => Object.assign(filtres, DEFAUT)

const anneeObligation = (e) => e.annee ?? (e.dateLimite ? Number(e.dateLimite.slice(0, 4)) : null)
const impotsDisponibles = computed(() => [...new Set([
  ...(fiche.value?.obligations || []).map((e) => e.impot),
  ...(fiche.value?.paiements || []).map((p) => p.impot),
].filter(Boolean))].sort())
const anneesDisponibles = computed(() => [...new Set([
  ...(fiche.value?.obligations || []).map(anneeObligation),
  ...(fiche.value?.paiements || []).map((p) => p.date && Number(p.date.slice(0, 4))),
  ...(fiche.value?.relances || []).map((n) => Number(n.dateEnvoi.slice(0, 4))),
].filter(Boolean))].sort((a, b) => b - a))

const filtreObligCommun = (e) => (!filtres.impot || e.impot === filtres.impot)
  && (!filtres.annee || anneeObligation(e) === Number(filtres.annee))
const paiementsFiltres = computed(() => (fiche.value?.paiements || []).filter((p) =>
  (!filtres.impot || p.impot === filtres.impot)
  && (!filtres.annee || (p.date && Number(p.date.slice(0, 4)) === Number(filtres.annee)))
  && (!filtres.statutPaiement || p.statut === filtres.statutPaiement)))
const relancesFiltrees = computed(() => (fiche.value?.relances || []).filter((n) =>
  (!filtres.impot || n.lignes.some((l) => l.impot === filtres.impot))
  && (!filtres.annee || Number(n.dateEnvoi.slice(0, 4)) === Number(filtres.annee))
  && (!filtres.niveau || n.niveau === filtres.niveau)))

const ONGLETS = computed(() => [
  { cle: 'obligations', libelle: 'Obligations', icone: 'bi-list-check', nb: (fiche.value?.obligations || []).filter(filtreObligCommun).length },
  { cle: 'paiements', libelle: 'Paiements', icone: 'bi-wallet2', nb: paiementsFiltres.value.length },
  { cle: 'relances', libelle: 'Relances', icone: 'bi-send', nb: relancesFiltrees.value.length },
])

const FILTRES_OBLIG = [
  { cle: 'A_REGLER', libelle: 'À régler' },
  { cle: 'NON_DECLAREE', libelle: 'Non déclarées' },
  { cle: 'PAYEE', libelle: 'Réglées' },
  { cle: '', libelle: 'Toutes' },
]
const filtreOblig = ref('A_REGLER')
function correspondOblig(e, cle) {
  if (!cle) return true
  if (cle === 'A_REGLER') return !['PAYEE', 'NON_DECLAREE'].includes(e.statut)
  return e.statut === cle
}
const obligationsFiltrees = computed(() => (fiche.value?.obligations || [])
  .filter((e) => filtreObligCommun(e) && correspondOblig(e, filtreOblig.value))
  .slice().sort((a, b) => (b.dateLimite || '').localeCompare(a.dateLimite || '')))
const compteOblig = (cle) => (fiche.value?.obligations || []).filter((e) => filtreObligCommun(e) && correspondOblig(e, cle)).length

const STATUTS_PAIEMENT = {
  VALIDE: { libelle: 'Validé', ton: 'ok' },
  EN_ATTENTE: { libelle: 'En attente', ton: 'alerte' },
  REJETE: { libelle: 'Rejeté', ton: 'danger' },
}
const email = (n) => n.envois?.find((e) => e.canal === 'EMAIL')
</script>

<style scoped>
.retour { display: inline-flex; align-items: center; gap: .4rem; margin-bottom: 1rem; color: var(--ui-gris); font-size: .86rem;
  font-weight: 600; text-decoration: none; }
.retour:hover { color: var(--ui-nuit); }

.identite { display: flex; justify-content: space-between; align-items: center; gap: 1rem; flex-wrap: wrap; margin-bottom: 1.25rem;
  padding: 1.3rem 1.5rem; background: #fff; border: 1px solid var(--ui-trait); border-radius: 14px; position: relative; overflow: hidden; }
.identite::before { content: ''; position: absolute; left: 0; top: 0; bottom: 0; width: 4px; background: var(--ui-or); }
.identite-gauche { display: flex; align-items: center; gap: 1rem; min-width: 0; }
.monogramme { width: 56px; height: 56px; flex-shrink: 0; display: grid; place-items: center; border-radius: 14px;
  background: linear-gradient(140deg, var(--ui-nuit), var(--ui-nuit-2)); color: var(--ui-or); font-weight: 800; font-size: 1.15rem; }
.identite h1 { margin: 0; font-family: 'Source Serif 4', Georgia, serif; font-size: 1.55rem; font-weight: 700; color: var(--ui-nuit); }
.identite-meta { display: flex; flex-wrap: wrap; gap: .3rem 1.2rem; margin-top: .35rem; font-size: .84rem; color: var(--ui-gris); }
.identite-meta .bi { margin-right: .25rem; }
.identite-droite { display: flex; gap: .5rem; flex-wrap: wrap; }
.ui-badge.grand { padding: .35rem .85rem; font-size: .8rem; }
.rouge { color: var(--ui-danger) !important; }
.ui-onglets .bi { font-size: .95rem; }
</style>
