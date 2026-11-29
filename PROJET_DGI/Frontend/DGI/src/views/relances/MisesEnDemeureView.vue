<template>
  <DgiLayout>
    <div class="ui-tete">
      <div>
        <h1>Dossiers à poursuivre</h1>
        <p>Les contribuables mis en demeure et la suite à donner : une fois le délai de régularisation expiré, le système ne relance plus, c'est à vous de décider (ATD).</p>
      </div>
      <div class="ui-tete-actions">
        <button class="ui-btn" :disabled="chargement" @click="charger">
          <i :class="['bi', 'bi-arrow-clockwise', { 'ui-tourne': chargement }]"></i> Actualiser
        </button>
      </div>
    </div>

    <!-- ===== Le circuit, en clair ===== -->
    <section class="circuit">
      <div class="etape">
        <span class="num">1</span>
        <div><strong>Mise en demeure envoyée</strong><small>Après 2 relances sans effet. Une seule fois par obligation.</small></div>
      </div>
      <i class="bi bi-arrow-right fleche"></i>
      <div class="etape">
        <span class="num orange">2</span>
        <div><strong>Délai de régularisation</strong><small>Le contribuable a encore le temps de déclarer et de payer.</small></div>
      </div>
      <i class="bi bi-arrow-right fleche"></i>
      <div class="etape">
        <span class="num rouge">3</span>
        <div><strong>Délai expiré</strong><small>Le système s'arrête : le chef de centre décide de la suite (ATD).</small></div>
      </div>
    </section>

    <div v-if="erreur" class="ui-message erreur">{{ erreur }}</div>

    <!-- ===== Filtres ===== -->
    <section class="ui-filtres">
      <div class="ui-champ">
        <span>État</span>
        <div class="ui-puces">
          <button v-for="s in SEGMENTS" :key="s.cle" :class="{ actif: filtres.statut === s.cle }" @click="filtres.statut = s.cle">
            {{ s.libelle }}<span class="nb">{{ compte(s.cle) }}</span>
          </button>
        </div>
      </div>
      <label class="ui-champ ui-champ-large">
        <span>Recherche</span>
        <div class="ui-recherche">
          <i class="bi bi-search"></i>
          <input v-model="filtres.recherche" type="search" placeholder="NIF, raison sociale, référence MED…" />
        </div>
      </label>
      <label class="ui-champ">
        <span>Impôt</span>
        <select v-model="filtres.impot">
          <option value="">Tous</option>
          <option v-for="c in impotsDisponibles" :key="c" :value="c">{{ c }}</option>
        </select>
      </label>
    </section>

    <!-- ===== Liste ===== -->
    <section class="ui-carte">
      <div class="ui-carte-tete">
        <h2>{{ SEGMENTS.find((s) => s.cle === filtres.statut)?.titre }}</h2>
        <small v-if="filtresResultat.length">Reste dû : <strong>{{ montant(totalReste) }} Ar</strong></small>
      </div>
      <div v-if="chargement && !dossiers.length" class="ui-vide"><span class="spinner-border spinner-border-sm"></span> Chargement…</div>
      <div v-else-if="!filtresResultat.length" class="ui-vide">
        <i class="bi bi-inbox"></i>{{ dossiers.length ? 'Aucune mise en demeure pour ces filtres.' : 'Aucune mise en demeure envoyée pour le moment.' }}
      </div>
      <div v-else class="ui-table-zone">
        <table class="ui-table">
          <thead>
            <tr><th>Contribuable</th><th>Mise en demeure</th><th>Régulariser avant le</th><th>Obligations</th>
              <th class="num">Reste dû</th><th>État</th><th></th></tr>
          </thead>
          <tbody>
            <template v-for="d in filtresResultat" :key="d.idNotification">
              <tr :class="['cliquable', { ouverte: ouverts.has(d.idNotification) }]" @click="basculer(d)">
                <td>
                  <router-link :to="`/dgi/contribuables/${d.nif}`" class="principal lien" @click.stop>{{ d.raisonSociale }}</router-link>
                  <span class="secondaire ui-mono">NIF {{ d.nif }}</span>
                </td>
                <td><span class="ui-mono">{{ d.reference }}</span><span class="secondaire">envoyée le {{ date(d.dateMiseEnDemeure) }}</span></td>
                <td>
                  {{ date(d.dateLimiteRegularisation) }}
                  <span v-if="d.statut === 'EN_DELAI'" class="secondaire orange">encore {{ d.joursRestants }} jour(s)</span>
                  <span v-else-if="d.statut === 'A_POURSUIVRE'" class="secondaire rouge">dépassé de {{ -d.joursRestants }} jour(s)</span>
                </td>
                <td>{{ d.nbObligations - d.nbRegularisees }} / {{ d.nbObligations }}<span class="secondaire">non régularisée(s)</span></td>
                <td class="num"><strong :class="d.statut === 'REGULARISEE' ? 'vert' : 'rouge'">{{ montant(d.resteActuel) }} Ar</strong></td>
                <td><span :class="['ui-badge', STATUTS[d.statut].ton]"><i :class="['bi', STATUTS[d.statut].icone]"></i> {{ STATUTS[d.statut].libelle }}</span></td>
                <td class="num"><i :class="['bi', ouverts.has(d.idNotification) ? 'bi-chevron-up' : 'bi-chevron-down', 'text-muted']"></i></td>
              </tr>
              <tr v-if="ouverts.has(d.idNotification)" class="ui-detail">
                <td colspan="7">
                  <div class="ui-carte mb-3">
                    <table class="ui-table">
                      <thead><tr><th>Impôt</th><th>Période</th><th>Date limite</th><th class="num">Montant mis en demeure</th>
                        <th class="num">Reste dû aujourd'hui</th><th>Situation actuelle</th></tr></thead>
                      <tbody>
                        <tr v-for="(l, i) in d.lignes" :key="i">
                          <td><span class="ui-impot" :style="{ '--c': couleurImpot(l.impot) }">{{ l.impot }}</span></td>
                          <td>{{ libellePeriode(l) }}</td>
                          <td>{{ date(l.dateLimite) }}</td>
                          <td class="num">{{ l.nature === 'DECLARATION' ? '—' : montant(l.montantMisEnDemeure) + ' Ar' }}</td>
                          <td class="num"><strong>{{ l.resteActuel === null ? 'à déclarer' : montant(l.resteActuel) + ' Ar' }}</strong></td>
                          <td><span :class="['ui-badge', SITUATIONS[l.situation].ton]">{{ SITUATIONS[l.situation].libelle }}</span></td>
                        </tr>
                      </tbody>
                    </table>
                  </div>
                  <div class="detail-actions">
                    <span class="coordonnees">
                      <i class="bi bi-geo-alt"></i> {{ d.adresse || 'Adresse non renseignée' }}
                      <template v-if="d.telephone"> · <i class="bi bi-telephone"></i> {{ d.telephone }}</template>
                    </span>
                    <button class="ui-btn ui-btn-sm" :disabled="pdfEnCours === d.idNotification" @click="imprimer(d)">
                      <span v-if="pdfEnCours === d.idNotification" class="spinner-border spinner-border-sm"></span>
                      <i v-else class="bi bi-printer"></i> Lettre à signer (PDF)
                    </button>
                    <router-link v-if="d.statut === 'A_POURSUIVRE'" to="/dgi/atd" class="ui-btn ui-btn-sm ui-btn-danger">
                      <i class="bi bi-shield-lock"></i> Décider d'une mesure (ATD)
                    </router-link>
                  </div>
                  <p class="note">La lettre est imprimée, signée par le chef de centre puis remise au contribuable (en main propre ou par recommandé) : l'email seul ne suffit pas comme preuve.</p>
                </td>
              </tr>
            </template>
          </tbody>
        </table>
      </div>
    </section>

    <MiseEnDemeureOfficielle v-if="lettre" ref="composantLettre" :med="lettre" />
  </DgiLayout>
