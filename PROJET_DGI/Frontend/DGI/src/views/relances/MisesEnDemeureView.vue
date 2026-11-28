<template>
  <DgiLayout v-slot="{ role }">
    <div class="d-flex justify-content-between align-items-start flex-wrap gap-3 mb-4">
      <div>
        <h3 class="fw-bold mb-0">⚖️ Mises en demeure</h3>
        <p class="text-muted mb-0 small">
          La mise en demeure est le dernier envoi automatique : elle n'est faite qu'une fois par obligation.
          Passé le délai de régularisation, le système ne relance plus : le dossier est à poursuivre par le chef de centre.
        </p>
      </div>
      <button class="btn btn-outline-primary fw-semibold" :disabled="chargement" @click="charger">
        <span v-if="chargement" class="spinner-border spinner-border-sm me-1"></span>
        <i v-else class="bi bi-arrow-clockwise me-1"></i>Actualiser
      </button>
    </div>

    <div v-if="erreur" class="alert alert-warning">{{ erreur }}</div>

    <!-- ===== Indicateurs ===== -->
    <div class="row g-3 mb-4">
      <div class="col-sm-6 col-xl-3">
        <button :class="['kpi', 'kpi-danger', { actif: filtres.statut === 'A_POURSUIVRE' }]" @click="filtres.statut = 'A_POURSUIVRE'">
          <span class="kpi-icone"><i class="bi bi-hammer"></i></span>
          <span><small>À poursuivre</small><strong>{{ compte('A_POURSUIVRE') }}</strong><em>délai expiré, non régularisé</em></span>
        </button>
      </div>
      <div class="col-sm-6 col-xl-3">
        <button :class="['kpi', 'kpi-alerte', { actif: filtres.statut === 'EN_DELAI' }]" @click="filtres.statut = 'EN_DELAI'">
          <span class="kpi-icone"><i class="bi bi-hourglass-split"></i></span>
          <span><small>En délai</small><strong>{{ compte('EN_DELAI') }}</strong><em>le contribuable peut encore régulariser</em></span>
        </button>
      </div>
      <div class="col-sm-6 col-xl-3">
        <button :class="['kpi', 'kpi-ok', { actif: filtres.statut === 'REGULARISEE' }]" @click="filtres.statut = 'REGULARISEE'">
          <span class="kpi-icone"><i class="bi bi-check2-circle"></i></span>
          <span><small>Régularisées</small><strong>{{ compte('REGULARISEE') }}</strong><em>tout a été déclaré et payé</em></span>
        </button>
      </div>
      <div class="col-sm-6 col-xl-3">
        <div class="kpi kpi-neutre">
          <span class="kpi-icone"><i class="bi bi-cash-stack"></i></span>
          <span><small>Reste à recouvrer</small><strong>{{ formatMontant(resteARecouvrer) }} <span class="unite">Ar</span></strong><em>dossiers à poursuivre et en délai</em></span>
        </div>
      </div>
    </div>

    <!-- ===== Filtres ===== -->
    <div class="card border-0 shadow-sm mb-3">
      <div class="card-body d-flex flex-wrap gap-3 align-items-end">
        <div class="flex-grow-1" style="min-width: 240px">
          <label class="form-label small fw-semibold text-muted mb-1">Recherche</label>
          <div class="input-group">
            <span class="input-group-text bg-white"><i class="bi bi-search"></i></span>
            <input v-model="filtres.recherche" type="search" class="form-control" placeholder="NIF, raison sociale, référence MED…" />
          </div>
        </div>
        <div>
          <label class="form-label small fw-semibold text-muted mb-1">Impôt</label>
          <select v-model="filtres.impot" class="form-select">
            <option value="">Tous</option>
            <option v-for="c in impotsDisponibles" :key="c" :value="c">{{ c }}</option>
          </select>
        </div>
        <div>
          <label class="form-label small fw-semibold text-muted mb-1">Statut</label>
          <div class="btn-group">
            <button v-for="s in SEGMENTS" :key="s.cle" type="button"
                    :class="['btn', filtres.statut === s.cle ? 'btn-dark' : 'btn-outline-secondary']"
                    @click="filtres.statut = s.cle">
              {{ s.libelle }} <span class="badge bg-light text-dark ms-1">{{ compte(s.cle) }}</span>
            </button>
          </div>
        </div>
      </div>
    </div>

    <!-- ===== Liste ===== -->
    <div v-if="chargement && !dossiers.length" class="text-center text-muted p-5">
      <span class="spinner-border spinner-border-sm me-2"></span>Chargement…
    </div>
    <div v-else-if="!filtres_resultat.length" class="card border-0 shadow-sm">
      <div class="card-body text-center text-muted p-5">
        <i class="bi bi-inbox fs-2 d-block mb-2"></i>
        {{ dossiers.length ? 'Aucune mise en demeure ne correspond à ces filtres.' : 'Aucune mise en demeure envoyée pour le moment.' }}
      </div>
    </div>

    <div v-for="d in filtres_resultat" :key="d.idNotification" :class="['dossier', 'statut-' + d.statut]">
      <div class="dossier-tete" role="button" @click="basculer(d)">
        <div class="dossier-id">
          <span :class="['badge', STATUTS[d.statut].badge]"><i :class="['bi', STATUTS[d.statut].icone, 'me-1']"></i>{{ STATUTS[d.statut].libelle }}</span>
          <div class="fw-bold mt-1">{{ d.raisonSociale }}</div>
          <small class="text-muted">NIF {{ d.nif }} · <code>{{ d.reference }}</code></small>
        </div>
        <div class="dossier-col">
          <small>Mise en demeure</small>
          <strong>{{ formatDate(d.dateMiseEnDemeure) }}</strong>
        </div>
        <div class="dossier-col">
          <small>Régulariser avant le</small>
          <strong>{{ formatDate(d.dateLimiteRegularisation) }}</strong>
          <span v-if="d.statut === 'EN_DELAI'" class="text-warning-emphasis small fw-semibold">encore {{ d.joursRestants }} j</span>
          <span v-else-if="d.statut === 'A_POURSUIVRE'" class="text-danger small fw-semibold">dépassé de {{ -d.joursRestants }} j</span>
        </div>
        <div class="dossier-col">
          <small>Obligations</small>
          <strong>{{ d.nbObligations - d.nbRegularisees }} / {{ d.nbObligations }}</strong>
          <span class="small text-muted">non régularisée(s)</span>
        </div>
        <div class="dossier-col text-end">
          <small>Reste dû aujourd'hui</small>
          <strong :class="d.statut === 'REGULARISEE' ? 'text-success' : 'text-danger'">{{ formatMontant(d.resteActuel) }} Ar</strong>
          <span class="small text-muted">{{ formatMontant(d.montantMisEnDemeure) }} Ar à la mise en demeure</span>
        </div>
        <i :class="['bi', ouverts.has(d.idNotification) ? 'bi-chevron-up' : 'bi-chevron-down', 'text-muted']"></i>
      </div>

      <div v-if="ouverts.has(d.idNotification)" class="dossier-detail">
        <div class="table-responsive">
          <table class="table table-sm align-middle mb-3">
            <thead class="table-light small text-uppercase text-muted">
              <tr>
                <th>Impôt</th><th>Période</th><th>Date limite</th>
                <th class="text-end">Montant mis en demeure</th><th class="text-end">Reste dû aujourd'hui</th><th>Situation actuelle</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(l, i) in d.lignes" :key="i">
                <td><span class="badge bg-light text-dark border">{{ l.impot }}</span> <small class="text-muted">{{ l.impotLibelle }}</small></td>
                <td>{{ libellePeriode(l) }}</td>
                <td>{{ formatDate(l.dateLimite) }}</td>
                <td class="text-end">{{ l.nature === 'DECLARATION' ? '—' : formatMontant(l.montantMisEnDemeure) + ' Ar' }}</td>
                <td class="text-end fw-bold">{{ l.resteActuel === null ? '—' : formatMontant(l.resteActuel) + ' Ar' }}</td>
                <td><span :class="['badge', SITUATIONS[l.situation].badge]">{{ SITUATIONS[l.situation].libelle }}</span></td>
              </tr>
            </tbody>
          </table>
        </div>

        <div class="d-flex flex-wrap gap-2 align-items-center">
          <div class="small text-muted me-auto">
            <i class="bi bi-geo-alt me-1"></i>{{ d.adresse || 'Adresse non renseignée' }}
            <span v-if="d.telephone" class="ms-2"><i class="bi bi-telephone me-1"></i>{{ d.telephone }}</span>
            <span v-if="d.email" class="ms-2"><i class="bi bi-envelope me-1"></i>{{ d.email }}</span>
          </div>
          <button class="btn btn-outline-dark btn-sm fw-semibold" :disabled="pdfEnCours === d.idNotification" @click="imprimer(d)">
            <span v-if="pdfEnCours === d.idNotification" class="spinner-border spinner-border-sm me-1"></span>
            <i v-else class="bi bi-printer me-1"></i>Lettre à signer (PDF)
          </button>
          <router-link :to="`/dgi/contribuables/${d.nif}`" class="btn btn-outline-primary btn-sm fw-semibold">
            <i class="bi bi-person-lines-fill me-1"></i>Fiche contribuable
          </router-link>
          <router-link v-if="d.statut === 'A_POURSUIVRE' && role === 'CHEF_CENTRE'" to="/dgi/atd" class="btn btn-danger btn-sm fw-semibold">
            <i class="bi bi-shield-lock me-1"></i>Décider d'une mesure (ATD)
          </router-link>
          <span v-else-if="d.statut === 'A_POURSUIVRE'" class="small text-danger fw-semibold">
            <i class="bi bi-person-badge me-1"></i>Décision réservée au chef de centre
          </span>
        </div>
        <p class="small text-muted mt-2 mb-0">
          La lettre est à imprimer, à faire signer par le chef de centre puis à remettre au contribuable
          (en main propre ou par lettre recommandée) : l'email seul ne suffit pas comme preuve.
        </p>
      </div>
    </div>

    <MiseEnDemeureOfficielle v-if="lettre" ref="composantLettre" :med="lettre" />
  </DgiLayout>
