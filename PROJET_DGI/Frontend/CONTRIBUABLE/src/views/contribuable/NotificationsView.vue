<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import ContribuableLayout from '@/layouts/ContribuableLayout.vue'
import MiseEnDemeureOfficielle from '@/components/MiseEnDemeureOfficielle.vue'
import api from '@/services/api'
import { useAuthStore } from '@/stores/auth'
import { useNotificationsStore } from '@/stores/notifications'
import { formatDate, formatMontant, impot, libellePeriode, MOIS } from '@/utils/fiscal'

const auth = useAuthStore()
const badge = useNotificationsStore()

const notifications = ref([])
const chargement = ref(false)
const erreur = ref('')

onMounted(charger)

async function charger() {
  if (!auth.contribuableNif) return
  chargement.value = true
  erreur.value = ''
  try {
    const { data } = await api.get(`/contribuable/notifications/${encodeURIComponent(auth.contribuableNif)}`)
    notifications.value = data
  } catch {
    erreur.value = 'Impossible de charger vos relances. Vérifiez que le serveur est démarré.'
  } finally {
    chargement.value = false
  }
}

// ---------- Niveaux ----------
const NIVEAUX = {
  RELANCE_1: { libelle: '1re relance', court: '1re relance', ton: 'info', icone: 'bi-envelope', etape: 1 },
  RELANCE_2: { libelle: '2e relance', court: '2e relance', ton: 'alerte', icone: 'bi-envelope-exclamation', etape: 2 },
  MISE_EN_DEMEURE: { libelle: 'Mise en demeure', court: 'Mise en demeure', ton: 'danger', icone: 'bi-exclamation-octagon', etape: 3 },
}
const AUTRE = { libelle: 'Information', court: 'Information', ton: 'neutre', icone: 'bi-info-circle', etape: 0 }
const niveau = (n) => NIVEAUX[n.niveau] || AUTRE
const cleNiveau = (n) => (NIVEAUX[n.niveau] ? n.niveau : 'AUTRE')

const estRelance = (n) => n.type === 'RELANCE'
const nbNonDeclarees = (n) => n.lignes.filter((l) => l.nature === 'DECLARATION').length
const nbImpayees = (n) => n.lignes.length - nbNonDeclarees(n)
const impotsDe = (n) => [...new Set(n.lignes.map((l) => l.impot))]

// La relance la plus récente fait foi : les précédentes sont remplacées
const relances = computed(() => notifications.value.filter(estRelance))
const derniere = computed(() => relances.value[0] || null)
const estRemplacee = (n) => estRelance(n) && derniere.value && n.id !== derniere.value.id

const nonLues = computed(() => notifications.value.filter((n) => !n.estLue).length)
const nbMisesEnDemeure = computed(() => notifications.value.filter((n) => n.niveau === 'MISE_EN_DEMEURE').length)

// ---------- Situation actuelle ----------
function joursAvant(iso) {
  if (!iso) return null
  const jour = new Date(iso).setHours(0, 0, 0, 0)
  return Math.round((jour - new Date().setHours(0, 0, 0, 0)) / 86400000)
}
const situation = computed(() => {
  const n = derniere.value
  if (!n) return null
  const med = n.niveau === 'MISE_EN_DEMEURE'
  const reste = med ? joursAvant(n.dateLimiteRegularisation) : null
  return { n, med, reste, etape: niveau(n).etape }
})
const ETAPES = [
  { etape: 1, libelle: '1re relance' },
  { etape: 2, libelle: '2e relance' },
  { etape: 3, libelle: 'Mise en demeure' },
  { etape: 4, libelle: 'Mesures de recouvrement forcé' },
]

// ---------- Filtres ----------
const FILTRES_DEFAUT = { recherche: '', niveau: 'TOUS', lecture: 'TOUTES', impot: '', annee: '' }
const filtres = reactive({ ...FILTRES_DEFAUT })

const impotsDisponibles = computed(() => [...new Set(notifications.value.flatMap(impotsDe))].sort())
const anneesDisponibles = computed(() =>
  [...new Set(notifications.value.map((n) => new Date(n.dateEnvoi).getFullYear()))].sort((a, b) => b - a)
)
const niveauxPresents = computed(() => {
  const cles = new Set(notifications.value.map(cleNiveau))
  return [...Object.keys(NIVEAUX), 'AUTRE'].filter((c) => cles.has(c))
})

