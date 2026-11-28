<script setup>
import { computed, onMounted, ref } from 'vue'
import ContribuableLayout from '@/layouts/ContribuableLayout.vue'
import api from '@/services/api'
import { useAuthStore } from '@/stores/auth'
import { formatDate, formatMontant, impot, libellePeriode, MOIS } from '@/utils/fiscal'

const auth = useAuthStore()

const stats = ref(null)
const annee = ref(null)
const chargement = ref(false)
const erreur = ref('')

onMounted(() => charger())

async function charger(a = null) {
  if (!auth.contribuableNif) return
  chargement.value = true
  erreur.value = ''
  try {
    const { data } = await api.get(`/contribuable/statistiques/${encodeURIComponent(auth.contribuableNif)}`,
      { params: a ? { annee: a } : {} })
    stats.value = data
    annee.value = data.annee
  } catch (e) {
    erreur.value = 'Impossible de charger vos statistiques. Vérifiez que le serveur est démarré.'
  } finally {
    chargement.value = false
  }
}

function changerAnnee() {
  charger(annee.value)
}

// ---------- Graphique mois par mois ----------
const maxMois = computed(() => {
  const m = stats.value?.mois || []
  return Math.max(1, ...m.map((x) => Math.max(Number(x.du), Number(x.verse))))
})
const hauteur = (v) => `${Math.round((Number(v) / maxMois.value) * 100)}%`
const moisVides = computed(() => (stats.value?.mois || []).every((m) => !Number(m.du) && !Number(m.verse)))

// ---------- Ponctualité ----------
const segmentsPonctualite = computed(() => {
  const s = stats.value
  if (!s || !s.obligationsEchues) return []
  const total = s.obligationsEchues
  return [
    { cle: 'ok', libelle: 'Payées à temps', nb: s.payeesATemps },
    { cle: 'alerte', libelle: 'Payées en retard', nb: s.payeesEnRetard },
    { cle: 'danger', libelle: 'Non réglées', nb: s.nonReglees },
    { cle: 'neutre', libelle: 'Non déclarées', nb: s.nonDeclarees },
  ].filter((x) => x.nb > 0).map((x) => ({ ...x, pct: (x.nb / total) * 100 }))
})

const phraseDelai = computed(() => {
  const d = stats.value?.delaiMoyenJours
  if (d === null || d === undefined) return null
  if (d === 0) return 'Vous payez en moyenne le jour même de la date limite.'
  if (d < 0) return `Vous payez en moyenne ${-d} jour(s) avant la date limite.`
  return `Vous payez en moyenne ${d} jour(s) après la date limite.`
})

const tonPonctualite = computed(() => {
  const t = stats.value?.tauxPonctualite ?? 100
  return t >= 80 ? 'ok' : t >= 50 ? 'alerte' : 'danger'
})

// ---------- Coût de l'attente ----------
const cout = computed(() => stats.value?.coutAttente)
const LIBELLES_STATUT = {
  EN_RETARD: { libelle: 'En retard', ton: 'danger' },
  ECHEANCE_PROCHE: { libelle: 'Échéance proche', ton: 'alerte' },
  A_PAYER: { libelle: 'À payer', ton: 'neutre' },
}
const statut = (c) => LIBELLES_STATUT[c] || { libelle: c, ton: 'neutre' }

// ---------- Prévisions ----------
const previsionsParMois = computed(() => {
  const groupes = []
  for (const p of stats.value?.previsions || []) {
    const d = new Date(p.dateLimite)
    const cle = `${d.getFullYear()}-${d.getMonth()}`
    let g = groupes[groupes.length - 1]
    if (!g || g.cle !== cle) {
      g = { cle, titre: `${MOIS[d.getMonth()]} ${d.getFullYear()}`, items: [], total: 0 }
      groupes.push(g)
    }
    g.items.push(p)
    g.total += Number(p.montantEstime || 0)
  }
  return groupes
})
const previsionsSansEstimation = computed(() => (stats.value?.previsions || []).some((p) => p.montantEstime === null))
</script>