</template>

<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import DgiLayout from '@/layouts/DgiLayout.vue'
import MiseEnDemeureOfficielle from '@/components/MiseEnDemeureOfficielle.vue'
import api from '@/services/api'

const dossiers = ref([])
const chargement = ref(false)
const erreur = ref('')

onMounted(charger)

async function charger() {
  chargement.value = true
  erreur.value = ''
  try {
    const { data } = await api.get('/dgi/relances/mises-en-demeure')
    dossiers.value = data
  } catch {
    erreur.value = 'Impossible de charger les mises en demeure. Vérifiez que le serveur est démarré.'
  } finally {
    chargement.value = false
  }
}

const STATUTS = {
  A_POURSUIVRE: { libelle: 'À poursuivre', badge: 'bg-danger', icone: 'bi-hammer' },
  EN_DELAI: { libelle: 'En délai', badge: 'bg-warning text-dark', icone: 'bi-hourglass-split' },
  REGULARISEE: { libelle: 'Régularisée', badge: 'bg-success', icone: 'bi-check2-circle' },
}
const SITUATIONS = {
  NON_DECLAREE: { libelle: 'Toujours non déclarée', badge: 'bg-danger-subtle text-danger-emphasis' },
  IMPAYEE: { libelle: 'Toujours impayée', badge: 'bg-danger-subtle text-danger-emphasis' },
  CHEQUE_EN_ATTENTE: { libelle: "Chèque en cours d'encaissement", badge: 'bg-info-subtle text-info-emphasis' },
  DECLAREE: { libelle: 'Déclarée depuis', badge: 'bg-success-subtle text-success-emphasis' },
  PAYEE: { libelle: 'Payée', badge: 'bg-success-subtle text-success-emphasis' },
}
const SEGMENTS = [
  { cle: 'TOUS', libelle: 'Toutes' },
  { cle: 'A_POURSUIVRE', libelle: 'À poursuivre' },
  { cle: 'EN_DELAI', libelle: 'En délai' },
  { cle: 'REGULARISEE', libelle: 'Régularisées' },
]