</template>

<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import DgiLayout from '@/layouts/DgiLayout.vue'
import MiseEnDemeureOfficielle from '@/components/MiseEnDemeureOfficielle.vue'
import api from '@/services/api'
import { couleurImpot, date, libellePeriode, montant } from '@/utils/format'

const dossiers = ref([])
const chargement = ref(false)
const erreur = ref('')

onMounted(charger)

async function charger() {
  chargement.value = true
  erreur.value = ''
  try {
    const { data } = await api.get('/dgi/relances/mises-en-demeure', { timeout: 60000 })
    dossiers.value = data
  } catch {
    erreur.value = 'Impossible de charger les mises en demeure. Vérifiez que le serveur est démarré.'
  } finally {
    chargement.value = false
  }
}

const STATUTS = {
  A_POURSUIVRE: { libelle: 'À poursuivre', ton: 'danger', icone: 'bi-hammer' },
  EN_DELAI: { libelle: 'En délai', ton: 'alerte', icone: 'bi-hourglass-split' },
  REGULARISEE: { libelle: 'Régularisée', ton: 'ok', icone: 'bi-check2-circle' },
}
const SITUATIONS = {
  NON_DECLAREE: { libelle: 'Toujours non déclarée', ton: 'danger' },
  IMPAYEE: { libelle: 'Toujours impayée', ton: 'danger' },
  CHEQUE_EN_ATTENTE: { libelle: "Chèque en cours d'encaissement", ton: 'info' },
  DECLAREE: { libelle: 'Déclarée depuis', ton: 'ok' },
  PAYEE: { libelle: 'Payée', ton: 'ok' },
}
const SEGMENTS = [
  { cle: 'A_POURSUIVRE', libelle: 'À poursuivre', titre: 'Délai expiré : dossiers à poursuivre' },
  { cle: 'EN_DELAI', libelle: 'En délai', titre: 'En délai : le contribuable peut encore régulariser' },
  { cle: 'REGULARISEE', libelle: 'Régularisées', titre: 'Régularisées : tout a été déclaré et payé' },
  { cle: '', libelle: 'Toutes', titre: 'Toutes les mises en demeure' },
]

