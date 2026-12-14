import type { Router } from 'vue-router'
import { watch } from 'vue'
import { auth, waitForAuthReady } from '@/stores/auth'

const siteTitle = '小怡研选'

export function resolveSafeRedirect(raw: unknown, fallback = '/', allowAdmin = true): string {
  const candidate = Array.isArray(raw) ? raw[0] : raw
  if (typeof candidate !== 'string') return fallback
  const trimmed = candidate.trim()
  if (!trimmed.startsWith('/') || trimmed.startsWith('//') || trimmed.startsWith('/\\')) return fallback
  if (trimmed === '/login' || trimmed.startsWith('/login?') || trimmed === '/register' || trimmed.startsWith('/register?')) {
    return fallback
  }
  if (!allowAdmin && (trimmed === '/admin' || trimmed.startsWith('/admin/') || trimmed.startsWith('/admin?'))) {
    return fallback
  }
  return trimmed
}

export function installRouterGuards(router: Router) {
  watch(() => auth.user, (user) => {
    const current = router.currentRoute.value
    if (!user && !auth.initializing && current.meta.requiresAuth && current.name !== 'account-security') {
      void router.replace({ name: 'login', query: { redirect: current.fullPath } })
    }
  })
  router.beforeEach(async (to) => {
    document.title = to.meta.title ? `${to.meta.title} · ${siteTitle}` : siteTitle
    const needsAuthCheck = Boolean(to.meta.requiresAuth || to.path.startsWith('/admin'))
    if (needsAuthCheck && !auth.user && auth.token) {
      await waitForAuthReady()
    }
    if (to.meta.requiresAuth && !auth.user) {
      return { name: 'login', query: { redirect: to.fullPath } }
    }
    if (to.path.startsWith('/admin') && !auth.user?.roles.includes('ADMIN')) {
      return { name: 'home' }
    }
  })

  router.afterEach(() => {
    window.requestAnimationFrame(() => {
      document.querySelector<HTMLElement>('#app-main')?.focus({ preventScroll: true })
    })
  })
}