// ---------- Filtres ----------
const filtres = reactive({ recherche: '', impot: '', statut: 'TOUS' })
const impotsDisponibles = computed(() => [...new Set(dossiers.value.flatMap((d) => d.lignes.map((l) => l.impot)))].sort())

function correspond(d, avecStatut = true) {
  const t = filtres.recherche.trim().toLowerCase()
  return (!t || `${d.nif} ${d.raisonSociale} ${d.reference}`.toLowerCase().includes(t))
    && (!filtres.impot || d.lignes.some((l) => l.impot === filtres.impot))
    && (!avecStatut || filtres.statut === 'TOUS' || d.statut === filtres.statut)
}
// Les plus urgents d'abord : à poursuivre, puis en délai (échéance la plus proche), puis régularisées
const ORDRE = { A_POURSUIVRE: 0, EN_DELAI: 1, REGULARISEE: 2 }
const filtres_resultat = computed(() =>
  dossiers.value.filter((d) => correspond(d))
    .sort((a, b) => ORDRE[a.statut] - ORDRE[b.statut] || a.joursRestants - b.joursRestants)
)
const compte = (statut) => dossiers.value.filter((d) => correspond(d, false) && (statut === 'TOUS' || d.statut === statut)).length
const resteARecouvrer = computed(() =>
  dossiers.value.filter((d) => d.statut !== 'REGULARISEE').reduce((t, d) => t + Number(d.resteActuel || 0), 0)
)

