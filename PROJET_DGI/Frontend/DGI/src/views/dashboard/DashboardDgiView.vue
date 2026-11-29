<template>
  <DgiLayout>
    <!-- ===== Titre ===== -->
    <div class="tete">
      <div>
        <h1>Tableau de bord du recouvrement</h1>
        <p>{{ tdb?.perimetre || '…' }} · situation au {{ dateLongue }}</p>
      </div>
      <button class="actualiser" :disabled="chargement" @click="charger">
        <i :class="['bi', 'bi-arrow-clockwise', { tourne: chargement }]"></i> Actualiser
      </button>
    </div>

    <!-- ===== Filtres ===== -->
    <section class="filtres">
      <label class="champ">
        <span>Exercice</span>
        <select v-model="filtres.annee" @change="charger">
          <option value="">Toutes les années</option>
          <option v-for="a in tdb?.anneesDisponibles || []" :key="a" :value="a">{{ a }}</option>
        </select>
      </label>
      <div class="champ">
        <span>Impôt</span>
        <div class="puces">
          <button :class="{ actif: !filtres.impot }" @click="choisirImpot('')">Tous</button>
          <button v-for="i in tdb?.impotsDisponibles || []" :key="i" :class="{ actif: filtres.impot === i }" @click="choisirImpot(i)">{{ i }}</button>
        </div>
      </div>
      <button v-if="filtresActifs" class="effacer" @click="reinitialiser"><i class="bi bi-x-lg"></i> Effacer les filtres</button>
    </section>

    <div v-if="erreur" class="alert alert-warning">{{ erreur }}</div>
    <div v-if="chargement && !tdb" class="text-center text-muted py-5">
      <span class="spinner-border spinner-border-sm me-2"></span>Chargement…
    </div>

    <template v-if="tdb">
      <div :class="['corps', { attenue: chargement }]">
        <!-- ===== Indicateurs ===== -->
        <div class="kpis">
          <article class="kpi kpi-phare">
            <div class="kpi-etiquette"><i class="bi bi-safe2"></i> Reste à recouvrer</div>
            <div class="kpi-valeur">{{ montant(tdb.resteARecouvrer) }}<span>Ar</span></div>
            <div class="kpi-pied">
              <span>dont <strong>{{ montant(tdb.dontPenalites) }} Ar</strong> de pénalités</span>
              <span>{{ tdb.contribuablesDebiteurs }} / {{ tdb.contribuables }} contribuables débiteurs</span>
            </div>
          </article>

          <article class="kpi">
            <div class="kpi-etiquette"><i class="bi bi-wallet2"></i> Encaissé {{ tdb.annee ? 'en ' + tdb.annee : '' }}</div>
            <div class="kpi-valeur vert">{{ montant(tdb.encaisse) }}<span>Ar</span></div>
            <div class="kpi-pied"><span>Paiements validés{{ tdb.impot ? ' · ' + tdb.impot : '' }}</span></div>
          </article>

          <article class="kpi kpi-taux">
            <svg viewBox="0 0 64 64" class="anneau">
              <circle cx="32" cy="32" r="27" class="anneau-fond" />
              <circle cx="32" cy="32" r="27" :class="['anneau-val', ton(tdb.tauxRecouvrement)]"
                      :stroke-dasharray="CIRC" :stroke-dashoffset="CIRC * (1 - tdb.tauxRecouvrement / 100)" />
              <text x="32" y="36">{{ tdb.tauxRecouvrement }}%</text>
            </svg>
            <div>
              <div class="kpi-etiquette">Taux de recouvrement</div>
              <div class="kpi-aide">Encaissé ÷ (encaissé + reste dû)</div>
            </div>
          </article>

          <article class="kpi kpi-taux">
            <svg viewBox="0 0 64 64" class="anneau">
              <circle cx="32" cy="32" r="27" class="anneau-fond" />
              <circle cx="32" cy="32" r="27" :class="['anneau-val', ton(tdb.tauxDeclaration)]"
                      :stroke-dasharray="CIRC" :stroke-dashoffset="CIRC * (1 - tdb.tauxDeclaration / 100)" />
              <text x="32" y="36">{{ tdb.tauxDeclaration }}%</text>
            </svg>
            <div>
              <div class="kpi-etiquette">Taux de déclaration</div>
              <div class="kpi-aide">{{ tdb.obligationsDeclarees }} déclarées sur {{ tdb.obligationsEchues }} obligations échues</div>
            </div>
          </article>
        </div>

        <!-- ===== Répartition ===== -->
        <div class="grille">
          <section class="carte">
            <header>
              <h2>Reste dû par impôt</h2>
              <span>{{ montant(tdb.resteARecouvrer) }} Ar</span>
            </header>
            <div v-if="!tdb.resteParImpot.length" class="vide"><i class="bi bi-check2-circle"></i> Aucune somme due pour ces filtres.</div>
            <ul v-else class="lignes">
              <li v-for="i in tdb.resteParImpot" :key="i.code">
                <span class="code" :style="{ '--c': COULEURS[i.code] || '#475467' }">{{ i.code }}</span>
                <div class="barre"><div :style="{ width: Math.max(i.partPct, 1) + '%', background: COULEURS[i.code] || '#475467' }"></div></div>
                <strong>{{ montant(i.montant) }}</strong>
                <em>{{ i.partPct }} %</em>
              </li>
            </ul>
          </section>

          <section class="carte">
            <header>
              <h2>Ancienneté des créances</h2>
              <span>{{ totalObligations }} obligation(s) impayée(s)</span>
            </header>
            <div v-if="!totalObligations" class="vide"><i class="bi bi-check2-circle"></i> Aucune créance pour ces filtres.</div>
            <template v-else>
              <div class="empile">
                <div v-for="(a, idx) in tdb.anciennete" :key="a.tranche" :style="{ width: a.partPct + '%', background: TRANCHES[idx] }"
                     :title="`${a.libelle} : ${a.partPct} %`"></div>
              </div>
              <ul class="tranches">
                <li v-for="(a, idx) in tdb.anciennete" :key="a.tranche">
                  <i :style="{ background: TRANCHES[idx] }"></i>
                  <span>{{ a.libelle }}</span>
                  <small>{{ a.nombre }} oblig.</small>
                  <strong>{{ montant(a.montant) }} Ar</strong>
                  <em>{{ a.partPct }} %</em>
                </li>
              </ul>
              <p class="note"><i class="bi bi-info-circle"></i> Plus une créance est ancienne, plus elle est difficile à recouvrer.</p>
            </template>
          </section>
        </div>
      </div>
    </template>
  </DgiLayout>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import DgiLayout from '@/layouts/DgiLayout.vue'