function correspond(n, sauf = '') {
  const texte = filtres.recherche.trim().toLowerCase()
  const contenu = `${n.titre} ${n.message} ${n.referenceMiseEnDemeure || ''} ${n.lignes.map((l) => `${l.impot} ${libellePeriode(l)}`).join(' ')}`.toLowerCase()
  return (!texte || contenu.includes(texte))
    && (sauf === 'niveau' || filtres.niveau === 'TOUS' || cleNiveau(n) === filtres.niveau)
    && (filtres.lecture === 'TOUTES' || (filtres.lecture === 'NON_LUES' ? !n.estLue : n.estLue))
    && (!filtres.impot || impotsDe(n).includes(filtres.impot))
    && (!filtres.annee || new Date(n.dateEnvoi).getFullYear() === Number(filtres.annee))
}
const filtrees = computed(() => notifications.value.filter((n) => correspond(n)))
const compteNiveau = (cle) =>
  notifications.value.filter((n) => correspond(n, 'niveau') && (cle === 'TOUS' || cleNiveau(n) === cle)).length

const filtresActifs = computed(() => Object.keys(FILTRES_DEFAUT).some((k) => filtres[k] !== FILTRES_DEFAUT[k]))
const reinitialiser = () => Object.assign(filtres, FILTRES_DEFAUT)

// Regroupement par mois (l'API trie déjà du plus récent au plus ancien)
const groupes = computed(() => {
  const res = []
  for (const n of filtrees.value) {
    const d = new Date(n.dateEnvoi)
    const cle = `${d.getFullYear()}-${d.getMonth()}`
    let g = res[res.length - 1]
    if (!g || g.cle !== cle) {
      g = { cle, titre: `${MOIS[d.getMonth()]} ${d.getFullYear()}`, items: [] }
      res.push(g)
    }
    g.items.push(n)
  }
  return res
})

// ---------- Lecture et détail ----------
const ouverts = reactive(new Set())

async function marquerLue(n) {
  if (n.estLue) return
  try {
    await api.put(`/contribuable/notifications/${n.id}/lue`)
    n.estLue = true
    badge.nonLues = nonLues.value
  } catch {
    // reste non lue, sera marquée au prochain clic
  }
}
function basculer(n) {
  if (ouverts.has(n.id)) {
    ouverts.delete(n.id)
  } else {
    ouverts.add(n.id)
    marquerLue(n)
  }
}
async function toutMarquerLu() {
  try {
    await api.put(`/contribuable/notifications/${encodeURIComponent(auth.contribuableNif)}/tout-lire`)
    notifications.value.forEach((n) => (n.estLue = true))
    badge.nonLues = 0
  } catch {
    erreur.value = 'Impossible de marquer les relances comme lues.'
  }
}

function heure(iso) {
  return new Date(iso).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' })
}
function dateRelative(iso) {
  const jours = -joursAvant(iso)
  if (jours === 0) return `Aujourd'hui, ${heure(iso)}`
  if (jours === 1) return `Hier, ${heure(iso)}`
  return `${formatDate(iso, { day: 'numeric', month: 'long', year: 'numeric' })}, ${heure(iso)}`
}

// ---------- Lettre de mise en demeure (PDF) ----------
const profil = ref(null)
const lettre = ref(null)
const composantLettre = ref(null)
const pdfEnCours = ref(null)
const pdfErreur = ref('')

async function telechargerLettre(n) {
  pdfErreur.value = ''
  pdfEnCours.value = n.id
  try {
    if (!profil.value) {
      const { data } = await api.get(`/contribuable/profil/${encodeURIComponent(auth.contribuableNif)}`)
      profil.value = data
    }
    const envoi = new Date(n.dateEnvoi)
    lettre.value = {
      reference: n.referenceMiseEnDemeure,
      dateMiseEnDemeure: n.dateEnvoi,
      dateLimiteRegularisation: n.dateLimiteRegularisation,
      delaiJours: Math.round((new Date(n.dateLimiteRegularisation).setHours(0, 0, 0, 0) - envoi.setHours(0, 0, 0, 0)) / 86400000),
      nif: profil.value.nif,
      raisonSociale: profil.value.raisonSociale,
      adresse: profil.value.adresse,
      telephone: profil.value.telephone,
      centreFiscal: profil.value.centre?.nom,
      adresseCentre: profil.value.centre?.adresse,
      lignes: n.lignes
        .filter((l) => l.typeRelance === 'MISE_EN_DEMEURE')
        .map((l) => ({ ...l, montant: l.montantDu })),
    }
    await nextTick()
    await composantLettre.value.telecharger()
  } catch {
    pdfErreur.value = 'Le téléchargement de la lettre a échoué. Réessayez.'
  } finally {
    pdfEnCours.value = null
  }
}
</script>