const ouverts = reactive(new Set())
const basculer = (d) => (ouverts.has(d.idNotification) ? ouverts.delete(d.idNotification) : ouverts.add(d.idNotification))

// ---------- Lettre PDF ----------
const lettre = ref(null)
const composantLettre = ref(null)
const pdfEnCours = ref(null)

async function imprimer(d) {
  pdfEnCours.value = d.idNotification
  try {
    lettre.value = {
      reference: d.reference,
      dateMiseEnDemeure: d.dateMiseEnDemeure,
      dateLimiteRegularisation: d.dateLimiteRegularisation,
      delaiJours: d.delaiRegularisationJours,
      nif: d.nif,
      raisonSociale: d.raisonSociale,
      adresse: d.adresse,
      telephone: d.telephone,
      centreFiscal: d.centreFiscal,
      adresseCentre: d.adresseCentre,
      lignes: d.lignes.map((l) => ({ ...l, montant: l.montantMisEnDemeure })),
    }
    await nextTick()
    await composantLettre.value.telecharger()
  } catch {
    erreur.value = 'La génération de la lettre a échoué.'
  } finally {
    pdfEnCours.value = null
  }
}

// ---------- Formats ----------
const MOIS = ['Janvier', 'Février', 'Mars', 'Avril', 'Mai', 'Juin', 'Juillet', 'Août', 'Septembre', 'Octobre', 'Novembre', 'Décembre']
function libellePeriode(l) {
  const p = l.periode || ''
  let m
  if ((m = p.match(/^M(\d{1,2})$/))) return `${MOIS[Number(m[1]) - 1]} ${l.annee ?? ''}`
  if ((m = p.match(/^T([1-4])$/))) return `${m[1]}${m[1] === '1' ? 'er' : 'e'} trimestre ${l.annee ?? ''}`
  if ((m = p.match(/^A(\d{4})$/))) return `Exercice ${m[1]}`
  return `${p} ${l.annee ?? ''}`
}
const formatMontant = (v) => Number(v || 0).toLocaleString('fr-FR', { maximumFractionDigits: 0 })
const formatDate = (iso) => (iso ? new Date(iso).toLocaleDateString('fr-FR') : '—')
</script>

<style scoped>
.kpi { width: 100%; height: 100%; display: flex; gap: .9rem; align-items: flex-start; text-align: left; padding: 1rem 1.1rem;
  background: #fff; border: 1px solid #e6eaf0; border-radius: 14px; box-shadow: 0 1px 2px rgba(16, 24, 40, .05); }
button.kpi:hover { border-color: var(--k); }
.kpi.actif { border-color: var(--k); box-shadow: 0 0 0 3px var(--k-fond); }
.kpi small { display: block; font-size: .75rem; font-weight: 700; text-transform: uppercase; color: #64748b; }
.kpi strong { display: block; font-size: 1.6rem; font-weight: 800; line-height: 1.2; }
.kpi .unite { font-size: .9rem; color: #64748b; }
.kpi em { font-style: normal; font-size: .75rem; color: #64748b; }
.kpi-icone { width: 40px; height: 40px; flex-shrink: 0; display: grid; place-items: center; border-radius: 10px;
  background: var(--k-fond); color: var(--k); font-size: 1.1rem; }
.kpi-danger { --k: #b42318; --k-fond: #fef3f2; }
.kpi-alerte { --k: #b54708; --k-fond: #fffaeb; }
.kpi-ok { --k: #067647; --k-fond: #ecfdf3; }
.kpi-neutre { --k: #1d4ed8; --k-fond: #eff4ff; }

.dossier { background: #fff; border: 1px solid #e6eaf0; border-left: 4px solid var(--s); border-radius: 12px; margin-bottom: .7rem;
  box-shadow: 0 1px 2px rgba(16, 24, 40, .05); }
.statut-A_POURSUIVRE { --s: #f04438; }
.statut-EN_DELAI { --s: #f79009; }
.statut-REGULARISEE { --s: #12b76a; }
.dossier-tete { display: grid; grid-template-columns: minmax(220px, 2fr) repeat(3, minmax(120px, 1fr)) minmax(170px, 1.3fr) auto;
  gap: 1rem; align-items: center; padding: 1rem 1.2rem; }
.dossier-col { display: flex; flex-direction: column; }
.dossier-col small { font-size: .72rem; font-weight: 700; text-transform: uppercase; color: #64748b; }
.dossier-detail { padding: 0 1.2rem 1.1rem; border-top: 1px dashed #e6eaf0; padding-top: 1rem; }

@media (max-width: 1200px) {
  .dossier-tete { grid-template-columns: 1fr 1fr; }
  .dossier-col.text-end { text-align: left !important; }
}
</style>
