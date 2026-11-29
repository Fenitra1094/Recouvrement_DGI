import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import DashboardView from '@/views/contribuable/DashboardView.vue'
import NotificationsView from '@/views/contribuable/NotificationsView.vue'
import HistoriqueView from '@/views/contribuable/HistoriqueView.vue'
import DeclarationView from '@/views/contribuable/DeclarationView.vue'
import StatistiquesView from '@/views/contribuable/StatistiquesView.vue'
import ProfilView from '@/views/contribuable/ProfilView.vue'
import AideView from '@/views/contribuable/AideView.vue'
import LoginView from '@/views/auth/LoginView.vue'
import RegisterView from '@/views/auth/RegisterView.vue'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
      {
    path: '/',
    redirect: '/connexion'
  },
  {
    path: '/connexion',
    name: 'Login',
    component: LoginView,
    meta: { requiresGuest: true }
  },
  {
    path: '/inscription',
    name: 'Register',
    component: RegisterView,
    meta: { requiresGuest: true }
  },

    // Pages contribuable (protégées)
    { path: '/contribuable/dashboard', name: 'dashboard', component: DashboardView, meta: { requiresAuth: true } },
    { path: '/contribuable/declarer', name: 'declarer', component: DeclarationView, meta: { requiresAuth: true } },
    { path: '/contribuable/notifications', component: NotificationsView, meta: { requiresAuth: true } },
    { path: '/contribuable/historique', name: 'historique', component: HistoriqueView, meta: { requiresAuth: true } },
    { path: '/contribuable/statistiques', name: 'statistiques', component: StatistiquesView, meta: { requiresAuth: true } },
    { path: '/contribuable/profil', name: 'profil', component: ProfilView, meta: { requiresAuth: true } },
    { path: '/contribuable/aide', name: 'aide', component: AideView, meta: { requiresAuth: true } },

    // Fallback
    { path: '/:pathMatch(.*)*', redirect: '/connexion' },
  ],
})

// Garde de navigation : redirige vers /connexion si non authentifié
router.beforeEach((to) => {
  const auth = useAuthStore()
  auth.verifierSession() // jeton expiré ou inactivité : la session est fermée
  if (to.meta.requiresAuth && !auth.isAuthenticated) {
    return { path: '/connexion', query: { redirect: to.fullPath } }
  }
  // Déjà connecté : pas besoin de revoir connexion/inscription
  if ((to.path === '/connexion' || to.path === '/inscription') && auth.isAuthenticated) {
    return '/contribuable/dashboard'
  }
})

export default router
