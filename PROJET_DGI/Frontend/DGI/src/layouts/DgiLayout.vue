<template>
  <div class="dgi">
    <!-- ===================== Barre latérale ===================== -->
    <aside :class="['lateral', { ouverte: menuOuvert }]">
      <div class="marque">
        <span class="embleme"><i class="bi bi-bank2"></i></span>
        <div>
          <strong>HETRA-RINDRA</strong>
          <small>Direction Générale des Impôts</small>
        </div>
      </div>
      <!-- Liseré aux couleurs nationales -->
      <div class="lisere" aria-hidden="true"><span></span><span></span><span></span></div>

      <nav class="navigation" @click="menuOuvert = false">
        <template v-for="groupe in groupesVisibles" :key="groupe.titre">
          <div class="groupe-titre">{{ groupe.titre }}</div>
          <router-link v-for="l in groupe.liens" :key="l.to" :to="l.to" class="lien" active-class="actif">
            <i :class="['bi', l.icone]"></i>
            <span>{{ l.libelle }}</span>
          </router-link>
        </template>
      </nav>

      <div class="compte">
        <span class="avatar">{{ initiales }}</span>
        <div class="compte-texte">
          <strong>{{ auth.user?.nomComplet || 'Agent' }}</strong>
          <small>{{ roleActuel === 'CHEF_CENTRE' ? 'Chef de centre' : 'Agent' }} · {{ auth.user?.matricule }}</small>
        </div>
        <button class="deconnexion" title="Déconnexion" @click="deconnexion">
          <i class="bi bi-box-arrow-right"></i>
        </button>
      </div>
    </aside>
    <div v-if="menuOuvert" class="voile" @click="menuOuvert = false"></div>

    <!-- ===================== Contenu ===================== -->
    <div class="principal">
      <header class="haut">
        <button class="burger" aria-label="Menu" @click="menuOuvert = !menuOuvert">
          <i class="bi bi-list"></i>
        </button>
        <div class="fil">
          <span>{{ pageCourante.groupe }}</span>
          <i class="bi bi-chevron-right"></i>
          <strong>{{ pageCourante.libelle }}</strong>
        </div>

        <div class="haut-droite">
          <div class="centre-puce" :title="auth.user?.centreFiscal">
            <i class="bi bi-building"></i>
            <span>{{ auth.user?.centreFiscal || 'Centre fiscal' }}</span>
          </div>
          <span :class="['role', roleActuel === 'CHEF_CENTRE' ? 'chef' : '']">
            <i :class="['bi', roleActuel === 'CHEF_CENTRE' ? 'bi-star-fill' : 'bi-person-fill']"></i>
            {{ roleActuel === 'CHEF_CENTRE' ? 'Chef de centre' : 'Agent' }}
          </span>
        </div>
      </header>

      <main class="contenu">
        <slot :role="roleActuel"></slot>
      </main>
    </div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { toucherSession } from '@/services/session'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

// Rôle réel du compte connecté (lu dans la session ; le serveur le revérifie à chaque requête)
const roleActuel = computed(() => auth.role || 'AGENT')

// ---------- Session : activité et expiration ----------
let dernierToucher = 0
function activite() {
  const maintenant = Date.now()
  if (maintenant - dernierToucher > 30000) { // au plus une écriture toutes les 30 s
    dernierToucher = maintenant
    toucherSession()
  }
}
let minuterie = null
onMounted(() => {
  ;['click', 'keydown', 'scroll'].forEach((e) => window.addEventListener(e, activite, { passive: true }))
  minuterie = setInterval(() => {
    if (!auth.verifierSession()) router.push({ path: '/login', query: { expiree: 1 } })
  }, 60000)
})
onBeforeUnmount(() => {
  ;['click', 'keydown', 'scroll'].forEach((e) => window.removeEventListener(e, activite))
  clearInterval(minuterie)
})

const menuOuvert = ref(false)

