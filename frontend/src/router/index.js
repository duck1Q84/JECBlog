import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import HomeView from '../views/HomeView.vue'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/', name: 'home', component: HomeView },
    { path: '/ranking', name: 'ranking', component: () => import('../views/RankingView.vue') },
    { path: '/register', name: 'register', component: () => import('../views/RegisterView.vue') },
    { path: '/login', name: 'login', component: () => import('../views/LoginView.vue') },
    { path: '/password/forgot', name: 'password-forgot', component: () => import('../views/ForgotPasswordView.vue') },
    { path: '/password/reset', name: 'password-reset', component: () => import('../views/ResetPasswordView.vue') },
    { path: '/admin', component: () => import('../layouts/AdminLayout.vue'), meta: { requiresAuth: true, adminLayout: true },
      children: [{ path: 'comments', name: 'admin-comments', component: () => import('../views/AdminCommentsView.vue') },
        { path: 'comments/:id', name: 'admin-comment-detail', component: () => import('../views/AdminCommentDetailView.vue') },{ path: '', name: 'admin-dashboard', component: () => import('../views/AdminDashboardView.vue') },
        { path: 'articles', name: 'admin-articles', component: () => import('../views/AdminArticlesView.vue') },
        { path: 'articles/:id', name: 'admin-article-detail', component: () => import('../views/AdminArticleDetailView.vue') },
        { path: 'users', name: 'admin-users', component: () => import('../views/AdminUsersView.vue') },
        { path: 'users/:id', name: 'admin-user-detail', component: () => import('../views/AdminUserDetailView.vue') },
        { path: 'categories', name: 'admin-categories', component: () => import('../views/AdminClassificationsView.vue'), meta: { classification: 'category' } },
        { path: 'categories/new', name: 'admin-category-new', component: () => import('../views/AdminClassificationFormView.vue'), meta: { classification: 'category' } },
        { path: 'categories/:id', name: 'admin-category-edit', component: () => import('../views/AdminClassificationFormView.vue'), meta: { classification: 'category' } },
        { path: 'tags', name: 'admin-tags', component: () => import('../views/AdminClassificationsView.vue'), meta: { classification: 'tag' } },
        { path: 'tags/new', name: 'admin-tag-new', component: () => import('../views/AdminClassificationFormView.vue'), meta: { classification: 'tag' } },
        { path: 'tags/:id', name: 'admin-tag-edit', component: () => import('../views/AdminClassificationFormView.vue'), meta: { classification: 'tag' } }] },
    { path: '/mypage', name: 'mypage', component: () => import('../views/MyPageView.vue'), meta: { requiresAuth: true } },
    { path: '/profile/edit', name: 'profile-edit', component: () => import('../views/ProfileEditView.vue'), meta: { requiresAuth: true } },
    { path: '/articles/new', name: 'article-new', component: () => import('../views/MyArticleView.vue'), meta: { requiresAuth: true, create: true } },
    { path: '/articles/:id', name: 'article-view', component: () => import('../views/MyArticleView.vue') },
    { path: '/articles/:id/edit', name: 'article-edit', component: () => import('../views/MyArticleView.vue'), meta: { requiresAuth: true, edit: true } },
    { path: '/:pathMatch(.*)*', name: 'not-found', component: () => import('../views/NotFoundView.vue') },
  ],
})
router.beforeEach(to => {
  if (to.meta.requiresAuth && !useAuthStore().isAuthenticated) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
})
export default router