<template>
  <ContribuableLayout>
    <div class="rel">
      <div v-if="erreur" class="message-erreur"><i class="bi bi-wifi-off"></i> {{ erreur }}</div>
      <div v-if="pdfErreur" class="message-erreur"><i class="bi bi-file-earmark-x"></i> {{ pdfErreur }}</div>

      <!-- ===== En-tête ===== -->
      <header class="entete">
        <div>
          <span class="eyebrow">ESPACE CONTRIBUABLE · RELANCES</span>
          <h1>Mes relances</h1>
          <p>Les rappels de la DGI lorsqu'une obligation n'est pas régularisée après sa date limite, du plus récent au plus ancien.</p>
          <ul class="chips">
            <li><i class="bi bi-envelope"></i> {{ relances.length }} relance(s)</li>
            <li v-if="nonLues" class="chip-alerte"><i class="bi bi-dot"></i> {{ nonLues }} non lue(s)</li>
            <li v-if="nbMisesEnDemeure" class="chip-alerte"><i class="bi bi-exclamation-octagon"></i> {{ nbMisesEnDemeure }} mise(s) en demeure</li>
          </ul>
        </div>
        <button class="btn-clair" :disabled="!nonLues" @click="toutMarquerLu">
          <i class="bi bi-check2-all"></i> Tout marquer comme lu
        </button>
      </header>

      <div v-if="chargement && !notifications.length" class="chargement">
        <span class="spinner-border spinner-border-sm"></span> Chargement de vos relances…
      </div>

      <template v-else>
        <!-- ===== Situation actuelle ===== -->
        <section v-if="situation" :class="['situation', 'ton-' + niveau(situation.n).ton]">
          <div class="situation-tete">
            <span class="situation-icone"><i :class="['bi', niveau(situation.n).icone]"></i></span>
            <div class="situation-texte">
              <small>Votre situation actuelle · relance du {{ formatDate(situation.n.dateEnvoi, { day: 'numeric', month: 'long', year: 'numeric' }) }}</small>
              <h2>{{ situation.n.titre }}</h2>
              <p v-if="situation.med && situation.reste !== null">
                <template v-if="situation.reste > 0">
                  Vous avez jusqu'au <strong>{{ formatDate(situation.n.dateLimiteRegularisation, { day: 'numeric', month: 'long', year: 'numeric' }) }}</strong>
                  pour régulariser, soit encore <strong>{{ situation.reste }} jour(s)</strong>.
                </template>
                <template v-else-if="situation.reste === 0">
                  Le délai de régularisation se termine <strong>aujourd'hui</strong>.
                </template>
                <template v-else>
                  Le délai de régularisation a expiré le
                  <strong>{{ formatDate(situation.n.dateLimiteRegularisation, { day: 'numeric', month: 'long', year: 'numeric' }) }}</strong>.
                  Votre dossier peut faire l'objet de mesures de recouvrement forcé : régularisez sans attendre et présentez-vous à votre centre fiscal.
                </template>
              </p>
              <p v-else-if="situation.etape === 1">Sans régularisation, une deuxième relance vous sera adressée.</p>
              <p v-else-if="situation.etape === 2">Sans régularisation, la prochaine étape est une <strong>mise en demeure</strong>.</p>
            </div>
            <div class="situation-actions">
              <button v-if="situation.med && situation.n.referenceMiseEnDemeure" class="btn-action principal"
                      :disabled="pdfEnCours === situation.n.id" @click="telechargerLettre(situation.n)">
                <span v-if="pdfEnCours === situation.n.id" class="spinner-border spinner-border-sm"></span>
                <i v-else class="bi bi-file-earmark-pdf"></i> Lettre de mise en demeure
              </button>
              <router-link to="/contribuable/dashboard" class="btn-action">
                <i class="bi bi-grid-1x2"></i> Ma situation à jour
              </router-link>
              <router-link to="/contribuable/declarer" class="btn-action">
                <i class="bi bi-file-earmark-plus"></i> Déclarer
              </router-link>
            </div>
          </div>

          <ol class="etapes">
            <li v-for="e in ETAPES" :key="e.etape"
                :class="{ faite: e.etape < situation.etape, courante: e.etape === situation.etape }">
              <span class="etape-point">
                <i v-if="e.etape < situation.etape" class="bi bi-check"></i>
                <template v-else>{{ e.etape }}</template>
              </span>
              <span class="etape-libelle">{{ e.libelle }}</span>
            </li>
          </ol>
        </section>

        <section v-else-if="!erreur" class="vide-total">
          <span><i class="bi bi-shield-check"></i></span>
          <h2>Aucune relance</h2>
          <p>Vous n'avez reçu aucune relance : vos obligations sont à jour.</p>
        </section>

        <!-- ===== Filtres + liste ===== -->
        <section v-if="notifications.length" class="carte">
          <div class="filtres">
            <div class="filtres-champs">
              <label class="champ champ-recherche">
                <span>Recherche</span>
                <div class="recherche">
                  <i class="bi bi-search"></i>
                  <input type="search" v-model="filtres.recherche" placeholder="Impôt, période, référence…" />
                </div>
              </label>
              <label class="champ">
                <span>Impôt</span>
                <select v-model="filtres.impot">
                  <option value="">Tous</option>
                  <option v-for="c in impotsDisponibles" :key="c" :value="c">{{ c }} — {{ impot(c).libelle }}</option>
                </select>
              </label>
              <label class="champ">
                <span>Année</span>
                <select v-model="filtres.annee">
                  <option value="">Toutes</option>
                  <option v-for="a in anneesDisponibles" :key="a" :value="a">{{ a }}</option>
                </select>
              </label>
              <label class="champ">
                <span>Lecture</span>
                <select v-model="filtres.lecture">
                  <option value="TOUTES">Toutes</option>
                  <option value="NON_LUES">Non lues</option>
                  <option value="LUES">Lues</option>
                </select>
              </label>
              <button v-if="filtresActifs" type="button" class="btn-lien" @click="reinitialiser">
                <i class="bi bi-x-circle"></i> Réinitialiser
              </button>
            </div>
            <div class="segments">
              <button type="button" :class="['segment', { actif: filtres.niveau === 'TOUS' }]" @click="filtres.niveau = 'TOUS'">
                Toutes <span class="segment-nb">{{ compteNiveau('TOUS') }}</span>
              </button>
              <button v-for="cle in niveauxPresents" :key="cle" type="button"
                      :class="['segment', 'ton-' + (NIVEAUX[cle] || AUTRE).ton, { actif: filtres.niveau === cle }]"
                      @click="filtres.niveau = cle">
                <i class="puce"></i> {{ (NIVEAUX[cle] || AUTRE).court }} <span class="segment-nb">{{ compteNiveau(cle) }}</span>
              </button>
            </div>
          </div>

          <div v-if="!groupes.length" class="vide">
            <i class="bi bi-funnel"></i> Aucune relance ne correspond à ces filtres.
          </div>

          <div v-for="g in groupes" :key="g.cle" class="groupe">
            <div class="groupe-titre"><span>{{ g.titre }}</span><small>{{ g.items.length }} relance(s)</small></div>

            <article v-for="n in g.items" :key="n.id"
                     :class="['relance', 'ton-' + niveau(n).ton, { 'non-lue': !n.estLue, remplacee: estRemplacee(n), ouverte: ouverts.has(n.id) }]">
              <button type="button" class="relance-tete" @click="basculer(n)">
                <span class="relance-icone"><i :class="['bi', niveau(n).icone]"></i></span>
                <div class="relance-corps">
                  <div class="relance-ligne1">
                    <span class="tag">{{ niveau(n).libelle }}</span>
                    <span v-if="!n.estLue" class="tag tag-nonlu">Non lue</span>
                    <span v-if="estRemplacee(n)" class="tag tag-gris">Remplacée par une relance plus récente</span>
                    <span v-if="n.referenceMiseEnDemeure" class="ref">N° {{ n.referenceMiseEnDemeure }}</span>
                  </div>
                  <h3>{{ n.titre }}</h3>
                  <div class="relance-meta">
                    <span><i class="bi bi-calendar3"></i> {{ dateRelative(n.dateEnvoi) }}</span>
                    <span v-if="impotsDe(n).length" class="pastilles">
                      <span v-for="c in impotsDe(n)" :key="c" class="impot-pastille" :style="{ '--i': impot(c).couleur }">{{ c }}</span>
                    </span>
                    <span v-if="nbImpayees(n)"><i class="bi bi-cash-coin"></i> {{ formatMontant(n.montantTotal) }} Ar à payer</span>
                    <span v-if="nbNonDeclarees(n)"><i class="bi bi-file-earmark-x"></i> {{ nbNonDeclarees(n) }} déclaration(s) manquante(s)</span>
                  </div>
                </div>
                <i :class="['bi', 'chevron', ouverts.has(n.id) ? 'bi-chevron-up' : 'bi-chevron-down']"></i>
              </button>

              <div v-if="ouverts.has(n.id)" class="relance-detail">
                <p class="message">{{ n.message }}</p>

                <div v-if="n.lignes.length" class="table-responsive">
                  <table class="tableau">
                    <thead>
                      <tr>
                        <th>Impôt</th><th>Période</th><th>Date limite</th>
                        <th class="num">Retard</th><th class="num">Montant dû</th><th>Niveau</th>
                      </tr>
                    </thead>
                    <tbody>
                      <tr v-for="l in n.lignes" :key="`${l.nature}-${l.impot}-${l.periode}-${l.annee}`">
                        <td><span class="impot-pastille" :style="{ '--i': impot(l.impot).couleur }">{{ l.impot }}</span></td>
                        <td>{{ libellePeriode(l) }}</td>
                        <td>{{ formatDate(l.dateLimite) }}</td>
                        <td class="num">{{ l.joursRetard }} j</td>
                        <td v-if="l.nature === 'DECLARATION'" class="num texte-danger">Non déclarée</td>
                        <td v-else class="num fort">{{ formatMontant(l.montantDu) }} Ar</td>
                        <td><span :class="['tag', 'petit', 'ton-' + (NIVEAUX[l.typeRelance] || AUTRE).ton]">{{ (NIVEAUX[l.typeRelance] || AUTRE).court }}</span></td>
                      </tr>
                    </tbody>
                    <tfoot>
                      <tr v-if="nbImpayees(n)">
                        <td colspan="4">Total à payer à la date de la relance<span v-if="nbNonDeclarees(n)"> (déclarations déposées)</span></td>
                        <td class="num texte-danger">{{ formatMontant(n.montantTotal) }} Ar</td><td></td>
                      </tr>
                      <tr v-if="nbNonDeclarees(n)">
                        <td colspan="4">Déclarations à déposer <small>(montant calculé au dépôt, pénalités comprises)</small></td>
                        <td class="num texte-danger">{{ nbNonDeclarees(n) }}</td><td></td>
                      </tr>
                    </tfoot>
                  </table>
                </div>

                <div class="detail-pied">
                  <span v-for="e in n.envois.filter((e) => e.statut === 'ENVOYE')" :key="e.canal" class="envoi">
                    <i class="bi bi-envelope-check"></i> Également envoyée par email à {{ e.destinataire }}
                  </span>
                  <div class="detail-actions">
                    <button v-if="n.referenceMiseEnDemeure" class="btn-action principal" :disabled="pdfEnCours === n.id"
                            @click="telechargerLettre(n)">
                      <span v-if="pdfEnCours === n.id" class="spinner-border spinner-border-sm"></span>
                      <i v-else class="bi bi-file-earmark-pdf"></i> Lettre de mise en demeure (PDF)
                    </button>
                    <router-link to="/contribuable/dashboard" class="btn-action">Voir ma situation à jour →</router-link>
                  </div>
                </div>
              </div>
            </article>
          </div>
        </section>
      </template>

      <MiseEnDemeureOfficielle v-if="lettre" ref="composantLettre" :med="lettre" />
    </div>
  </ContribuableLayout>
