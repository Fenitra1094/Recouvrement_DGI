<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import ContribuableLayout from '@/layouts/ContribuableLayout.vue'
import api from '@/services/api'
import { useAuthStore } from '@/stores/auth'
import { formatDate, formatMontant, impot } from '@/utils/fiscal'

const auth = useAuthStore()

const profil = ref(null)
const chargement = ref(false)
const erreur = ref('')

onMounted(charger)

async function charger() {
  if (!auth.contribuableNif) return
  chargement.value = true
  erreur.value = ''
  try {
    const { data } = await api.get(`/contribuable/profil/${encodeURIComponent(auth.contribuableNif)}`)
    profil.value = data
  } catch (e) {
    erreur.value = 'Impossible de charger votre profil. Vérifiez que le serveur est démarré.'
  } finally {
    chargement.value = false
  }
}

const TONS_STATUT = { ACTIF: 'ok', SUSPENDU: 'alerte', CESSATION: 'danger' }
const tonStatut = computed(() => TONS_STATUT[profil.value?.statutCode] || 'neutre')

const PERIODICITES = { MENSUELLE: 'Mensuelle', ANNUELLE: 'Annuelle' }

// ---------- Changement de mot de passe ----------
const mdp = reactive({ ancien: '', nouveau: '', confirmation: '' })
const afficher = ref(false)
const envoi = ref(false)
const mdpErreur = ref('')
const mdpSucces = ref('')

const regles = computed(() => [
  { ok: mdp.nouveau.length >= 8, libelle: 'Au moins 8 caractères' },
  { ok: /[A-Za-z]/.test(mdp.nouveau) && /\d/.test(mdp.nouveau), libelle: 'Au moins une lettre et un chiffre' },
  { ok: !!mdp.nouveau && mdp.nouveau === mdp.confirmation, libelle: 'Confirmation identique' },
])
const formulaireValide = computed(() => mdp.ancien && regles.value.every((r) => r.ok))

async function changerMotDePasse() {
  mdpErreur.value = ''
  mdpSucces.value = ''
  if (!formulaireValide.value) return
  envoi.value = true
  try {
    await api.put(`/contribuable/profil/${encodeURIComponent(auth.contribuableNif)}/mot-de-passe`,
      { ancien: mdp.ancien, nouveau: mdp.nouveau })
    mdpSucces.value = 'Votre mot de passe a été modifié. Utilisez-le lors de votre prochaine connexion.'
    Object.assign(mdp, { ancien: '', nouveau: '', confirmation: '' })
  } catch (e) {
    mdpErreur.value = e.response?.data?.message || 'Le changement de mot de passe a échoué.'
  } finally {
    envoi.value = false
  }
}
</script>