import api from '@/services/api'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const tdb = ref(null)
const chargement = ref(false)
const erreur = ref('')

const DEFAUT = { annee: String(new Date().getFullYear()), impot: '' }
// Le centre n'est pas un filtre : le serveur limite toujours au centre de l'agent connecté
const { centre: _ignore, ...memorises } = lire()
const filtres = reactive({ ...DEFAUT, ...memorises })

function lire() {
  try { return JSON.parse(localStorage.getItem('dgi_tdb_filtres') || '{}') } catch { return {} }
}
function memoriser() {
  try { localStorage.setItem('dgi_tdb_filtres', JSON.stringify(filtres)) } catch { /* stockage indisponible */ }
}

onMounted(charger)

async function charger() {
  memoriser()
  chargement.value = true
  erreur.value = ''
  try {
    const { data } = await api.get('/dgi/tableau-de-bord', {
      params: {
        annee: filtres.annee || undefined,
        impot: filtres.impot || undefined,
      },
    })
    tdb.value = data
  } catch {
    erreur.value = 'Impossible de charger le tableau de bord. Vérifiez que le serveur est démarré.'
  } finally {
    chargement.value = false
  }
}

function choisirImpot(code) {
  filtres.impot = code
  charger()
}
const filtresActifs = computed(() => Object.keys(DEFAUT).some((k) => String(filtres[k]) !== DEFAUT[k]))
function reinitialiser() {
  Object.assign(filtres, DEFAUT)
  charger()
}