</template>

<style scoped>
.rel {
  --navy: #0f2a4a; --encre: #1e293b; --gris: #64748b; --trait: #e6eaf0; --bleu: #2563eb;
  --danger: #b42318; --danger-fond: #fef3f2; --danger-trait: #fecdca; --danger-vif: #f04438;
  --alerte: #b54708; --alerte-fond: #fffaeb; --alerte-trait: #fedf89; --alerte-vif: #f79009;
  --info: #1d4ed8; --info-fond: #eff4ff; --info-trait: #c7d7fe; --info-vif: #2563eb;
  --neutre: #475467; --neutre-fond: #f2f4f7; --neutre-trait: #d0d5dd; --neutre-vif: #98a2b3;
  --ok: #067647; --ok-fond: #ecfdf3;
  color: var(--encre);
}
.ton-danger { --c: var(--danger); --c-fond: var(--danger-fond); --c-trait: var(--danger-trait); --c-vif: var(--danger-vif); }
.ton-alerte { --c: var(--alerte); --c-fond: var(--alerte-fond); --c-trait: var(--alerte-trait); --c-vif: var(--alerte-vif); }
.ton-info { --c: var(--info); --c-fond: var(--info-fond); --c-trait: var(--info-trait); --c-vif: var(--info-vif); }
.ton-neutre { --c: var(--neutre); --c-fond: var(--neutre-fond); --c-trait: var(--neutre-trait); --c-vif: var(--neutre-vif); }

