<template>
  <div class="min-vh-100" style="background-color: #f4f6f9;">
    <!-- En-tête officiel DGI (Bleu Marine Ministère) -->
    <nav class="navbar navbar-expand-lg navbar-dark shadow-sm" style="background-color: #0f2a4a;">
      <div class="container">
        <a class="navbar-brand fw-bold d-flex align-items-center gap-2" href="#">
          <span class="logo-dgi"><i class="bi bi-bank2"></i></span>
          <div>
            <span class="d-block lh-1 fw-extrabold tracking-wide">HETRA-RINDRA</span>
            <small class="fs-8 text-white-50 fw-normal">Direction Générale des Impôts</small>
          </div>
        </a>
        <div class="d-flex align-items-center text-white">
          <div class="bg-white bg-opacity-10 px-3 py-1 rounded-pill me-3 border border-light border-opacity-25 small">
            <i class="bi bi-person-circle me-1"></i> {{ auth.user?.raisonSociale || 'Invité' }}
            <span class="text-white-50 ms-2">NIF {{ auth.user?.nif || '—' }}</span>
          </div>
          <button class="btn btn-outline-light btn-sm fw-bold px-3" @click="deconnexion">
            Déconnexion
          </button>
        </div>
      </div>
    </nav>

    <!-- Menu : onglets soulignés, collés sous l'en-tête -->
    <div class="menu mb-4">
      <div class="container">
        <nav class="onglets" aria-label="Menu principal">
          <router-link v-for="m in MENU" :key="m.to" :to="m.to" class="onglet" active-class="actif">
            <i :class="['bi', m.icone]"></i>
            <span>{{ m.libelle }}</span>
            <span v-if="m.badge && notifications.nonLues" class="pastille">{{ notifications.nonLues }}</span>
          </router-link>
          <span class="espace"></span>
          <router-link to="/contribuable/aide" class="onglet onglet-aide" active-class="actif">
            <i class="bi bi-question-circle"></i>
            <span>Aide</span>
          </router-link>
        </nav>
      </div>
    </div>

    <!-- Contenu de la page -->
    <div class="container pb-5">
      <slot></slot>
    </div>
  </div>
</template>

<script setup>
import { onBeforeUnmount, onMounted } from 'vue'
import { toucherSession } from '@/services/session'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useNotificationsStore } from '@/stores/notifications'

const router = useRouter()
const auth = useAuthStore()
const notifications = useNotificationsStore()

onMounted(() => notifications.chargerNonLues())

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
    if (!auth.verifierSession()) router.push({ path: '/connexion', query: { expiree: 1 } })
  }, 60000)
})
onBeforeUnmount(() => {
  ;['click', 'keydown', 'scroll'].forEach((e) => window.removeEventListener(e, activite))
  clearInterval(minuterie)
})

const MENU = [
  { to: '/contribuable/dashboard', libelle: 'Tableau de bord', icone: 'bi-grid-1x2' },
  { to: '/contribuable/declarer', libelle: 'Déclarations', icone: 'bi-file-earmark-plus' },
  { to: '/contribuable/notifications', libelle: 'Relances', icone: 'bi-envelope-exclamation', badge: true },
  { to: '/contribuable/historique', libelle: 'Historique', icone: 'bi-clock-history' },
  { to: '/contribuable/statistiques', libelle: 'Statistiques', icone: 'bi-bar-chart-line' },
  { to: '/contribuable/profil', libelle: 'Mon profil', icone: 'bi-person-vcard' },
]

function deconnexion() {
  auth.logout()
  router.push('/connexion')
}
</script>

<style scoped>
.logo-dgi {
  width: 38px;
  height: 38px;
  display: grid;
  place-items: center;
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.1);
  font-size: 1.15rem;
}
.fs-8 {
  font-size: 0.725rem;
}
.tracking-wide {
  letter-spacing: 0.05em;
}

/* ===== Menu : onglets soulignés ===== */
.menu {
  position: sticky;
  top: 0;
  z-index: 1020;
  background: #fff;
  border-bottom: 1px solid #e6eaf0;
  box-shadow: 0 1px 3px rgba(15, 42, 74, 0.06);
}
.onglets {
  display: flex;
  align-items: stretch;
  gap: 0.25rem;
  overflow-x: auto;
  scrollbar-width: none;
}
.onglets::-webkit-scrollbar { display: none; }
.espace { flex: 1; }

.onglet {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 0.5rem;
  padding: 0.95rem 0.9rem 0.85rem;
  white-space: nowrap;
  font-size: 0.92rem;
  font-weight: 600;
  color: #64748b;
  text-decoration: none;
  transition: color 0.15s ease, background-color 0.15s ease;
}
.onglet .bi { font-size: 1rem; color: #94a3b8; transition: color 0.15s ease; }
.onglet::after {
  content: '';
  position: absolute;
  left: 0.6rem;
  right: 0.6rem;
  bottom: 0;
  height: 3px;
  border-radius: 3px 3px 0 0;
  background: transparent;
  transition: background-color 0.15s ease;
}
.onglet:hover { color: #0f2a4a; background: #f8fafc; }
.onglet:hover .bi { color: #2563eb; }
.onglet:hover::after { background: #cbd5e1; }

.onglet.actif { color: #0f2a4a; }
.onglet.actif .bi { color: #2563eb; }
.onglet.actif::after { background: #2563eb; }

.onglet:focus-visible { outline: 2px solid #93b4f5; outline-offset: -2px; border-radius: 6px; }

.pastille {
  min-width: 20px;
  height: 20px;
  padding: 0 6px;
  display: inline-grid;
  place-items: center;
  border-radius: 999px;
  background: #fee4e2;
  color: #b42318;
  font-size: 0.72rem;
  font-weight: 800;
}
.onglet.actif .pastille { background: #b42318; color: #fff; }

.onglet-aide { color: #64748b; font-weight: 500; }
</style>
