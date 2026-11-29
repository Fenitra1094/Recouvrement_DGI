<template>
  <DgiLayout>
    <div class="ui-tete">
      <div>
        <h1>Relances automatiques</h1>
        <p>
          Historique de toutes les relances envoyées par le système, et paramètres de la campagne
          (<code>config/relance.properties</code>). Aucune validation manuelle n'est nécessaire.
        </p>
      </div>
      <div class="ui-tete-actions">
        <button class="ui-btn" :disabled="chargement" @click="charger">
          <i :class="['bi', 'bi-arrow-clockwise', { 'ui-tourne': chargement }]"></i> Actualiser
        </button>
        <button class="ui-btn ui-btn-primaire" :disabled="lancement" @click="lancerMaintenant">
          <span v-if="lancement" class="spinner-border spinner-border-sm"></span>
          <i v-else class="bi bi-send-fill"></i> Lancer la campagne maintenant
        </button>
      </div>
    </div>

    <div v-if="erreur" class="ui-message erreur">{{ erreur }}</div>
    <div v-if="resultat" class="ui-message ok d-flex justify-content-between gap-3">
      <span>
        <strong>Campagne exécutée.</strong>
        <template v-if="resultat.relancesCreees">
          {{ resultat.contribuablesRelances }} contribuable(s) relancé(s) pour {{ resultat.relancesCreees }} obligation(s) ;
          {{ resultat.emailsEnAttente }} email(s) partent dans les secondes qui suivent.
        </template>
        <template v-else>Aucune nouvelle relance : les délais entre relances ne sont pas écoulés, ou les mises en demeure sont déjà envoyées.</template>
      </span>
      <button class="btn-close" @click="resultat = null"></button>
    </div>

    <template v-if="journal">
      <!-- ===== Indicateurs ===== -->
      <div class="ui-kpis">
        <div class="ui-kpi phare">
          <small>Prochaine campagne</small>
          <strong class="petit">{{ config.prochaineExecution ? dateHeure(config.prochaineExecution) : 'désactivée' }}</strong>
          <span>{{ config.planificationLibelle }}</span>
        </div>
        <div class="ui-kpi">
          <small>Contribuables relancés</small>
          <strong>{{ stats.contribuablesRelances }}</strong>
          <span>{{ stats.relances }} obligation(s) relancée(s) au total</span>
        </div>
        <div class="ui-kpi">
          <small>Mises en demeure</small>
          <strong class="rouge">{{ stats.misesEnDemeure }}</strong>
          <span>dernier niveau avant poursuites</span>
        </div>
        <div class="ui-kpi">
          <small>Emails envoyés</small>
          <strong class="vert">{{ stats.emailsEnvoyes }}</strong>
          <span>{{ stats.emailsEchec ? stats.emailsEchec + ' en échec' : 'aucun échec' }} · {{ stats.notificationsLues }}/{{ stats.notifications }} lues</span>
        </div>
      </div>

      <!-- ===== Règles ===== -->
      <section class="regles">
        <div><i class="bi bi-hourglass-split"></i><span>Relance dès <strong>{{ config.joursRetardMinimum }} j</strong> de retard</span></div>
        <div><i class="bi bi-arrow-repeat"></i><span><strong>{{ config.delaiEntreDeuxRelancesJours }} j</strong> entre deux relances</span></div>
        <div><i class="bi bi-exclamation-octagon"></i><span>Mise en demeure après <strong>{{ config.miseEnDemeureApres }}</strong> relances, une seule fois</span></div>
        <div>
          <i class="bi bi-envelope"></i>
          <span v-if="config.emailActif && config.compteEnvoiConfigure">Email actif · <strong>{{ config.compteEnvoi }}</strong></span>
          <span v-else-if="!config.emailActif">Email désactivé</span>
          <span v-else class="rouge">Compte d'envoi non configuré (.env)</span>
        </div>
      </section>

      <!-- ===== Filtres ===== -->
      <section class="ui-filtres">
        <label class="ui-champ ui-champ-large">
          <span>Recherche</span>
          <div class="ui-recherche">
            <i class="bi bi-search"></i>
            <input v-model="filtres.recherche" type="search" placeholder="Contribuable, NIF, référence MED…" />
          </div>
        </label>
        <label class="ui-champ">
          <span>Mois</span>
          <select v-model="filtres.mois">
            <option value="">Tous</option>
            <option v-for="m in moisDisponibles" :key="m.cle" :value="m.cle">{{ m.libelle }}</option>
          </select>
        </label>
        <label class="ui-champ">
          <span>Email</span>
          <select v-model="filtres.email">
            <option value="">Tous</option>
            <option value="ENVOYE">Envoyé</option>
            <option value="EN_ATTENTE">En attente</option>
            <option value="ECHEC">Échec</option>
            <option value="AUCUN">Sans email</option>
          </select>
        </label>
        <label class="ui-champ">
          <span>Lecture</span>
          <select v-model="filtres.lecture">
            <option value="">Toutes</option>
            <option value="LUE">Lues</option>
            <option value="NON_LUE">Non lues</option>
          </select>
        </label>
        <div class="ui-champ">
          <span>Niveau</span>
          <div class="ui-puces">
            <button :class="{ actif: !filtres.niveau }" @click="filtres.niveau = ''">Tous<span class="nb">{{ compteNiveau('') }}</span></button>
            <button v-for="(def, code) in NIVEAUX_RELANCE" :key="code" :class="{ actif: filtres.niveau === code }" @click="filtres.niveau = code">
              {{ def.libelle }}<span class="nb">{{ compteNiveau(code) }}</span>
            </button>
          </div>
        </div>
        <button v-if="filtresActifs" class="ui-lien" @click="reinitialiser"><i class="bi bi-x-lg"></i> Effacer</button>
      </section>

      <!-- ===== Historique ===== -->
      <section class="ui-carte">
        <div class="ui-carte-tete">
          <h2>Historique des relances</h2>
          <small>{{ relancesFiltrees.length }} envoi(s) · cliquez sur une ligne pour le détail</small>
        </div>
        <div v-if="!journal.relances.length" class="ui-vide"><i class="bi bi-inbox"></i>Aucune relance envoyée pour l'instant.</div>
        <div v-else-if="!relancesFiltrees.length" class="ui-vide"><i class="bi bi-funnel"></i>Aucune relance ne correspond aux filtres.</div>
        <div v-else class="ui-table-zone">
          <table class="ui-table">
            <thead>
              <tr><th>Date</th><th>Contribuable</th><th>Niveau</th><th class="num">Montant relancé</th><th>Email</th><th>Lecture</th><th></th></tr>
            </thead>
            <tbody>
              <template v-for="r in relancesFiltrees" :key="r.notification.id">
                <tr :class="['cliquable', { ouverte: ouverts.has(r.notification.id) }]" @click="basculer(r.notification.id)">
                  <td class="text-nowrap">{{ dateHeure(r.notification.dateEnvoi) }}</td>
                  <td>
                    <router-link :to="`/dgi/contribuables/${r.nif}`" class="principal lien" @click.stop>{{ r.raisonSociale }}</router-link>
                    <span class="secondaire ui-mono">NIF {{ r.nif }}</span>
                  </td>
                  <td>
                    <span :class="['ui-badge', niveauRelance(r.notification.niveau).ton]">{{ niveauRelance(r.notification.niveau).libelle }}</span>
                    <span class="secondaire">{{ r.notification.lignes.length }} obligation(s)
                      <template v-if="r.notification.referenceMiseEnDemeure"> · <span class="ui-mono">{{ r.notification.referenceMiseEnDemeure }}</span></template>
                    </span>
                  </td>
                  <td class="num">
                    <strong v-if="nbImpayees(r.notification)" class="rouge">{{ montant(r.notification.montantTotal) }} Ar</strong>
                    <span v-if="nbNonDeclarees(r.notification)" class="secondaire">{{ nbNonDeclarees(r.notification) }} déclaration(s) à déposer</span>
                  </td>
                  <td>
                    <template v-if="email(r)">
                      <span :class="['ui-badge', STATUTS_ENVOI[email(r).statut]?.ton]" :title="email(r).messageErreur || ''">
                        {{ STATUTS_ENVOI[email(r).statut]?.libelle || email(r).statut }}
                      </span>
                      <span class="secondaire tronque">{{ email(r).destinataire }}</span>
                    </template>
                    <span v-else class="text-muted">—</span>
                  </td>
                  <td>
                    <span v-if="r.notification.estLue" class="ui-badge ok"><i class="bi bi-eye"></i> Lue</span>
                    <span v-else class="ui-badge"><i class="bi bi-eye-slash"></i> Non lue</span>
                    <span v-if="r.notification.estLue" class="secondaire">{{ dateHeure(r.notification.dateLecture) }}</span>
                  </td>
                  <td class="num"><i :class="['bi', ouverts.has(r.notification.id) ? 'bi-chevron-up' : 'bi-chevron-down', 'text-muted']"></i></td>
                </tr>
                <tr v-if="ouverts.has(r.notification.id)" class="ui-detail">
                  <td colspan="7">
                    <div class="detail-titre">{{ r.notification.titre }}</div>
                    <p class="detail-message">{{ r.notification.message }}</p>
                    <div v-if="email(r)?.messageErreur" class="ui-message erreur"><i class="bi bi-exclamation-circle"></i> {{ email(r).messageErreur }}</div>
                    <div class="ui-carte">
                      <table class="ui-table">
                        <thead><tr><th>Impôt</th><th>Période</th><th>Date limite</th><th class="num">Retard</th><th class="num">Montant dû</th><th>Niveau</th></tr></thead>
                        <tbody>
                          <tr v-for="l in r.notification.lignes" :key="`${l.nature}-${l.impot}-${l.periode}-${l.annee}`">
                            <td><span class="ui-impot" :style="{ '--c': couleurImpot(l.impot) }">{{ l.impot }}</span></td>
                            <td>{{ libellePeriode(l) }}</td>
                            <td>{{ date(l.dateLimite) }}</td>
                            <td class="num">{{ l.joursRetard }} j</td>
                            <td class="num">
                              <span v-if="l.nature === 'DECLARATION'" class="rouge">Non déclarée</span>
                              <strong v-else>{{ montant(l.montantDu) }} Ar</strong>
                            </td>
                            <td><span :class="['ui-badge', niveauRelance(l.typeRelance).ton]">{{ niveauRelance(l.typeRelance).libelle }}</span></td>
                          </tr>
                        </tbody>
                      </table>
                    </div>
                  </td>
                </tr>
              </template>
            </tbody>
          </table>
        </div>
      </section>
    </template>

    <div v-else-if="chargement" class="ui-vide"><span class="spinner-border spinner-border-sm"></span> Chargement…</div>
  </DgiLayout>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import DgiLayout from '@/layouts/DgiLayout.vue'