.message-erreur, .chargement { padding: 1rem 1.25rem; border-radius: 12px; margin-bottom: 1.25rem; }
.message-erreur { background: var(--alerte-fond); color: var(--alerte); }
.chargement { text-align: center; color: var(--gris); }
.texte-danger { color: var(--danger); font-weight: 700; }
.fort { font-weight: 700; }

/* En-tête */
.entete {
  display: flex; justify-content: space-between; align-items: flex-end; gap: 1.5rem; flex-wrap: wrap;
  padding: 1.75rem 2rem; margin-bottom: 1.5rem; border-radius: 20px; color: #fff;
  background: radial-gradient(ellipse at 30% 0%, #0f3f7f 0%, #0a2a55 50%, #06152f 100%);
}
.eyebrow { display: inline-block; padding: 4px 12px; border: 1px solid rgba(156, 196, 255, .4); border-radius: 999px;
  font-size: 11px; font-weight: 700; letter-spacing: 2px; color: #9cc4ff; }
.entete h1 { margin: .8rem 0 .35rem; font-size: 1.8rem; font-weight: 700; }
.entete p { margin: 0; max-width: 600px; color: #b8cdea; font-size: .95rem; }
.chips { list-style: none; margin: 1rem 0 0; padding: 0; display: flex; flex-wrap: wrap; gap: .5rem; }
.chips li { display: inline-flex; align-items: center; gap: .4rem; padding: .35rem .8rem; border-radius: 999px; font-size: .8rem;
  font-weight: 600; background: rgba(255, 255, 255, .08); border: 1px solid rgba(156, 196, 255, .22); }
.chips .chip-alerte { border-color: rgba(240, 68, 56, .55); background: rgba(240, 68, 56, .14); }
.btn-clair { padding: .55rem 1rem; border-radius: 10px; border: 1px solid rgba(156, 196, 255, .4); background: rgba(255, 255, 255, .1);
  color: #fff; font-weight: 600; font-size: .85rem; }
.btn-clair:disabled { opacity: .45; }

/* Situation actuelle */
.situation { border: 1px solid var(--c-trait); border-radius: 18px; background: linear-gradient(180deg, var(--c-fond) 0%, #fff 75%);
  padding: 1.4rem 1.5rem; margin-bottom: 1.5rem; }
.situation-tete { display: flex; gap: 1rem; align-items: flex-start; flex-wrap: wrap; }
.situation-icone { width: 48px; height: 48px; flex-shrink: 0; display: grid; place-items: center; border-radius: 14px;
  background: var(--c-vif); color: #fff; font-size: 1.4rem; }
.situation-texte { flex: 1; min-width: 240px; }
.situation-texte small { font-size: .75rem; font-weight: 700; letter-spacing: .03em; color: var(--c); text-transform: uppercase; }
.situation-texte h2 { margin: .2rem 0 .4rem; font-size: 1.2rem; font-weight: 700; }
.situation-texte p { margin: 0; font-size: .92rem; line-height: 1.5; }
.situation-actions { display: flex; flex-direction: column; gap: .45rem; min-width: 220px; }
.btn-action { display: inline-flex; align-items: center; justify-content: center; gap: .45rem; padding: .55rem .9rem;
  border-radius: 10px; border: 1px solid var(--trait); background: #fff; color: var(--encre); font-size: .85rem;
  font-weight: 600; text-decoration: none; }
.btn-action:hover { border-color: var(--info-trait); background: var(--info-fond); }
.btn-action.principal { background: var(--danger); border-color: var(--danger); color: #fff; }
.btn-action.principal:hover { background: #912018; }
.btn-action:disabled { opacity: .6; }

.etapes { list-style: none; margin: 1.3rem 0 0; padding: 0; display: grid; grid-template-columns: repeat(4, 1fr); position: relative; }
.etapes li { position: relative; display: flex; flex-direction: column; align-items: center; gap: .35rem; text-align: center; }
.etapes li + li::before { content: ''; position: absolute; top: 14px; right: 50%; width: 100%; height: 3px; background: var(--trait); z-index: 0; }
.etapes li.faite + li::before, .etapes li.courante::before { background: var(--c-vif); }
.etape-point { position: relative; z-index: 1; width: 30px; height: 30px; display: grid; place-items: center; border-radius: 50%;
  background: #fff; border: 2px solid var(--trait); color: var(--gris); font-weight: 800; font-size: .85rem; }
.etapes li.faite .etape-point { background: var(--c-vif); border-color: var(--c-vif); color: #fff; }
.etapes li.courante .etape-point { border-color: var(--c-vif); color: var(--c); box-shadow: 0 0 0 4px var(--c-fond); }
.etape-libelle { font-size: .76rem; color: var(--gris); font-weight: 600; }
.etapes li.courante .etape-libelle { color: var(--c); }

.vide-total { text-align: center; padding: 2.5rem 1rem; background: #fff; border: 1px solid var(--trait); border-radius: 18px; }
.vide-total span { display: inline-grid; place-items: center; width: 56px; height: 56px; border-radius: 50%; background: var(--ok-fond);
  color: var(--ok); font-size: 1.6rem; }
.vide-total h2 { margin: .8rem 0 .3rem; font-size: 1.2rem; font-weight: 700; }
.vide-total p { margin: 0; color: var(--gris); }

/* Carte + filtres */
.carte { background: #fff; border: 1px solid var(--trait); border-radius: 18px; padding: 1.25rem 1.4rem; }
.filtres { border-bottom: 1px solid var(--trait); padding-bottom: 1rem; margin-bottom: .5rem; }
.filtres-champs { display: flex; flex-wrap: wrap; gap: .75rem; align-items: flex-end; }
.champ { display: flex; flex-direction: column; gap: .3rem; font-size: .74rem; font-weight: 600; color: var(--gris); }
.champ select, .recherche input { padding: .5rem .7rem; border: 1px solid #d0d5dd; border-radius: 10px; font-size: .88rem; background: #fff; color: var(--encre); }
.champ-recherche { flex: 1; min-width: 220px; }
.recherche { position: relative; }
.recherche .bi { position: absolute; left: .7rem; top: 50%; transform: translateY(-50%); color: var(--gris); }
.recherche input { width: 100%; padding-left: 2.1rem; }
.btn-lien { border: none; background: none; color: var(--bleu); font-weight: 600; font-size: .85rem; padding: .5rem; }
.segments { display: flex; flex-wrap: wrap; gap: .45rem; margin-top: .9rem; }
.segment { display: inline-flex; align-items: center; gap: .4rem; padding: .4rem .8rem; border-radius: 999px; border: 1px solid var(--trait);
  background: #fff; font-size: .82rem; font-weight: 600; color: var(--neutre); }
.segment .puce { width: 8px; height: 8px; border-radius: 50%; background: var(--c-vif); }
.segment.actif { background: var(--navy); border-color: var(--navy); color: #fff; }
.segment-nb { padding: 0 .45rem; border-radius: 999px; background: rgba(100, 116, 139, .14); font-size: .74rem; }
.segment.actif .segment-nb { background: rgba(255, 255, 255, .2); }
.vide { padding: 2rem; text-align: center; color: var(--gris); }

/* Liste */
.groupe { margin-top: 1.1rem; }
.groupe-titre { display: flex; justify-content: space-between; align-items: baseline; margin-bottom: .6rem;
  font-weight: 700; font-size: .88rem; color: var(--navy); text-transform: capitalize; }
.groupe-titre small { color: var(--gris); font-weight: 600; text-transform: none; }

.relance { position: relative; border: 1px solid var(--trait); border-radius: 14px; margin-bottom: .65rem; overflow: hidden; background: #fff; }
.relance::before { content: ''; position: absolute; inset: 0 auto 0 0; width: 4px; background: var(--c-vif); }
.relance.non-lue { background: #fbfcff; border-color: var(--c-trait); }
.relance.remplacee:not(.ouverte) { opacity: .72; }
.relance.ouverte { box-shadow: 0 8px 22px -16px rgba(15, 42, 74, .45); }
.relance-tete { width: 100%; display: flex; gap: .9rem; align-items: flex-start; padding: 1rem 1.1rem 1rem 1.3rem;
  border: none; background: none; text-align: left; color: inherit; }
.relance-icone { width: 38px; height: 38px; flex-shrink: 0; display: grid; place-items: center; border-radius: 10px;
  background: var(--c-fond); color: var(--c); font-size: 1.05rem; }
.relance-corps { flex: 1; min-width: 0; }
.relance-ligne1 { display: flex; flex-wrap: wrap; align-items: center; gap: .4rem; }
.relance-corps h3 { margin: .35rem 0 .3rem; font-size: .98rem; font-weight: 700; }
.non-lue .relance-corps h3 { color: var(--navy); }
.relance-meta { display: flex; flex-wrap: wrap; gap: .4rem 1rem; font-size: .8rem; color: var(--gris); align-items: center; }
.relance-meta .bi { margin-right: .2rem; }
.pastilles { display: inline-flex; gap: .25rem; }
.chevron { color: var(--gris); margin-top: .5rem; }
.tag { display: inline-block; padding: .12rem .55rem; border-radius: 999px; font-size: .72rem; font-weight: 700; background: var(--c-fond); color: var(--c); }
.tag.petit { font-size: .68rem; }
.tag-nonlu { background: var(--danger-vif); color: #fff; }
.tag-gris { background: var(--neutre-fond); color: var(--neutre); }
.ref { font-family: ui-monospace, Consolas, monospace; font-size: .74rem; color: var(--gris); }
.impot-pastille { display: inline-block; min-width: 40px; text-align: center; padding: .1rem .4rem; border-radius: 6px;
  font-size: .7rem; font-weight: 800; color: var(--i); background: color-mix(in srgb, var(--i) 12%, #fff); }

.relance-detail { padding: 0 1.1rem 1.1rem 4.6rem; }
.message { font-size: .9rem; line-height: 1.55; margin: 0 0 1rem; color: #344054; }
.tableau { width: 100%; border-collapse: collapse; font-size: .85rem; }
.tableau th { text-align: left; font-size: .7rem; text-transform: uppercase; letter-spacing: .04em; color: var(--gris);
  padding: .5rem .6rem; border-bottom: 1px solid var(--trait); background: #f8fafc; }
.tableau td { padding: .55rem .6rem; border-bottom: 1px solid #f1f4f8; }
.tableau tfoot td { font-weight: 700; background: #fcfcfd; }
.tableau tfoot small { font-weight: 400; color: var(--gris); }
.num { text-align: right; white-space: nowrap; font-variant-numeric: tabular-nums; }
.detail-pied { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: .75rem; margin-top: 1rem; }
.envoi { font-size: .8rem; color: var(--gris); }
.detail-actions { display: flex; flex-wrap: wrap; gap: .5rem; margin-left: auto; }

@media (max-width: 768px) {
  .entete { padding: 1.4rem 1.2rem; }
  .situation-actions { width: 100%; }
  .etapes { grid-template-columns: repeat(2, 1fr); row-gap: 1rem; }
  .etapes li + li::before { display: none; }
  .relance-detail { padding-left: 1.1rem; }
}
</style>