const filtres = reactive({ statut: 'A_POURSUIVRE', recherche: '', impot: '' })
const impotsDisponibles = computed(() => [...new Set(dossiers.value.flatMap((d) => d.lignes.map((l) => l.impot)))].sort())

function correspond(d, avecStatut = true) {
  const q = filtres.recherche.trim().toLowerCase()
  return (!q || `${d.nif} ${d.raisonSociale} ${d.reference}`.toLowerCase().includes(q))
    && (!filtres.impot || d.lignes.some((l) => l.impot === filtres.impot))
    && (!avecStatut || !filtres.statut || d.statut === filtres.statut)
}
// Les plus urgents d'abord : à poursuivre, puis en délai (échéance la plus proche), puis régularisées
const ORDRE = { A_POURSUIVRE: 0, EN_DELAI: 1, REGULARISEE: 2 }
const filtresResultat = computed(() => dossiers.value.filter((d) => correspond(d))
  .sort((a, b) => ORDRE[a.statut] - ORDRE[b.statut] || a.joursRestants - b.joursRestants))
const compte = (statut) => dossiers.value.filter((d) => correspond(d, false) && (!statut || d.statut === statut)).length
const totalReste = computed(() => filtresResultat.value.filter((d) => d.statut !== 'REGULARISEE')
  .reduce((t, d) => t + Number(d.resteActuel || 0), 0))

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
</script>

<style scoped>
.circuit { display: flex; align-items: stretch; gap: .75rem; margin-bottom: 1.25rem; padding: 1rem 1.25rem;
  background: #fff; border: 1px solid var(--ui-trait); border-radius: 14px; }
.etape { flex: 1; display: flex; gap: .75rem; align-items: flex-start; min-width: 0; }
.etape strong { display: block; font-size: .88rem; color: var(--ui-nuit); }
.etape small { display: block; font-size: .78rem; color: var(--ui-gris); line-height: 1.4; }
.num { width: 28px; height: 28px; flex-shrink: 0; display: grid; place-items: center; border-radius: 50%;
  background: var(--ui-nuit); color: var(--ui-or); font-weight: 800; font-size: .85rem; }
.num.orange { background: var(--ui-alerte-fond); color: var(--ui-alerte); }
.num.rouge { background: var(--ui-danger-fond); color: var(--ui-danger); }
.fleche { align-self: center; color: #a3b0c2; }
.lien { text-decoration: none; }
.lien:hover { text-decoration: underline; }
.rouge { color: var(--ui-danger) !important; }
.orange { color: var(--ui-alerte) !important; }
.vert { color: var(--ui-ok) !important; }
.detail-actions { display: flex; flex-wrap: wrap; gap: .5rem; align-items: center; }
.coordonnees { margin-right: auto; font-size: .82rem; color: var(--ui-gris); }
.note { margin: .75rem 0 0; font-size: .78rem; color: var(--ui-gris); }
@media (max-width: 991px) {
  .circuit { flex-direction: column; }
  .fleche { transform: rotate(90deg); align-self: flex-start; margin-left: .3rem; }
}
</style>