import api from '@/services/api'
import { NIVEAUX_RELANCE, couleurImpot, date, dateHeure, libellePeriode, montant, niveauRelance } from '@/utils/format'

const journal = ref(null)
const chargement = ref(false)
const lancement = ref(false)
const erreur = ref('')
const resultat = ref(null)

// Déclarations manquantes (sans montant) et obligations impayées d'une relance
const nbNonDeclarees = (n) => n.lignes.filter((l) => l.nature === 'DECLARATION').length
const nbImpayees = (n) => n.lignes.length - nbNonDeclarees(n)

const config = computed(() => journal.value?.configuration || {})
const stats = computed(() => journal.value?.statistiques || {})

const STATUTS_ENVOI = {
  ENVOYE: { libelle: 'Envoyé', ton: 'ok' },
  DELIVRE: { libelle: 'Délivré', ton: 'ok' },
  EN_ATTENTE: { libelle: 'En attente', ton: '' },
  ECHEC: { libelle: 'Échec', ton: 'danger' },
}
const email = (r) => r.notification.envois.find((e) => e.canal === 'EMAIL')

// ---------- Filtres ----------
const DEFAUT = { recherche: '', niveau: '', email: '', lecture: '', mois: '' }
const filtres = reactive({ ...DEFAUT })
const filtresActifs = computed(() => Object.keys(DEFAUT).some((k) => filtres[k] !== DEFAUT[k]))
const reinitialiser = () => Object.assign(filtres, DEFAUT)