// roles : absent = tout le monde
const GROUPES = [
  { titre: 'Pilotage', liens: [
    { to: '/dgi/dashboard', libelle: 'Tableau de bord', icone: 'bi-grid-1x2' },
  ] },
  { titre: 'Contribuables', liens: [
    { to: '/dgi/contribuables', libelle: 'Contribuables', icone: 'bi-person-vcard' },
    { to: '/dgi/regimes', libelle: 'Régime & assujettissements', icone: 'bi-diagram-3', roles: ['CHEF_CENTRE'] },
  ] },
  { titre: 'Recouvrement', liens: [
    { to: '/dgi/relances', libelle: 'Relances automatiques', icone: 'bi-send' },
    { to: '/dgi/dossiers-a-poursuivre', libelle: 'Dossiers à poursuivre', icone: 'bi-exclamation-octagon', roles: ['CHEF_CENTRE'] },
    { to: '/dgi/atd', libelle: 'Saisies ATD', icone: 'bi-shield-lock', roles: ['CHEF_CENTRE'] },
  ] },
  { titre: 'Guichet', liens: [
    { to: '/dgi/paiements-especes', libelle: 'Déclaration & caisse', icone: 'bi-cash-stack', roles: ['AGENT'] },
    { to: '/dgi/import-banque', libelle: 'Import fichier banque', icone: 'bi-file-earmark-spreadsheet', roles: ['CHEF_CENTRE'] },
  ] },
]
const groupesVisibles = computed(() =>
  GROUPES.map((g) => ({ ...g, liens: g.liens.filter((l) => !l.roles || l.roles.includes(roleActuel.value)) }))
    .filter((g) => g.liens.length))

// Fil d'Ariane : groupe et page de la route courante
const pageCourante = computed(() => {
  for (const g of GROUPES) {
    const l = g.liens.find((x) => route.path === x.to || route.path.startsWith(x.to + '/'))
    if (l) return { groupe: g.titre, libelle: l.libelle }
  }
  return { groupe: 'Espace DGI', libelle: '' }
})

const initiales = computed(() =>
  (auth.user?.nomComplet || 'A').split(/\s+/).filter(Boolean).slice(0, 2).map((m) => m[0]).join('').toUpperCase())

function deconnexion() {
  auth.logout()
  router.push('/login')
}
</script>

<style scoped>
.dgi {
  --nuit: #0b1f3a;
  --nuit-2: #10294b;
  --or: #d6a73a;
  --texte-lat: #c3cfdf;
  --texte-lat-2: #7f93b0;
  display: flex; min-height: 100vh; background: #f3f5f8;
}