<template>
  <ContribuableLayout>
    <div class="profil">
      <div v-if="erreur" class="message-erreur"><i class="bi bi-wifi-off"></i> {{ erreur }}</div>
      <div v-if="chargement && !profil" class="chargement">
        <span class="spinner-border spinner-border-sm"></span> Chargement de votre profil…
      </div>

      <template v-if="profil">
        <!-- ===== Identité ===== -->
        <header class="entete">
          <span class="avatar"><i class="bi bi-building"></i></span>
          <div class="entete-texte">
            <span class="eyebrow">ESPACE CONTRIBUABLE · MON PROFIL</span>
            <h1>{{ profil.raisonSociale }}</h1>
            <div class="entete-chips">
              <span><i class="bi bi-upc-scan"></i> NIF <strong class="mono">{{ profil.nif }}</strong></span>
              <span :class="['statut', 'ton-' + tonStatut]"><i class="bi bi-circle-fill"></i> {{ profil.statutLibelle || profil.statutCode }}</span>
            </div>
          </div>
        </header>

        <div class="avis">
          <i class="bi bi-shield-lock"></i>
          <p>
            Ces informations sont celles que la Direction Générale des Impôts détient sur vous.
            Elles ne sont <strong>pas modifiables en ligne</strong> : pour tout changement (adresse, téléphone, email,
            activité), présentez-vous à votre centre fiscal muni d'un justificatif.
          </p>
        </div>

        <div class="grille">
          <!-- Situation fiscale -->
          <section class="carte">
            <h3><i class="bi bi-bank"></i> Situation fiscale</h3>
            <dl class="fiche">
              <div><dt>Régime fiscal</dt><dd>{{ profil.regimeLibelle || '—' }} <span v-if="profil.regimeCode" class="code">{{ profil.regimeCode }}</span></dd></div>
              <div v-if="profil.regimeDescription"><dt>Description</dt><dd class="gris">{{ profil.regimeDescription }}</dd></div>
              <div><dt>Chiffre d'affaires annuel déclaré</dt><dd>{{ formatMontant(profil.chiffreAffairesAnnuel) }} Ar</dd></div>
              <div><dt>Statut du dossier</dt><dd>{{ profil.statutLibelle || '—' }}</dd></div>
            </dl>
          </section>

          <!-- Coordonnées -->
          <section class="carte">
            <h3><i class="bi bi-person-lines-fill"></i> Coordonnées</h3>
            <dl class="fiche">
              <div><dt>Email</dt><dd>{{ profil.email || '—' }}</dd></div>
              <div><dt>Téléphone</dt><dd>{{ profil.telephone || '—' }}</dd></div>
              <div><dt>Adresse</dt><dd>{{ profil.adresse || '—' }}</dd></div>
            </dl>
            <p class="note">
              <i class="bi bi-envelope-exclamation"></i>
              Vos relances sont envoyées à cette adresse email et restent toujours consultables dans « Relances ».
              Si elle n'est plus valable, signalez-le à votre centre fiscal.
            </p>
          </section>

          <!-- Centre fiscal -->
          <section class="carte">
            <h3><i class="bi bi-geo-alt"></i> Centre fiscal de rattachement</h3>
            <dl v-if="profil.centre" class="fiche">
              <div><dt>Centre</dt><dd>{{ profil.centre.nom }} <span class="code">{{ profil.centre.code }}</span></dd></div>
              <div v-if="profil.centre.type"><dt>Type</dt><dd>{{ profil.centre.type }}</dd></div>
              <div v-if="profil.centre.region"><dt>Région</dt><dd>{{ profil.centre.region }}</dd></div>
              <div><dt>Adresse</dt><dd>{{ profil.centre.adresse || '—' }}</dd></div>
            </dl>
            <p v-else class="gris">Aucun centre fiscal renseigné.</p>
          </section>

          <!-- Mot de passe -->
          <section class="carte">
            <h3><i class="bi bi-key"></i> Changer mon mot de passe</h3>
            <form @submit.prevent="changerMotDePasse" class="formulaire">
              <label>
                <span>Mot de passe actuel</span>
                <input :type="afficher ? 'text' : 'password'" v-model="mdp.ancien" autocomplete="current-password" />
              </label>
              <label>
                <span>Nouveau mot de passe</span>
                <input :type="afficher ? 'text' : 'password'" v-model="mdp.nouveau" autocomplete="new-password" />
              </label>
              <label>
                <span>Confirmer le nouveau mot de passe</span>
                <input :type="afficher ? 'text' : 'password'" v-model="mdp.confirmation" autocomplete="new-password" />
              </label>
              <label class="case">
                <input type="checkbox" v-model="afficher" /> Afficher les mots de passe
              </label>
              <ul class="regles">
                <li v-for="r in regles" :key="r.libelle" :class="{ ok: r.ok }">
                  <i :class="['bi', r.ok ? 'bi-check-circle-fill' : 'bi-circle']"></i> {{ r.libelle }}
                </li>
              </ul>
              <div v-if="mdpErreur" class="retour retour-erreur"><i class="bi bi-x-circle"></i> {{ mdpErreur }}</div>
              <div v-if="mdpSucces" class="retour retour-ok"><i class="bi bi-check2-circle"></i> {{ mdpSucces }}</div>
              <button type="submit" class="btn btn-primary fw-semibold" :disabled="!formulaireValide || envoi">
                <span v-if="envoi" class="spinner-border spinner-border-sm me-1"></span>
                Enregistrer le nouveau mot de passe
              </button>
            </form>
          </section>
        </div>

        <!-- Impôts obligatoires -->
        <section class="carte">
          <h3><i class="bi bi-list-check"></i> Mes impôts obligatoires</h3>
          <p class="gris petit">Les impôts que vous devez déclarer et payer, d'après votre assujettissement.</p>
          <div v-if="!profil.assujettissements.length" class="gris">Aucun assujettissement enregistré.</div>
          <div v-else class="table-responsive">
            <table class="tableau">
              <thead>
                <tr><th>Impôt</th><th>Périodicité</th><th>Date limite de paiement</th><th>Depuis le</th><th>État</th></tr>
              </thead>
              <tbody>
                <tr v-for="a in profil.assujettissements" :key="`${a.code}-${a.dateDebut}`">
                  <td>
                    <span class="impot-pastille" :style="{ '--i': impot(a.code).couleur }">{{ a.code }}</span>
                    {{ a.libelle }}
                  </td>
                  <td>{{ PERIODICITES[a.periodicite] || a.periodicite }}</td>
                  <td>{{ a.echeance || '—' }}</td>
                  <td>{{ formatDate(a.dateDebut) }}</td>
                  <td>
                    <span v-if="a.etat === 'EN_COURS'" class="tag ton-ok">
                      En cours{{ a.dateFin ? " jusqu'au " + formatDate(a.dateFin) : '' }}
                    </span>
                    <span v-else-if="a.etat === 'A_VENIR'" class="tag ton-alerte">À partir du {{ formatDate(a.dateDebut) }}</span>
                    <span v-else class="tag ton-neutre">Terminé {{ a.dateFin ? 'le ' + formatDate(a.dateFin) : '' }}</span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>
      </template>
    </div>
  </ContribuableLayout>
