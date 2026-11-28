<script setup>
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import ContribuableLayout from '@/layouts/ContribuableLayout.vue'
import api from '@/services/api'
import { useAuthStore } from '@/stores/auth'
import { formatMontant, impot } from '@/utils/fiscal'

const auth = useAuthStore()

// Valeurs lues dans la configuration du serveur (taux, délais, dates limites) : l'aide reste juste
// si la DGI modifie un paramètre.
const params = ref(null)
const centre = ref(null)
const erreur = ref('')

onMounted(async () => {
  try {
    const [p, profil] = await Promise.all([
      api.get('/contribuable/aide/parametres'),
      auth.contribuableNif
        ? api.get(`/contribuable/profil/${encodeURIComponent(auth.contribuableNif)}`).catch(() => null)
        : Promise.resolve(null),
    ])
    params.value = p.data
    centre.value = profil?.data?.centre || null
  } catch (e) {
    erreur.value = "Certaines valeurs (taux, délais) n'ont pas pu être chargées depuis le serveur."
  }
})

const tauxPct = computed(() => (params.value ? Number(params.value.tauxPenaliteMensuel) * 100 : null))
const tauxTexte = computed(() => (tauxPct.value === null ? '…' : `${tauxPct.value.toLocaleString('fr-FR')} %`))
const exemplePrincipal = 1000000
const exemplePenaliteMois = computed(() => (tauxPct.value === null ? null : (exemplePrincipal * tauxPct.value) / 100))

const recherche = ref('')
const ouverte = ref('declarer')

const SECTIONS = [
  { cle: 'declarer', icone: 'bi-file-earmark-plus', titre: 'Comment déclarer en ligne ?', motsCles: 'déclaration déposer formulaire simulation' },
  { cle: 'payer', icone: 'bi-cash-coin', titre: 'Comment payer ?', motsCles: 'paiement bordereau guichet banque chèque espèces virement' },
  { cle: 'calendrier', icone: 'bi-calendar-event', titre: 'Quand déclarer et payer ?', motsCles: 'date limite calendrier échéance mensuel annuel' },
  { cle: 'penalites', icone: 'bi-graph-up-arrow', titre: 'Comment sont calculées les pénalités ?', motsCles: 'pénalité retard taux intérêt' },
  { cle: 'statuts', icone: 'bi-traffic-light', titre: 'Que signifient les statuts du tableau de bord ?', motsCles: 'statut retard à jour échéance proche non déclarée' },
  { cle: 'relances', icone: 'bi-envelope-exclamation', titre: 'Pourquoi ai-je reçu une relance ?', motsCles: 'relance mise en demeure email notification' },
  { cle: 'compte', icone: 'bi-person-gear', titre: 'Mon compte et mes informations', motsCles: 'mot de passe adresse email téléphone profil modifier' },
  { cle: 'glossaire', icone: 'bi-book', titre: 'Glossaire', motsCles: 'nif bv ca régime assujettissement définition' },
]

function normaliser(s) {
  return s.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase()
}
const sectionsVisibles = computed(() => {
  const q = normaliser(recherche.value.trim())
  if (!q) return SECTIONS
  return SECTIONS.filter((s) => normaliser(`${s.titre} ${s.motsCles}`).includes(q))
})

function basculer(cle) {
  ouverte.value = ouverte.value === cle ? '' : cle
}
</script>