const totalObligations = computed(() => (tdb.value?.anciennete || []).reduce((s, a) => s + a.nombre, 0))

const CIRC = 2 * Math.PI * 27
const COULEURS = { TVA: '#c2410c', IR: '#0e7490', IS: '#7c3aed', IRSA: '#be185d' }
const TRANCHES = ['#3b82f6', '#f59e0b', '#dc2626']
const ton = (t) => (t >= 70 ? 'bon' : t >= 40 ? 'moyen' : 'faible')
const montant = (v) => Number(v || 0).toLocaleString('fr-FR', { maximumFractionDigits: 0 })
const dateLongue = new Date().toLocaleDateString('fr-FR', { day: 'numeric', month: 'long', year: 'numeric' })
</script>

<style scoped>
.tete { display: flex; justify-content: space-between; align-items: flex-end; gap: 1rem; flex-wrap: wrap; margin-bottom: 1.25rem; }
.tete h1 { margin: 0; font-family: 'Source Serif 4', Georgia, serif; font-size: 1.75rem; font-weight: 700; color: #0b1f3a; }
.tete p { margin: .3rem 0 0; color: #64748b; font-size: .9rem; }
.actualiser { display: inline-flex; align-items: center; gap: .4rem; padding: .5rem .9rem; border-radius: 9px;
  border: 1px solid #dbe1ea; background: #fff; color: #334155; font-size: .85rem; font-weight: 600; }
.actualiser:hover { border-color: #b8c3d3; }
.tourne { display: inline-block; animation: tourne 1s linear infinite; }
@keyframes tourne { to { transform: rotate(360deg); } }

/* Filtres */
.filtres { display: flex; flex-wrap: wrap; align-items: flex-end; gap: 1rem 1.5rem; padding: 1rem 1.25rem; margin-bottom: 1.5rem;
  background: #fff; border: 1px solid #e5e9f0; border-radius: 14px; }
.champ { display: flex; flex-direction: column; gap: .35rem; }
.champ > span { font-size: .7rem; font-weight: 700; letter-spacing: .08em; text-transform: uppercase; color: #7a8699; }
.champ select { min-width: 190px; padding: .48rem .75rem; border: 1px solid #dbe1ea; border-radius: 9px; background: #fff;
  font-size: .88rem; color: #0b1f3a; font-weight: 500; }
.champ select:focus { outline: 2px solid #c7d7fe; border-color: #2563eb; }
.puces { display: inline-flex; padding: 3px; border-radius: 10px; background: #f1f4f8; }
.puces button { border: none; background: none; padding: .38rem .85rem; border-radius: 8px; font-size: .83rem; font-weight: 600; color: #64748b; }
.puces button.actif { background: #0b1f3a; color: #fff; }
.effacer { margin-left: auto; border: none; background: none; color: #b42318; font-size: .84rem; font-weight: 600; padding: .45rem 0; }

.corps { transition: opacity .2s ease; }
.corps.attenue { opacity: .55; }

/* Indicateurs */
.kpis { display: grid; grid-template-columns: 1.35fr 1fr 1fr 1fr; gap: 1rem; margin-bottom: 1.25rem; }
.kpi { padding: 1.25rem 1.35rem; background: #fff; border: 1px solid #e5e9f0; border-radius: 14px; min-width: 0;
  box-shadow: 0 1px 2px rgba(16, 24, 40, .04); }
.kpi-etiquette { display: flex; align-items: center; gap: .45rem; font-size: .74rem; font-weight: 700; letter-spacing: .06em;
  text-transform: uppercase; color: #7a8699; }
.kpi-valeur { margin: .55rem 0 .45rem; font-size: 1.85rem; font-weight: 800; color: #0b1f3a; letter-spacing: -.02em;
  font-variant-numeric: tabular-nums; line-height: 1.1; overflow-wrap: anywhere; }
.kpi-valeur span { margin-left: .35rem; font-size: .5em; font-weight: 600; color: #94a3b8; letter-spacing: 0; }
.kpi-valeur.vert { color: #067647; }
.kpi-pied { display: flex; flex-direction: column; gap: .15rem; font-size: .78rem; color: #64748b; }
.kpi-aide { margin-top: .3rem; font-size: .78rem; color: #64748b; line-height: 1.35; }

.kpi-phare { background: linear-gradient(140deg, #0b1f3a 0%, #17375f 100%); border-color: transparent; color: #fff;
  position: relative; overflow: hidden; }
.kpi-phare::after { content: ''; position: absolute; right: -40px; top: -40px; width: 150px; height: 150px; border-radius: 50%;
  border: 22px solid rgba(214, 167, 58, .12); }
.kpi-phare .kpi-etiquette { color: #d6a73a; }
.kpi-phare .kpi-valeur { color: #fff; }
.kpi-phare .kpi-valeur span { color: #8fa6c4; }
.kpi-phare .kpi-pied { color: #a9b9d0; }
.kpi-phare .kpi-pied strong { color: #fff; }

.kpi-taux { display: flex; align-items: center; gap: 1rem; }
.anneau { width: 76px; height: 76px; flex-shrink: 0; }
.anneau circle { fill: none; stroke-width: 7; }
.anneau-fond { stroke: #eef2f6; }
.anneau-val { stroke-linecap: round; transform: rotate(-90deg); transform-origin: 32px 32px; transition: stroke-dashoffset .6s ease; }
.anneau-val.bon { stroke: #12b76a; }
.anneau-val.moyen { stroke: #f59e0b; }
.anneau-val.faible { stroke: #dc2626; }
.anneau text { text-anchor: middle; font-size: 13px; font-weight: 800; fill: #0b1f3a; font-family: Inter, sans-serif; }

/* Cartes */
.grille { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 1.25rem; }
.carte { background: #fff; border: 1px solid #e5e9f0; border-radius: 14px; padding: 1.3rem 1.4rem; min-width: 0;
  box-shadow: 0 1px 2px rgba(16, 24, 40, .04); }
.carte header { display: flex; justify-content: space-between; align-items: baseline; gap: .5rem; margin-bottom: 1.2rem;
  padding-bottom: .8rem; border-bottom: 1px solid #f0f3f7; }
.carte h2 { margin: 0; font-size: 1rem; font-weight: 700; color: #0b1f3a; }
.carte header span { font-size: .8rem; color: #64748b; font-weight: 600; }
.vide { padding: 1.5rem; text-align: center; color: #067647; background: #f6fef9; border-radius: 10px; font-size: .88rem; font-weight: 500; }

.lignes { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: .95rem; }
.lignes li { display: grid; grid-template-columns: 52px 1fr auto 3.2rem; align-items: center; gap: .8rem; font-size: .88rem; }
.code { font-weight: 800; font-size: .78rem; text-align: center; padding: .2rem 0; border-radius: 6px;
  color: var(--c); background: color-mix(in srgb, var(--c) 11%, #fff); }
.barre { height: 10px; border-radius: 99px; background: #f1f4f8; overflow: hidden; }
.barre div { height: 100%; border-radius: 99px; transition: width .5s ease; }
.lignes strong, .tranches strong { font-variant-numeric: tabular-nums; color: #0b1f3a; }
.lignes em, .tranches em { font-style: normal; text-align: right; color: #7a8699; font-size: .8rem; font-weight: 600; }

.empile { display: flex; height: 14px; border-radius: 99px; overflow: hidden; background: #f1f4f8; margin-bottom: 1.1rem; }
.empile div { transition: width .5s ease; }
.tranches { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: .7rem; }
.tranches li { display: grid; grid-template-columns: 12px 1fr auto auto 3.2rem; align-items: center; gap: .75rem; font-size: .88rem; }
.tranches i { width: 12px; height: 12px; border-radius: 3px; }
.tranches small { color: #94a3b8; font-size: .76rem; }
.note { margin: 1.1rem 0 0; font-size: .78rem; color: #64748b; }

@media (max-width: 1199px) {
  .kpis { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 767px) {
  .kpis, .grille { grid-template-columns: 1fr; }
  .champ, .champ select { width: 100%; min-width: 0; }
  .effacer { margin-left: 0; }
  .tete h1 { font-size: 1.4rem; }
}
</style>