</template>

<style scoped>
.profil {
  --encre: #1e293b; --gris: #64748b; --trait: #e6eaf0; --bleu: #2563eb;
  --ok: #067647; --ok-fond: #ecfdf3; --ok-vif: #12b76a;
  --alerte: #b54708; --alerte-fond: #fffaeb; --alerte-vif: #f79009;
  --danger: #b42318; --danger-fond: #fef3f2; --danger-vif: #f04438;
  --neutre: #475467; --neutre-fond: #f2f4f7; --neutre-vif: #98a2b3;
  color: var(--encre);
}
.ton-ok { --c: var(--ok); --c-fond: var(--ok-fond); --c-vif: var(--ok-vif); }
.ton-alerte { --c: var(--alerte); --c-fond: var(--alerte-fond); --c-vif: var(--alerte-vif); }
.ton-danger { --c: var(--danger); --c-fond: var(--danger-fond); --c-vif: var(--danger-vif); }
.ton-neutre { --c: var(--neutre); --c-fond: var(--neutre-fond); --c-vif: var(--neutre-vif); }
.gris { color: var(--gris); }
.petit { font-size: .85rem; margin-top: -.5rem; }
.mono { font-family: ui-monospace, Consolas, monospace; }
.message-erreur, .chargement { padding: 1rem 1.25rem; border-radius: 12px; margin-bottom: 1.5rem; }
.message-erreur { background: var(--alerte-fond); color: var(--alerte); }
.chargement { text-align: center; color: var(--gris); }