const MOIS = ['janvier', 'février', 'mars', 'avril', 'mai', 'juin', 'juillet', 'août', 'septembre', 'octobre', 'novembre', 'décembre']
const cleMois = (iso) => (iso || '').slice(0, 7)
const moisDisponibles = computed(() =>
  [...new Set((journal.value?.relances || []).map((r) => cleMois(r.notification.dateEnvoi)))].sort().reverse()
    .map((cle) => ({ cle, libelle: `${MOIS[Number(cle.slice(5, 7)) - 1]} ${cle.slice(0, 4)}` })))

function correspond(r, sansNiveau = false) {
  const q = filtres.recherche.trim().toLowerCase()
  const e = email(r)
  return (!q || `${r.raisonSociale} ${r.nif} ${r.notification.referenceMiseEnDemeure || ''}`.toLowerCase().includes(q))
    && (sansNiveau || !filtres.niveau || r.notification.niveau === filtres.niveau)
    && (!filtres.lecture || (filtres.lecture === 'LUE') === r.notification.estLue)
    && (!filtres.mois || cleMois(r.notification.dateEnvoi) === filtres.mois)
    && (!filtres.email || (filtres.email === 'AUCUN' ? !e : e?.statut === filtres.email))
}
const relancesFiltrees = computed(() => (journal.value?.relances || []).filter((r) => correspond(r)))
const compteNiveau = (code) => (journal.value?.relances || []).filter((r) => correspond(r, true) && (!code || r.notification.niveau === code)).length