<template>
  <ContribuableLayout>
    <div class="aide">
      <header class="entete">
        <span class="eyebrow">ESPACE CONTRIBUABLE · AIDE</span>
        <h1>Comment pouvons-nous vous aider ?</h1>
        <p>Les réponses aux questions les plus fréquentes sur la déclaration, le paiement et les relances.</p>
        <div class="recherche">
          <i class="bi bi-search"></i>
          <input type="search" v-model="recherche" placeholder="Rechercher : pénalité, bordereau, mot de passe…" />
        </div>
      </header>

      <div v-if="erreur" class="message-erreur"><i class="bi bi-info-circle"></i> {{ erreur }}</div>

      <div class="disposition">
        <!-- ===== Questions ===== -->
        <div class="questions">
          <div v-if="!sectionsVisibles.length" class="vide">
            Aucune rubrique ne correspond à « {{ recherche }} ». Contactez votre centre fiscal.
          </div>

          <section v-for="s in sectionsVisibles" :key="s.cle" :class="['question', { ouverte: ouverte === s.cle || recherche }]">
            <button type="button" class="question-titre" @click="basculer(s.cle)">
              <span class="q-icone"><i :class="['bi', s.icone]"></i></span>
              <span>{{ s.titre }}</span>
              <i class="bi bi-chevron-down chevron"></i>
            </button>

            <div v-if="ouverte === s.cle || recherche" class="reponse">
              <!-- Déclarer -->
              <template v-if="s.cle === 'declarer'">
                <ol class="etapes">
                  <li>Ouvrez <RouterLink to="/contribuable/declarer">Déclarations</RouterLink> et choisissez l'impôt à déclarer.</li>
                  <li>Choisissez la période : un mois terminé pour la TVA et l'IRSA, un exercice terminé pour l'IS et l'IR.</li>
                  <li>Saisissez la base demandée (chiffre d'affaires, revenu ou salaires). L'impôt est calculé automatiquement.</li>
                  <li>Vérifiez la simulation, puis validez la déclaration.</li>
                  <li>Téléchargez le <strong>bordereau de versement</strong> : il sert à payer.</li>
                </ol>
                <p class="astuce"><i class="bi bi-lightbulb"></i> Une même période ne peut être déclarée qu'une seule fois. En cas d'erreur, adressez-vous à votre centre fiscal.</p>
              </template>

              <!-- Payer -->
              <template v-else-if="s.cle === 'payer'">
                <p>Chaque paiement se fait à l'aide du <strong>bordereau de versement</strong> (référence BV-…) obtenu après la déclaration.</p>
                <ul class="liste">
                  <li><i class="bi bi-shop"></i> <strong>Au guichet</strong> de votre centre fiscal, en espèces ou par chèque, en présentant le bordereau. Un chèque n'est considéré comme payé qu'une fois encaissé par la banque.</li>
                  <li><i class="bi bi-bank"></i> <strong>Par virement bancaire</strong>, en indiquant la référence du bordereau : le paiement est enregistré quand la banque transmet son relevé à la DGI.</li>
                </ul>
                <p>
                  Un bordereau est valable <strong>{{ params ? params.validiteBordereauJours + ' jours' : '…' }}</strong> au maximum.
                  Il expire plus tôt si la pénalité augmente entre-temps, pour que son montant reste toujours exact.
                  Un bordereau expiré est remplacé par un nouveau, au montant du jour.
                </p>
                <p class="astuce"><i class="bi bi-lightbulb"></i> Les versements règlent d'abord les pénalités, puis l'impôt lui-même.</p>
              </template>

              <!-- Calendrier -->
              <template v-else-if="s.cle === 'calendrier'">
                <p>Chaque impôt a sa propre date limite de paiement :</p>
                <table v-if="params" class="tableau">
                  <thead><tr><th>Impôt</th><th>Périodicité</th><th>Date limite</th></tr></thead>
                  <tbody>
                    <tr v-for="i in params.impots" :key="i.code">
                      <td><span class="impot-pastille" :style="{ '--i': impot(i.code).couleur }">{{ i.code }}</span> {{ i.libelle }}</td>
                      <td>{{ i.periodicite === 'MENSUELLE' ? 'Chaque mois' : 'Chaque année' }}</td>
                      <td>{{ i.echeance || '—' }}</td>
                    </tr>
                  </tbody>
                </table>
                <p class="astuce"><i class="bi bi-lightbulb"></i> Vos prochaines échéances et une estimation des montants sont dans <RouterLink to="/contribuable/statistiques">Statistiques</RouterLink>.</p>
              </template>

              <!-- Pénalités -->
              <template v-else-if="s.cle === 'penalites'">
                <p>
                  Tout impôt non payé à la date limite entraîne une pénalité de <strong>{{ tauxTexte }} du montant de l'impôt
                  par mois de retard</strong>.
                  <template v-if="params">
                    {{ params.moisEntames
                      ? 'Chaque mois commencé compte en entier : un seul jour de retard compte déjà pour un mois.'
                      : 'Seuls les mois complets (30 jours) de retard sont comptés.' }}
                  </template>
                </p>
                <div v-if="exemplePenaliteMois !== null" class="exemple">
                  <strong>Exemple :</strong> un impôt de {{ formatMontant(exemplePrincipal) }} Ar payé avec 2 mois de retard
                  coûte {{ formatMontant(exemplePrincipal) }} + 2 × {{ formatMontant(exemplePenaliteMois) }}
                  = <strong>{{ formatMontant(exemplePrincipal + 2 * exemplePenaliteMois) }} Ar</strong>.
                </div>
                <p class="astuce"><i class="bi bi-lightbulb"></i> La page <RouterLink to="/contribuable/statistiques">Statistiques</RouterLink> indique de combien vos pénalités augmenteront et à quelle date si vous ne payez pas.</p>
              </template>

              <!-- Statuts -->
              <template v-else-if="s.cle === 'statuts'">
                <dl class="statuts">
                  <div><dt><span class="tag ton-ok">À jour</span></dt><dd>Aucune obligation en retard. Rien à faire.</dd></div>
                  <div><dt><span class="tag ton-neutre">À échoir</span></dt><dd>Un impôt déclaré dont la date limite n'est pas encore proche.</dd></div>
                  <div><dt><span class="tag ton-alerte">Échéance proche</span></dt><dd>La date limite tombe dans les 7 prochains jours : payez maintenant pour éviter la pénalité.</dd></div>
                  <div><dt><span class="tag ton-danger">En retard</span></dt><dd>La date limite est dépassée : la pénalité court chaque mois jusqu'au paiement complet.</dd></div>
                  <div><dt><span class="tag ton-danger">Non déclarée</span></dt><dd>Une période que vous deviez déclarer et qui ne l'a pas été. Déclarez-la au plus vite.</dd></div>
                  <div><dt><span class="tag ton-neutre">Chèque en cours d'encaissement</span></dt><dd>Votre chèque a été remis au guichet. Les pénalités sont arrêtées à la date de remise en attendant la banque.</dd></div>
                </dl>
              </template>

              <!-- Relances -->
              <template v-else-if="s.cle === 'relances'">
                <p>Quand une obligation n'est pas réglée après sa date limite, une relance vous est envoyée automatiquement, par email et dans la rubrique <RouterLink to="/contribuable/notifications">Relances</RouterLink>.</p>
                <ol class="escalade">
                  <li><span>1</span> <div><strong>Première relance</strong><small>Rappel de l'obligation et du montant dû.</small></div></li>
                  <li><span>2</span> <div><strong>Deuxième relance</strong><small>Nouveau rappel, pénalités à jour.</small></div></li>
                  <li class="grave"><span>3</span>
                    <div><strong>Mise en demeure</strong>
                      <small>Après {{ params ? params.miseEnDemeureApres : '…' }} relance(s) restée(s) sans effet. L'administration peut ensuite engager des mesures de recouvrement forcé.</small>
                    </div>
                  </li>
                </ol>
                <p class="astuce"><i class="bi bi-lightbulb"></i> Une relance s'arrête dès que l'obligation est entièrement réglée. Plus vous régularisez tôt, moins cela vous coûte.</p>
              </template>

              <!-- Compte -->
              <template v-else-if="s.cle === 'compte'">
                <ul class="liste">
                  <li><i class="bi bi-key"></i> <strong>Mot de passe</strong> : modifiable à tout moment dans <RouterLink to="/contribuable/profil">Mon profil</RouterLink>.</li>
                  <li><i class="bi bi-person-lines-fill"></i> <strong>Adresse, téléphone, email</strong> : ils ne se modifient pas en ligne. Présentez-vous à votre centre fiscal avec un justificatif.</li>
                  <li><i class="bi bi-envelope"></i> Si votre email n'est plus valable, vos relances restent visibles dans l'espace, mais signalez-le pour continuer à les recevoir.</li>
                </ul>
              </template>

              <!-- Glossaire -->
              <template v-else-if="s.cle === 'glossaire'">
                <dl class="glossaire">
                  <div><dt>NIF</dt><dd>Numéro d'Identification Fiscale : votre identifiant unique auprès de la DGI.</dd></div>
                  <div><dt>Bordereau de versement (BV)</dt><dd>Document qui indique le montant à payer pour une déclaration ; il porte une référence et une date de validité.</dd></div>
                  <div><dt>Assujettissement</dt><dd>La liste des impôts que vous êtes tenu de déclarer et de payer (visible dans Mon profil).</dd></div>
                  <div><dt>Régime fiscal</dt><dd>Mode d'imposition fixé selon votre chiffre d'affaires : Impôt Synthétique (IS) ou Impôt sur les Revenus (IR).</dd></div>
                  <div><dt>Principal</dt><dd>Le montant de l'impôt lui-même, sans les pénalités.</dd></div>
                  <div><dt>Pénalité de retard</dt><dd>Montant ajouté chaque mois de retard après la date limite.</dd></div>
                  <div><dt>Mise en demeure</dt><dd>Dernier avertissement avant des mesures de recouvrement forcé.</dd></div>
                </dl>
              </template>
            </div>
          </section>
        </div>

        <!-- ===== Contact ===== -->
        <aside class="contact">
          <h3><i class="bi bi-headset"></i> Besoin d'un agent ?</h3>
          <p>Pour toute question non traitée ici, présentez-vous à votre centre fiscal.</p>
          <div v-if="centre" class="centre">
            <strong>{{ centre.nom }}</strong>
            <span v-if="centre.adresse"><i class="bi bi-geo-alt"></i> {{ centre.adresse }}</span>
            <span v-if="centre.region"><i class="bi bi-map"></i> {{ centre.region }}</span>
          </div>
          <p class="gris">Munissez-vous de votre NIF et, s'il s'agit d'un paiement, de votre bordereau.</p>
          <div class="raccourcis">
            <RouterLink to="/contribuable/declarer"><i class="bi bi-file-earmark-plus"></i> Déclarer</RouterLink>
            <RouterLink to="/contribuable/statistiques"><i class="bi bi-bar-chart"></i> Statistiques</RouterLink>
            <RouterLink to="/contribuable/profil"><i class="bi bi-person"></i> Mon profil</RouterLink>
          </div>
        </aside>
      </div>
    </div>
  </ContribuableLayout>
</template>

<style scoped>
.aide {
  --encre: #1e293b; --gris: #64748b; --trait: #e6eaf0; --bleu: #2563eb;
  --ok: #067647; --ok-fond: #ecfdf3; --alerte: #b54708; --alerte-fond: #fffaeb;
  --danger: #b42318; --danger-fond: #fef3f2; --neutre: #475467; --neutre-fond: #f2f4f7;
  color: var(--encre);
}
.ton-ok { --c: var(--ok); --c-fond: var(--ok-fond); }
.ton-alerte { --c: var(--alerte); --c-fond: var(--alerte-fond); }
.ton-danger { --c: var(--danger); --c-fond: var(--danger-fond); }
.ton-neutre { --c: var(--neutre); --c-fond: var(--neutre-fond); }
.gris { color: var(--gris); font-size: .85rem; }
.message-erreur { padding: .8rem 1rem; border-radius: 12px; margin-bottom: 1rem; background: var(--alerte-fond); color: var(--alerte); }

.entete { padding: 2rem; margin-bottom: 1.5rem; border-radius: 20px; color: #fff; text-align: center;
  background: radial-gradient(ellipse at 50% 0%, #0f3f7f 0%, #0a2a55 50%, #06152f 100%); }
.eyebrow { display: inline-block; padding: 4px 12px; border: 1px solid rgba(156, 196, 255, .4); border-radius: 999px;
  font-size: 11px; font-weight: 700; letter-spacing: 2px; color: #9cc4ff; }
.entete h1 { margin: .8rem 0 .4rem; font-size: 1.8rem; font-weight: 700; }
.entete p { margin: 0 auto 1.2rem; color: #b8cdea; max-width: 560px; }
.recherche { position: relative; max-width: 520px; margin: 0 auto; }
.recherche .bi { position: absolute; left: 1rem; top: 50%; transform: translateY(-50%); color: var(--gris); }
.recherche input { width: 100%; padding: .75rem 1rem .75rem 2.6rem; border-radius: 999px; border: none; font-size: .95rem; }

.disposition { display: grid; grid-template-columns: minmax(0, 1fr) 300px; gap: 1.5rem; align-items: start; }
.questions { display: flex; flex-direction: column; gap: .75rem; }
.vide { padding: 1.5rem; text-align: center; color: var(--gris); background: #fff; border-radius: 14px; border: 1px solid var(--trait); }

.question { background: #fff; border: 1px solid var(--trait); border-radius: 14px; overflow: hidden; }
.question.ouverte { border-color: #c7d7fe; box-shadow: 0 6px 18px -12px rgba(37, 99, 235, .45); }
.question-titre { width: 100%; display: flex; align-items: center; gap: .8rem; padding: 1rem 1.2rem; border: none;
  background: none; text-align: left; font-weight: 700; font-size: .98rem; color: var(--encre); }
.question-titre > span:nth-child(2) { flex: 1; }
.q-icone { width: 34px; height: 34px; flex-shrink: 0; display: grid; place-items: center; border-radius: 10px; background: #eff4ff; color: var(--bleu); }
.chevron { color: var(--gris); transition: transform .2s; }
.ouverte .chevron { transform: rotate(180deg); }
.reponse { padding: 0 1.2rem 1.2rem 4rem; font-size: .9rem; line-height: 1.6; }
.reponse p { margin: 0 0 .7rem; }

.etapes { padding-left: 1.2rem; margin: 0 0 .7rem; }
.etapes li { margin-bottom: .35rem; }
.liste { list-style: none; padding: 0; margin: 0 0 .7rem; display: flex; flex-direction: column; gap: .6rem; }
.liste .bi { color: var(--bleu); margin-right: .3rem; }
.astuce { padding: .6rem .85rem; border-radius: 10px; background: #f8fafc; color: var(--neutre); font-size: .85rem; }
.astuce .bi { color: #f79009; margin-right: .3rem; }
.exemple { padding: .8rem 1rem; border-radius: 10px; background: #eff4ff; border: 1px solid #c7d7fe; margin-bottom: .7rem; }

.tableau { width: 100%; border-collapse: collapse; font-size: .86rem; margin-bottom: .7rem; }
.tableau th { text-align: left; font-size: .72rem; text-transform: uppercase; letter-spacing: .04em; color: var(--gris);
  padding: .45rem .6rem; border-bottom: 1px solid var(--trait); }
.tableau td { padding: .55rem .6rem; border-bottom: 1px solid #f1f4f8; }
.impot-pastille { display: inline-block; min-width: 46px; text-align: center; padding: .1rem .45rem; margin-right: .3rem;
  border-radius: 6px; font-size: .72rem; font-weight: 800; color: var(--i); background: color-mix(in srgb, var(--i) 12%, #fff); }
.tag { display: inline-block; padding: .15rem .6rem; border-radius: 999px; font-size: .74rem; font-weight: 700;
  background: var(--c-fond); color: var(--c); white-space: nowrap; }

.statuts, .glossaire { margin: 0; display: flex; flex-direction: column; gap: .6rem; }
.statuts div, .glossaire div { display: grid; grid-template-columns: 200px minmax(0, 1fr); gap: .8rem; align-items: baseline; }
.statuts dd, .glossaire dd { margin: 0; }
.glossaire dt { font-weight: 700; }

.escalade { list-style: none; padding: 0; margin: 0 0 .8rem; display: flex; flex-direction: column; gap: .6rem; }
.escalade li { display: flex; gap: .8rem; align-items: flex-start; }
.escalade li > span { width: 28px; height: 28px; flex-shrink: 0; display: grid; place-items: center; border-radius: 50%;
  background: var(--alerte-fond); color: var(--alerte); font-weight: 800; font-size: .85rem; }
.escalade li.grave > span { background: var(--danger-fond); color: var(--danger); }
.escalade small { display: block; color: var(--gris); }

.contact { position: sticky; top: 1rem; background: #fff; border: 1px solid var(--trait); border-radius: 16px; padding: 1.3rem; }
.contact h3 { font-size: 1rem; font-weight: 700; display: flex; gap: .5rem; align-items: center; }
.contact h3 .bi { color: var(--bleu); }
.contact p { font-size: .86rem; }
.centre { display: flex; flex-direction: column; gap: .3rem; padding: .85rem 1rem; margin-bottom: .8rem; border-radius: 12px;
  background: #f8fafc; font-size: .86rem; }
.centre .bi { color: var(--gris); margin-right: .25rem; }
.raccourcis { display: flex; flex-direction: column; gap: .4rem; }
.raccourcis a { padding: .55rem .8rem; border-radius: 10px; border: 1px solid var(--trait); text-decoration: none;
  color: var(--encre); font-size: .86rem; font-weight: 600; }
.raccourcis a:hover { background: #eff4ff; border-color: #c7d7fe; }
.raccourcis .bi { color: var(--bleu); margin-right: .4rem; }

@media (max-width: 992px) {
  .disposition { grid-template-columns: 1fr; }
  .contact { position: static; }
}
@media (max-width: 576px) {
  .reponse { padding-left: 1.2rem; }
  .statuts div, .glossaire div { grid-template-columns: 1fr; gap: .2rem; }
  .entete { padding: 1.5rem 1rem; }
}
</style>