.entete { display: flex; align-items: center; gap: 1.4rem; padding: 1.75rem 2rem; margin-bottom: 1rem; border-radius: 20px;
  color: #fff; background: radial-gradient(ellipse at 30% 0%, #0f3f7f 0%, #0a2a55 50%, #06152f 100%); }
.avatar { width: 72px; height: 72px; flex-shrink: 0; display: grid; place-items: center; border-radius: 18px;
  font-size: 2rem; background: rgba(255, 255, 255, .1); border: 1px solid rgba(156, 196, 255, .3); }
.entete-texte { min-width: 0; }
.eyebrow { display: inline-block; padding: 4px 12px; border: 1px solid rgba(156, 196, 255, .4); border-radius: 999px;
  font-size: 11px; font-weight: 700; letter-spacing: 2px; color: #9cc4ff; }
.entete h1 { margin: .6rem 0 .5rem; font-size: 1.7rem; font-weight: 700; overflow-wrap: anywhere; }
.entete-chips { display: flex; flex-wrap: wrap; gap: .6rem; }
.entete-chips > span { display: inline-flex; align-items: center; gap: .4rem; padding: .35rem .8rem; border-radius: 999px;
  font-size: .8rem; background: rgba(255, 255, 255, .08); border: 1px solid rgba(156, 196, 255, .22); }
.statut .bi { font-size: .55rem; color: var(--c-vif); }

.avis { display: flex; gap: .8rem; padding: 1rem 1.2rem; margin-bottom: 1.5rem; border-radius: 14px;
  background: #eff4ff; border: 1px solid #c7d7fe; color: #1e3a8a; }
.avis .bi { font-size: 1.3rem; }
.avis p { margin: 0; font-size: .9rem; line-height: 1.5; }

.grille { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 1.5rem; margin-bottom: 1.5rem; }
.carte { background: #fff; border: 1px solid var(--trait); border-radius: 18px; padding: 1.4rem 1.5rem; }
.carte h3 { font-size: 1.02rem; font-weight: 700; margin: 0 0 1rem; display: flex; align-items: center; gap: .5rem; }
.carte h3 .bi { color: var(--bleu); }
.fiche { margin: 0; display: flex; flex-direction: column; gap: .75rem; }
.fiche dt { font-size: .74rem; font-weight: 600; color: var(--gris); }
.fiche dd { margin: 0; font-weight: 600; overflow-wrap: anywhere; }
.code { margin-left: .4rem; padding: .05rem .45rem; border-radius: 6px; background: #f1f4f8; font-size: .72rem; color: var(--gris); }
.note { margin: 1rem 0 0; font-size: .8rem; color: var(--gris); }

.formulaire { display: flex; flex-direction: column; gap: .8rem; }
.formulaire label { display: flex; flex-direction: column; gap: .3rem; font-size: .8rem; font-weight: 600; color: var(--gris); }
.formulaire input:not([type='checkbox']) { padding: .55rem .75rem; border: 1px solid #d0d5dd; border-radius: 10px; font-size: .95rem; }
.formulaire input:focus { outline: 2px solid #c7d7fe; border-color: var(--bleu); }
.formulaire .case { flex-direction: row; align-items: center; gap: .5rem; font-weight: 500; }
.regles { list-style: none; margin: 0; padding: 0; font-size: .8rem; color: var(--gris); display: flex; flex-direction: column; gap: .2rem; }
.regles li.ok { color: var(--ok); }
.retour { padding: .6rem .8rem; border-radius: 10px; font-size: .85rem; }
.retour-erreur { background: var(--danger-fond); color: var(--danger); }
.retour-ok { background: var(--ok-fond); color: var(--ok); }

.tableau { width: 100%; border-collapse: collapse; font-size: .88rem; }
.tableau th { text-align: left; font-size: .72rem; text-transform: uppercase; letter-spacing: .04em; color: var(--gris);
  padding: .55rem .7rem; border-bottom: 1px solid var(--trait); }
.tableau td { padding: .65rem .7rem; border-bottom: 1px solid #f1f4f8; }
.tag { display: inline-block; padding: .15rem .55rem; border-radius: 999px; font-size: .72rem; font-weight: 700;
  background: var(--c-fond); color: var(--c); }
.impot-pastille { display: inline-block; min-width: 46px; text-align: center; padding: .15rem .5rem; margin-right: .4rem;
  border-radius: 6px; font-size: .72rem; font-weight: 800; color: var(--i); background: color-mix(in srgb, var(--i) 12%, #fff); }

@media (max-width: 992px) { .grille { grid-template-columns: 1fr; } }
@media (max-width: 576px) { .entete { flex-direction: column; align-items: flex-start; padding: 1.4rem 1.2rem; } }
</style>
