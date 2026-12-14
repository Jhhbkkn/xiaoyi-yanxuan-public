import { createRouter, createWebHashHistory, createWebHistory } from 'vue-router'
import { staticDemo } from '@/api/staticDemo'

import PublicLayout from '@/layouts/PublicLayout.vue'
import HomeView from '@/views/HomeView.vue'

const AdminLayout = () => import('@/layouts/AdminLayout.vue')
const AuthLayout = () => import('@/layouts/AuthLayout.vue')
const LoginView = () => import('@/views/LoginView.vue')
const RegisterView = () => import('@/views/RegisterView.vue')
const SchoolsView = () => import('@/views/SchoolsLibraryView.vue')
const SchoolDetailView = () => import('@/views/SchoolDetailView.vue')
const FavoritesView = () => import('@/views/FavoritesView.vue')
const BrowsingHistoryView = () => import('@/views/BrowsingHistoryView.vue')
const ProfileView = () => import('@/views/ProfileView.vue')
const RecommendView = () => import('@/views/RecommendView.vue')
const CompareView = () => import('@/views/CompareView.vue')
const NotFoundView = () => import('@/views/NotFoundView.vue')
const AccountRecoveryView = () => import('@/views/AccountRecoveryView.vue')
const AccountSecurityView = () => import('@/views/AccountSecurityView.vue')
const FeedbackView = () => import('@/views/FeedbackView.vue')
const AdminOperationsView = () => import('@/views/AdminOperationsView.vue')

import { installRouterGuards } from './guards'

const router = createRouter({
  history: staticDemo ? createWebHashHistory(import.meta.env.BASE_URL) : createWebHistory(import.meta.env.BASE_URL),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    { path: '/', name: 'home', component: HomeView, meta: { title: '首页', description: '小怡研选考研择校智能助手', section: 'public' } },
    {
      path: '/',
      component: PublicLayout,
      children: [
        { path: 'schools', name: 'schools', component: SchoolsView, meta: { title: '院校搜索', section: 'public' } },
        { path: 'schools/:id', name: 'school-detail', component: SchoolDetailView, props: true, meta: { title: '院校详情', section: 'public' } },
        { path: 'recommend', name: 'recommend', component: RecommendView, meta: { title: '智能择校', description: '填写个人背景、考研目标与学习情况，为基于真实资料的择校分析做准备。', section: 'public' } },
        { path: 'compare', name: 'compare', component: CompareView, meta: { title: '院校对比', description: '按具体学院、校区和专业条目对照已有年份的真实招生资料。', section: 'public' } },
        { path: 'favorites', name: 'favorites', component: FavoritesView, meta: { title: '我的收藏', section: 'public' } },
        { path: 'selection-records', name: 'selection-records', redirect: { name: 'recommend', query: { schemes: '1' } } },
        { path: 'browsing-history', name: 'browsing-history', component: BrowsingHistoryView, meta: { title: '我的浏览记录', section: 'public' } },
        { path: 'account/security', name: 'account-security', component: AccountSecurityView, meta: { title: '账号安全', requiresAuth: true, section: 'public' } },
        { path: 'feedback', name: 'feedback', component: FeedbackView, meta: { title: '问题反馈', requiresAuth: true, section: 'public' } },
        { path: 'profile', name: 'profile', component: ProfileView, meta: { title: '个人中心', eyebrow: 'PROFILE', description: '查看和编辑个人资料、学业档案与考研目标。', requiresAuth: true, section: 'public' } },
      ],
    },
    {
      path: '/', component: AuthLayout, children: [
        { path: 'forgot-password', name: 'forgot-password', component: AccountRecoveryView, meta: { title: '找回密码', section: 'auth' } },
        { path: 'reset-password', name: 'reset-password', component: AccountRecoveryView, meta: { title: '重置密码', section: 'auth' } },
        { path: 'verify-email', name: 'verify-email', component: AccountRecoveryView, meta: { title: '验证邮箱', section: 'auth' } },
      ],
    },
    { path: '/register', name: 'register', component: RegisterView, meta: { title: '注册', section: 'auth' } },
    { path: '/login', name: 'login', component: LoginView, meta: { title: '登录', section: 'auth' } },
    {
      path: '/admin', component: AdminLayout, children: [
        { path: '', name: 'admin', component: AdminOperationsView, meta: { title: '管理端', eyebrow: 'ADMIN', description: '管理用户、资料、反馈和 AI 用量。', requiresAuth: true, roles: ['admin'], section: 'admin' } },
      ],
    },
    { path: '/:pathMatch(.*)*', name: 'not-found', component: NotFoundView, meta: { title: '页面未找到', section: 'public' } },
  ],
})

installRouterGuards(router)

export default router