/* ===== Barre latérale ===== */
.lateral {
  position: sticky; top: 0; height: 100vh; width: 260px; flex-shrink: 0;
  display: flex; flex-direction: column;
  background: linear-gradient(180deg, var(--nuit) 0%, var(--nuit-2) 100%);
  color: var(--texte-lat);
}
.marque { display: flex; align-items: center; gap: .8rem; padding: 1.35rem 1.3rem 1.1rem; }
.embleme { width: 42px; height: 42px; display: grid; place-items: center; border-radius: 11px;
  background: linear-gradient(145deg, #e3b955, #b8862a); color: var(--nuit); font-size: 1.2rem;
  box-shadow: 0 4px 12px rgba(214, 167, 58, .25); }
.marque strong { display: block; color: #fff; font-family: 'Source Serif 4', Georgia, serif; font-size: 1.08rem;
  letter-spacing: .06em; font-weight: 700; }
.marque small { color: var(--texte-lat-2); font-size: .72rem; }
.lisere { display: flex; height: 3px; margin: 0 1.3rem .6rem; border-radius: 3px; overflow: hidden; opacity: .9; }
.lisere span:nth-child(1) { flex: 1; background: #ffffff; }
.lisere span:nth-child(2) { flex: 1; background: #fc3d32; }
.lisere span:nth-child(3) { flex: 1; background: #007e3a; }

.navigation { flex: 1; overflow-y: auto; padding: .25rem .8rem 1rem; }
.groupe-titre { padding: 1.1rem .7rem .45rem; font-size: .66rem; font-weight: 700; letter-spacing: .12em;
  text-transform: uppercase; color: var(--texte-lat-2); }
.lien { position: relative; display: flex; align-items: center; gap: .75rem; padding: .58rem .75rem; margin-bottom: 2px;
  border-radius: 9px; color: var(--texte-lat); text-decoration: none; font-size: .89rem; font-weight: 500;
  transition: background-color .15s ease, color .15s ease; }
.lien .bi { width: 20px; text-align: center; font-size: 1.02rem; color: var(--texte-lat-2); transition: color .15s ease; }
.lien:hover { background: rgba(255, 255, 255, .05); color: #fff; }
.lien:hover .bi { color: #fff; }
.lien.actif { background: rgba(255, 255, 255, .09); color: #fff; font-weight: 600; }
.lien.actif .bi { color: var(--or); }
.lien.actif::before { content: ''; position: absolute; left: -.8rem; top: 9px; bottom: 9px; width: 3px;
  border-radius: 0 3px 3px 0; background: var(--or); }

.compte { display: flex; align-items: center; gap: .7rem; margin: .8rem; padding: .75rem;
  border-radius: 12px; background: rgba(255, 255, 255, .05); border: 1px solid rgba(255, 255, 255, .06); }
.avatar { width: 38px; height: 38px; flex-shrink: 0; display: grid; place-items: center; border-radius: 50%;
  background: rgba(214, 167, 58, .16); color: var(--or); font-weight: 700; font-size: .82rem;
  border: 1px solid rgba(214, 167, 58, .35); }
.compte-texte { min-width: 0; flex: 1; }
.compte-texte strong { display: block; color: #fff; font-size: .84rem; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.compte-texte small { color: var(--texte-lat-2); font-size: .72rem; }
.deconnexion { width: 34px; height: 34px; border: none; border-radius: 8px; background: transparent; color: var(--texte-lat); }
.deconnexion:hover { background: rgba(240, 68, 56, .18); color: #fca5a5; }

/* ===== Barre du haut ===== */
.principal { flex: 1; min-width: 0; display: flex; flex-direction: column; }
.haut { position: sticky; top: 0; z-index: 1010; display: flex; align-items: center; gap: 1rem; height: 60px;
  padding: 0 2rem; background: rgba(255, 255, 255, .92); backdrop-filter: blur(8px); border-bottom: 1px solid #e5e9f0; }
.burger { display: none; border: none; background: none; font-size: 1.5rem; color: var(--nuit); padding: 0; }
.fil { display: flex; align-items: center; gap: .5rem; flex: 1; min-width: 0; font-size: .86rem; color: #64748b; }
.fil .bi { font-size: .7rem; color: #a3b0c2; }
.fil strong { color: var(--nuit); font-weight: 600; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.haut-droite { display: flex; align-items: center; gap: .75rem; }
.centre-puce { display: flex; align-items: center; gap: .45rem; max-width: 280px; padding: .35rem .75rem;
  border-radius: 999px; background: #f1f4f8; color: #334155; font-size: .8rem; font-weight: 600; }
.centre-puce span { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.centre-puce .bi { color: #64748b; }
.role { display: inline-flex; align-items: center; gap: .4rem; padding: .35rem .8rem; border-radius: 999px;
  background: #f1f4f8; color: #334155; font-size: .78rem; font-weight: 700; }
.role .bi { font-size: .75rem; color: #64748b; }
.role.chef { background: var(--nuit); color: #fff; }
.role.chef .bi { color: var(--or); }

.contenu { padding: 1.75rem 2rem 2.5rem; }

/* ===== Mobile : barre latérale en tiroir ===== */
.voile { display: none; }
@media (max-width: 991px) {
  .lateral { position: fixed; left: 0; z-index: 1040; transform: translateX(-100%); transition: transform .2s ease; }
  .lateral.ouverte { transform: none; box-shadow: 0 0 40px rgba(0, 0, 0, .35); }
  .voile { display: block; position: fixed; inset: 0; z-index: 1030; background: rgba(15, 23, 42, .45); }
  .burger { display: block; }
  .haut { padding: 0 1rem; }
  .centre-puce { display: none; }
  .contenu { padding: 1rem; }
}
</style>
