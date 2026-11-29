import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import LoginDgiView from '../views/auth/LoginDgiView.vue'
import DashboardDgiView from '../views/dashboard/DashboardDgiView.vue'
import JournalRelancesView from '../views/relances/JournalRelancesView.vue'
import MisesEnDemeureView from '../views/relances/MisesEnDemeureView.vue'
import FicheContribuableView from '../views/contribuables/FicheContribuableView.vue'
import ListeContribuablesView from '../views/contribuables/ListeContribuablesView.vue'
import GestionAtdView from '../views/atd/GestionAtdView.vue'
import RegimeContribuableView from '../views/contribuables/RegimeContribuableView.vue'
import EncaissementEspeceView from '../views/paiements/EncaissementEspeceView.vue'
import ImportBanqueView from '../views/paiements/ImportBanqueView.vue'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/', redirect: '/login' },
    { path: '/login', name: 'login', component: LoginDgiView },
    { path: '/dgi/dashboard', name: 'dashboard-dgi', component: DashboardDgiView, meta: { requiresAuth: true } },
    { path: '/dgi/relances', name: 'relances', component: JournalRelancesView, meta: { requiresAuth: true } },
    { path: '/dgi/dossiers-a-poursuivre', name: 'dossiers-a-poursuivre', component: MisesEnDemeureView, meta: { requiresAuth: true, roles: ['CHEF_CENTRE'] } },
    { path: '/dgi/mises-en-demeure', redirect: '/dgi/dossiers-a-poursuivre' },
    { path: '/dgi/contribuables', name: 'contribuables', component: ListeContribuablesView, meta: { requiresAuth: true } },
    { path: '/dgi/contribuables/:nif', name: 'fiche-contribuable', component: FicheContribuableView, meta: { requiresAuth: true } },
    { path: '/dgi/regimes', name: 'regimes', component: RegimeContribuableView, meta: { requiresAuth: true, roles: ['CHEF_CENTRE'] } },
    { path: '/dgi/atd', name: 'atd-dgi', component: GestionAtdView, meta: { requiresAuth: true, roles: ['CHEF_CENTRE'] } },
    { path: '/dgi/paiements-especes', name: 'guichet', component: EncaissementEspeceView, meta: { requiresAuth: true } },
    { path: '/dgi/import-banque', name: 'import-banque', component: ImportBanqueView, meta: { requiresAuth: true, roles: ['CHEF_CENTRE'] } },


    // Fallback
    { path: '/:pathMatch(.*)*', redirect: '/login' },
  ],
})

// Garde de navigation : login obligatoire
router.beforeEach((to) => {
  const auth = useAuthStore()
  auth.verifierSession() // jeton expiré ou inactivité : la session est fermée
  if (to.meta.requiresAuth && !auth.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  // Pages réservées au chef de centre (le serveur refuse aussi ces actions à un agent)
  if (to.meta.roles && !to.meta.roles.includes(auth.role)) {
    return '/dgi/dashboard'
  }
  if (to.path === '/login' && auth.isLoggedIn) {
    return '/dgi/dashboard'
  }
})

export default router
