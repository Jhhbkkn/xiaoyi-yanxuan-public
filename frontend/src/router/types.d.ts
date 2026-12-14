import 'vue-router'

export {}

declare module 'vue-router' {
  interface RouteMeta {
    title: string
    description?: string
    eyebrow?: string
    requiresAuth?: boolean
    roles?: string[]
    section?: 'public' | 'auth' | 'admin'
  }
}