<template>
  <ContribuableLayout>
    <div class="stats">
      <div v-if="erreur" class="message-erreur"><i class="bi bi-wifi-off"></i> {{ erreur }}</div>
      <div v-if="chargement && !stats" class="chargement">
        <span class="spinner-border spinner-border-sm"></span> Chargement de vos statistiques…
      </div>

      <template v-if="stats">
        <!-- ===== En-tête ===== -->
        <header class="entete">
          <div>
            <span class="eyebrow">ESPACE CONTRIBUABLE · STATISTIQUES</span>
            <h1>Votre situation fiscale en chiffres</h1>
            <p>Combien vous coûtent vos impôts, à quel point vous payez à l'heure, ce que coûterait d'attendre et ce qu'il faut prévoir.</p>
          </div>
          <label class="selecteur-annee">
            <span>Année</span>
            <select v-model="annee" @change="changerAnnee" :disabled="chargement">
              <option v-for="a in stats.anneesDisponibles" :key="a" :value="a">{{ a }}</option>
            </select>
          </label>
        </header>

        <!-- ===== Indicateurs ===== -->
        <section class="kpis">
          <article class="kpi">
            <span class="kpi-icone bleu"><i class="bi bi-receipt"></i></span>
            <div>
              <small>Impôts dus en {{ stats.annee }}</small>
              <strong>{{ formatMontant(stats.totalDu) }} <em>Ar</em></strong>
              <span class="kpi-note">{{ stats.tauxReglement }} % déjà réglé</span>
            </div>
          </article>
          <article class="kpi">
            <span class="kpi-icone vert"><i class="bi bi-cash-coin"></i></span>
            <div>
              <small>Versé en {{ stats.annee }}</small>
              <strong>{{ formatMontant(stats.totalVerse) }} <em>Ar</em></strong>
              <span class="kpi-note">paiements validés dans l'année</span>
            </div>
          </article>
          <article class="kpi">
            <span class="kpi-icone rouge"><i class="bi bi-graph-up-arrow"></i></span>
            <div>
              <small>Pénalités payées</small>
              <strong>{{ formatMontant(stats.penalitesPayees) }} <em>Ar</em></strong>
              <span class="kpi-note">{{ Number(stats.penalitesPayees) > 0 ? 'argent perdu à cause des retards' : 'aucun retard sanctionné' }}</span>
            </div>
          </article>
          <article class="kpi">
            <span :class="['kpi-icone', tonPonctualite === 'ok' ? 'vert' : tonPonctualite === 'alerte' ? 'orange' : 'rouge']">
              <i class="bi bi-stopwatch"></i>
            </span>
            <div>
              <small>Ponctualité</small>
              <strong>{{ stats.tauxPonctualite }} <em>%</em></strong>
              <span class="kpi-note">{{ stats.payeesATemps }} / {{ stats.obligationsEchues }} obligation(s) payée(s) à temps</span>
            </div>
          </article>
        </section>

        <!-- ===== Coût de l'attente (aide à la décision) ===== -->
        <section class="carte decision" :class="cout && Number(cout.resteAPayer) > 0 ? 'decision-alerte' : 'decision-ok'">
          <header class="carte-entete">
            <span class="entete-icone"><i class="bi bi-hourglass-split"></i></span>
            <div>
              <h3>Combien coûte d'attendre ?</h3>
              <p>Ce qui reste à payer aujourd'hui et la hausse de pénalité si vous ne réglez rien.</p>
            </div>
          </header>

          <div v-if="!cout || Number(cout.resteAPayer) <= 0" class="decision-vide">
            <i class="bi bi-check2-circle"></i>
            Vous n'avez rien à payer en ce moment : aucune pénalité ne court.
          </div>
          <template v-else>
            <div class="decision-resume">
              <div>
                <small>Reste à payer aujourd'hui</small>
                <strong>{{ formatMontant(cout.resteAPayer) }} Ar</strong>
                <span v-if="Number(cout.penalitesEnCours) > 0">dont {{ formatMontant(cout.penalitesEnCours) }} Ar de pénalités</span>
              </div>
              <div v-if="cout.prochaineHausse" class="decision-message">
                <i class="bi bi-exclamation-triangle-fill"></i>
                <p>
                  Si vous ne payez rien, vos pénalités augmenteront de
                  <strong>{{ formatMontant(cout.hausseTotale) }} Ar</strong>
                  à partir du <strong>{{ formatDate(cout.prochaineHausse, { day: 'numeric', month: 'long', year: 'numeric' }) }}</strong>
                  <template v-if="cout.lignes.length > 1"> (première hausse ; chaque obligation a sa propre date ci-dessous)</template>.
                  Payer avant cette date évite ce surcoût.
                </p>
              </div>
            </div>
            <div class="table-responsive">
              <table class="tableau">
                <thead>
                  <tr>
                    <th>Impôt</th><th>Période</th><th>Situation</th>
                    <th class="num">Reste à payer</th><th class="num">Hausse à venir</th><th>À partir du</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="(l, i) in cout.lignes" :key="i">
                    <td><span class="impot-pastille" :style="{ '--i': impot(l.impot).couleur }">{{ l.impot }}</span></td>
                    <td>{{ libellePeriode(l) }}</td>
                    <td><span :class="['tag', 'ton-' + statut(l.statut).ton]">{{ statut(l.statut).libelle }}</span></td>
                    <td class="num">{{ formatMontant(l.resteAPayer) }} Ar</td>
                    <td class="num texte-danger">+ {{ formatMontant(l.hausse) }} Ar</td>
                    <td>{{ formatDate(l.dateHausse) }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </template>
        </section>

        <div class="grille">
          <!-- ===== Mois par mois ===== -->
          <section class="carte large">
            <header class="carte-entete">
              <span class="entete-icone"><i class="bi bi-bar-chart"></i></span>
              <div>
                <h3>Mois par mois en {{ stats.annee }}</h3>
                <p>Impôts arrivant à échéance chaque mois, comparés à ce que vous avez versé.</p>
              </div>
              <div class="legende">
                <span><i class="puce p-du"></i> Dû</span>
                <span><i class="puce p-verse"></i> Versé</span>
              </div>
            </header>
            <div v-if="moisVides" class="vide">Aucune échéance ni aucun versement en {{ stats.annee }}.</div>
            <div v-else class="histogramme">
              <div v-for="m in stats.mois" :key="m.mois" class="colonne">
                <div class="barres">
                  <div class="barre b-du" :style="{ height: hauteur(m.du) }"
                       :title="`Dû : ${formatMontant(m.du)} Ar`"></div>
                  <div class="barre b-verse" :style="{ height: hauteur(m.verse) }"
                       :title="`Versé : ${formatMontant(m.verse)} Ar`"></div>
                </div>
                <span class="etiquette">{{ MOIS[m.mois - 1].slice(0, 3) }}</span>
              </div>
            </div>
          </section>

          <!-- ===== Par impôt ===== -->
          <section class="carte">
            <header class="carte-entete">
              <span class="entete-icone"><i class="bi bi-pie-chart"></i></span>
              <div>
                <h3>Répartition par impôt</h3>
                <p>Part de chaque impôt dans votre charge {{ stats.annee }}, et évolution par rapport à {{ stats.annee - 1 }}.</p>
              </div>
            </header>
            <div v-if="!stats.parImpot.length" class="vide">Aucune déclaration pour {{ stats.annee }} ni {{ stats.annee - 1 }}.</div>
            <ul v-else class="impots">
              <li v-for="i in stats.parImpot" :key="i.code">
                <div class="impot-ligne">
                  <span class="impot-pastille" :style="{ '--i': impot(i.code).couleur }">{{ i.code }}</span>
                  <span class="impot-nom">{{ impot(i.code).libelle }}</span>
                  <strong>{{ formatMontant(i.montant) }} Ar</strong>
                </div>
                <div class="jauge"><div :style="{ width: i.partPct + '%', background: impot(i.code).couleur }"></div></div>
                <div class="impot-meta">
                  <span>{{ i.partPct }} % du total</span>
                  <span v-if="i.evolutionPct === null" class="gris">pas de comparaison avec {{ stats.annee - 1 }}</span>
                  <span v-else :class="i.evolutionPct > 0 ? 'texte-danger' : i.evolutionPct < 0 ? 'texte-ok' : 'gris'">
                    <i :class="['bi', i.evolutionPct > 0 ? 'bi-arrow-up-right' : i.evolutionPct < 0 ? 'bi-arrow-down-right' : 'bi-dash']"></i>
                    {{ i.evolutionPct > 0 ? '+' : '' }}{{ i.evolutionPct }} % vs {{ stats.annee - 1 }}
                    ({{ formatMontant(i.montantAnneePrecedente) }} Ar)
                  </span>
                </div>
              </li>
            </ul>
          </section>

          <!-- ===== Ponctualité ===== -->
          <section class="carte">
            <header class="carte-entete">
              <span class="entete-icone"><i class="bi bi-stopwatch"></i></span>
              <div>
                <h3>Ponctualité en {{ stats.annee }}</h3>
                <p>Obligations dont la date limite est passée : payées à temps, en retard ou pas encore.</p>
              </div>
            </header>
            <div v-if="!stats.obligationsEchues" class="vide">Aucune obligation échue en {{ stats.annee }}.</div>
            <template v-else>
              <div class="pile">
                <div v-for="s in segmentsPonctualite" :key="s.cle" :class="['pile-seg', 'ton-' + s.cle]"
                     :style="{ width: s.pct + '%' }" :title="`${s.libelle} : ${s.nb}`"></div>
              </div>
              <ul class="pile-legende">
                <li v-for="s in segmentsPonctualite" :key="s.cle">
                  <i :class="['puce', 'ton-' + s.cle]"></i> {{ s.libelle }} <strong>{{ s.nb }}</strong>
                </li>
              </ul>
              <p v-if="phraseDelai" class="phrase-delai"><i class="bi bi-info-circle"></i> {{ phraseDelai }}</p>
            </template>
          </section>

          <!-- ===== Prévisions ===== -->
          <section class="carte large">
            <header class="carte-entete">
              <span class="entete-icone"><i class="bi bi-calendar2-week"></i></span>
              <div>
                <h3>À prévoir dans les 6 prochains mois</h3>
                <p>Vos prochaines échéances, avec un montant estimé d'après vos 3 dernières déclarations du même impôt.</p>
              </div>
              <div v-if="Number(stats.totalPrevu) > 0" class="total-prevu">
                <small>Budget estimé</small>
                <strong>≈ {{ formatMontant(stats.totalPrevu) }} Ar</strong>
              </div>
            </header>
            <div v-if="!previsionsParMois.length" class="vide">Aucune échéance à venir dans les 6 prochains mois.</div>
            <div v-else class="previsions">
              <div v-for="g in previsionsParMois" :key="g.cle" class="prev-mois">
                <div class="prev-titre">
                  <span>{{ g.titre }}</span>
                  <small v-if="g.total">≈ {{ formatMontant(g.total) }} Ar</small>
                </div>
                <ul>
                  <li v-for="(p, i) in g.items" :key="i">
                    <span class="impot-pastille" :style="{ '--i': impot(p.impot).couleur }">{{ p.impot }}</span>
                    <span class="prev-periode">{{ libellePeriode(p) }}</span>
                    <span class="prev-date">avant le {{ formatDate(p.dateLimite) }}</span>
                    <strong v-if="p.montantEstime !== null">≈ {{ formatMontant(p.montantEstime) }} Ar</strong>
                    <span v-else class="gris">pas d'historique</span>
                  </li>
                </ul>
              </div>
            </div>
            <p class="note">
              <i class="bi bi-info-circle"></i>
              Estimation indicative : le montant réel sera calculé lors de votre déclaration.
              <template v-if="previsionsSansEstimation"> « Pas d'historique » : aucune déclaration passée de cet impôt pour estimer.</template>
            </p>
          </section>
        </div>
      </template>
    </div>
  </ContribuableLayout>
</template>

<style scoped>
.stats {
  --navy: #0f2a4a; --encre: #1e293b; --gris: #64748b; --trait: #e6eaf0; --bleu: #2563eb;
  --danger: #b42318; --danger-fond: #fef3f2; --danger-vif: #f04438;
  --alerte: #b54708; --alerte-fond: #fffaeb; --alerte-vif: #f79009;
  --ok: #067647; --ok-fond: #ecfdf3; --ok-vif: #12b76a;
  --neutre: #475467; --neutre-fond: #f2f4f7; --neutre-vif: #98a2b3;
  color: var(--encre);
}
.ton-ok { --c: var(--ok); --c-fond: var(--ok-fond); --c-vif: var(--ok-vif); }
.ton-alerte { --c: var(--alerte); --c-fond: var(--alerte-fond); --c-vif: var(--alerte-vif); }
.ton-danger { --c: var(--danger); --c-fond: var(--danger-fond); --c-vif: var(--danger-vif); }
.ton-neutre { --c: var(--neutre); --c-fond: var(--neutre-fond); --c-vif: var(--neutre-vif); }

.message-erreur, .chargement { padding: 1rem 1.25rem; border-radius: 12px; margin-bottom: 1.5rem; }
.message-erreur { background: var(--alerte-fond); color: var(--alerte); }
.chargement { text-align: center; color: var(--gris); }
.gris { color: var(--gris); }
.texte-danger { color: var(--danger); font-weight: 600; }
.texte-ok { color: var(--ok); font-weight: 600; }

/* En-tête */
.entete {
  display: flex; justify-content: space-between; align-items: flex-end; gap: 1.5rem; flex-wrap: wrap;
  padding: 1.75rem 2rem; margin-bottom: 1.5rem; border-radius: 20px; color: #fff;
  background: radial-gradient(ellipse at 30% 0%, #0f3f7f 0%, #0a2a55 50%, #06152f 100%);
}
.eyebrow { display: inline-block; padding: 4px 12px; border: 1px solid rgba(156, 196, 255, .4); border-radius: 999px;
  font-size: 11px; font-weight: 700; letter-spacing: 2px; color: #9cc4ff; }
.entete h1 { margin: .85rem 0 .4rem; font-size: 1.8rem; font-weight: 700; }
.entete p { margin: 0; max-width: 620px; color: #b8cdea; font-size: .95rem; }
.selecteur-annee { display: flex; flex-direction: column; gap: .3rem; font-size: .75rem; font-weight: 600; color: #9cc4ff; }
.selecteur-annee select { min-width: 130px; padding: .5rem .8rem; border-radius: 10px; border: 1px solid rgba(156, 196, 255, .4);
  background: rgba(255, 255, 255, .1); color: #fff; font-weight: 700; }
.selecteur-annee option { color: var(--encre); }

/* KPI */
.kpis { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 1rem; margin-bottom: 1.5rem; }
.kpi { display: flex; gap: .9rem; align-items: flex-start; padding: 1.1rem 1.2rem; background: #fff;
  border: 1px solid var(--trait); border-radius: 16px; }
.kpi small { display: block; font-size: .75rem; color: var(--gris); font-weight: 600; }
.kpi strong { display: block; font-size: 1.35rem; font-weight: 800; font-variant-numeric: tabular-nums; }
.kpi strong em { font-style: normal; font-size: .65em; color: var(--gris); }
.kpi-note { font-size: .75rem; color: var(--gris); }
.kpi-icone { flex-shrink: 0; width: 42px; height: 42px; border-radius: 12px; display: grid; place-items: center; font-size: 1.15rem; }
.kpi-icone.bleu { background: #eff4ff; color: var(--bleu); }
.kpi-icone.vert { background: var(--ok-fond); color: var(--ok); }
.kpi-icone.orange { background: var(--alerte-fond); color: var(--alerte); }
.kpi-icone.rouge { background: var(--danger-fond); color: var(--danger); }

/* Cartes */
.grille { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 1.5rem; }
.carte { background: #fff; border: 1px solid var(--trait); border-radius: 18px; padding: 1.4rem 1.5rem; margin-bottom: 1.5rem; }
.grille .carte { margin-bottom: 0; }
.carte.large { grid-column: 1 / -1; }
.carte-entete { display: flex; gap: .9rem; align-items: flex-start; margin-bottom: 1.2rem; }
.carte-entete > div:first-of-type { flex: 1; }
.carte-entete h3 { margin: 0; font-size: 1.05rem; font-weight: 700; }
.carte-entete p { margin: .15rem 0 0; font-size: .82rem; color: var(--gris); }
.entete-icone { width: 38px; height: 38px; flex-shrink: 0; display: grid; place-items: center; border-radius: 10px;
  background: #eff4ff; color: var(--bleu); }
.vide { padding: 1.5rem; text-align: center; color: var(--gris); background: #f8fafc; border-radius: 12px; font-size: .9rem; }
.note { margin: 1rem 0 0; font-size: .78rem; color: var(--gris); }

/* Décision */
.decision-alerte { border-color: #fedf89; background: linear-gradient(180deg, #fffdf5 0%, #fff 60%); }
.decision-alerte .entete-icone { background: var(--alerte-fond); color: var(--alerte); }
.decision-ok .entete-icone { background: var(--ok-fond); color: var(--ok); }
.decision-vide { display: flex; gap: .6rem; align-items: center; padding: 1rem 1.2rem; border-radius: 12px;
  background: var(--ok-fond); color: var(--ok); font-weight: 600; }
.decision-resume { display: grid; grid-template-columns: 240px minmax(0, 1fr); gap: 1.2rem; margin-bottom: 1.2rem; }
.decision-resume > div:first-child small { display: block; font-size: .75rem; color: var(--gris); font-weight: 600; }
.decision-resume > div:first-child strong { display: block; font-size: 1.6rem; font-weight: 800; color: var(--danger); }
.decision-resume > div:first-child span { font-size: .8rem; color: var(--gris); }
.decision-message { display: flex; gap: .8rem; padding: 1rem 1.2rem; border-radius: 12px; background: var(--alerte-fond);
  color: #7a2e0e; border: 1px solid #fedf89; }
.decision-message .bi { color: var(--alerte-vif); font-size: 1.2rem; }
.decision-message p { margin: 0; font-size: .9rem; line-height: 1.5; }

/* Tableau */
.tableau { width: 100%; border-collapse: collapse; font-size: .86rem; }
.tableau th { text-align: left; font-size: .72rem; text-transform: uppercase; letter-spacing: .04em; color: var(--gris);
  padding: .55rem .7rem; border-bottom: 1px solid var(--trait); }
.tableau td { padding: .65rem .7rem; border-bottom: 1px solid #f1f4f8; }
.num { text-align: right; font-variant-numeric: tabular-nums; white-space: nowrap; }
.tag { display: inline-block; padding: .15rem .55rem; border-radius: 999px; font-size: .72rem; font-weight: 700;
  background: var(--c-fond); color: var(--c); }
.impot-pastille { display: inline-block; min-width: 46px; text-align: center; padding: .15rem .5rem; border-radius: 6px;
  font-size: .72rem; font-weight: 800; color: var(--i); background: color-mix(in srgb, var(--i) 12%, #fff); }

/* Histogramme */
.legende { display: flex; gap: 1rem; font-size: .78rem; color: var(--gris); }
.puce { display: inline-block; width: 10px; height: 10px; border-radius: 3px; margin-right: .3rem; background: var(--c-vif); }
.p-du { background: #93b4f5; }
.p-verse { background: var(--ok-vif); }
.histogramme { display: grid; grid-template-columns: repeat(12, minmax(0, 1fr)); gap: .5rem; height: 220px; align-items: end; }
.colonne { display: flex; flex-direction: column; align-items: center; height: 100%; }
.barres { flex: 1; width: 100%; display: flex; justify-content: center; align-items: flex-end; gap: 3px;
  border-bottom: 1px solid var(--trait); }
.barre { width: 40%; max-width: 20px; min-height: 0; border-radius: 4px 4px 0 0; transition: height .5s ease; }
.b-du { background: #93b4f5; }
.b-verse { background: var(--ok-vif); }
.etiquette { margin-top: .4rem; font-size: .72rem; color: var(--gris); }

/* Par impôt */
.impots { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 1rem; }
.impot-ligne { display: flex; align-items: center; gap: .6rem; }
.impot-nom { flex: 1; font-size: .85rem; color: var(--gris); }
.jauge { height: 8px; border-radius: 99px; background: #f1f4f8; margin: .4rem 0 .3rem; overflow: hidden; }
.jauge div { height: 100%; border-radius: 99px; }
.impot-meta { display: flex; justify-content: space-between; gap: .5rem; flex-wrap: wrap; font-size: .76rem; }

/* Ponctualité */
.pile { display: flex; height: 18px; border-radius: 99px; overflow: hidden; background: #f1f4f8; }
.pile-seg { background: var(--c-vif); }
.pile-legende { list-style: none; margin: 1rem 0 0; padding: 0; display: grid; grid-template-columns: 1fr 1fr; gap: .5rem; font-size: .85rem; }
.pile-legende strong { margin-left: .25rem; }
.phrase-delai { margin: 1rem 0 0; padding: .7rem .9rem; border-radius: 10px; background: #f8fafc; font-size: .85rem; color: var(--neutre); }

/* Prévisions */
.total-prevu { text-align: right; }
.total-prevu small { display: block; font-size: .72rem; color: var(--gris); font-weight: 600; }
.total-prevu strong { font-size: 1.2rem; font-weight: 800; color: var(--navy); }
.previsions { display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); gap: 1rem; }
.prev-mois { border: 1px solid var(--trait); border-radius: 12px; padding: .8rem 1rem; }
.prev-titre { display: flex; justify-content: space-between; font-weight: 700; font-size: .9rem; margin-bottom: .5rem; }
.prev-titre small { color: var(--gris); font-weight: 600; }
.prev-mois ul { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: .45rem; }
.prev-mois li { display: grid; grid-template-columns: auto 1fr auto; gap: .1rem .6rem; align-items: center; font-size: .82rem; }
.prev-periode { font-weight: 600; }
.prev-date { grid-column: 2; grid-row: 2; font-size: .74rem; color: var(--gris); }
.prev-mois li strong, .prev-mois li > .gris { grid-column: 3; grid-row: 1 / span 2; }

@media (max-width: 992px) {
  .kpis { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .grille { grid-template-columns: 1fr; }
  .decision-resume { grid-template-columns: 1fr; }
}
@media (max-width: 576px) {
  .kpis { grid-template-columns: 1fr; }
  .entete { padding: 1.4rem 1.2rem; }
  .histogramme { gap: .2rem; }
}
</style>