const ouverts = reactive(new Set())
const basculer = (id) => (ouverts.has(id) ? ouverts.delete(id) : ouverts.add(id))

onMounted(charger)

async function charger() {
  chargement.value = true
  erreur.value = ''
  try {
    const { data } = await api.get('/dgi/relances')
    journal.value = data
  } catch {
    erreur.value = 'Impossible de charger le journal des relances. Vérifiez que le serveur est démarré.'
  } finally {
    chargement.value = false
  }
}

async function lancerMaintenant() {
  if (!confirm('Lancer la campagne de relance maintenant ? Les contribuables concernés recevront une notification et un email.')) return
  lancement.value = true
  erreur.value = ''
  try {
    const { data } = await api.post('/dgi/relances/lancer', null, { timeout: 120000 })
    resultat.value = data
    await charger()
  } catch {
    erreur.value = 'La campagne a échoué. Consultez les logs du serveur (docker logs ssif-backend).'
  } finally {
    lancement.value = false
  }
}
</script>

<style scoped>
.rouge { color: var(--ui-danger) !important; }
.vert { color: var(--ui-ok); }
.ui-kpi strong.petit { font-size: 1.15rem; }
.regles { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: .75rem; margin-bottom: 1.25rem; }
.regles > div { display: flex; align-items: center; gap: .65rem; padding: .75rem 1rem; background: #fff; border: 1px solid var(--ui-trait);
  border-radius: 12px; font-size: .84rem; color: var(--ui-encre); }
.regles .bi { width: 32px; height: 32px; flex-shrink: 0; display: grid; place-items: center; border-radius: 8px;
  background: #f6f1e4; color: #9a7420; }
.lien { text-decoration: none; }
.lien:hover { text-decoration: underline; }
.tronque { max-width: 220px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.detail-titre { font-weight: 700; color: var(--ui-nuit); margin-bottom: .3rem; }
.detail-message { font-size: .86rem; color: #475467; line-height: 1.55; margin-bottom: .9rem; }
@media (max-width: 1199px) { .regles { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 767px) { .regles { grid-template-columns: 1fr; } }
</style>
