import { createApp } from 'vue'
import { createPinia } from 'pinia'

import App from './App.vue'
import router from './router'
import { ensureWorkspaceMeta } from '@/api/modules/workspace'
import { restoreAuth } from '@/stores/auth'
import { installJellyButtons } from '@/lib/jellyButtons'
import './styles/index.css'

const disposeJellyButtons = installJellyButtons()
if (import.meta.hot) import.meta.hot.dispose(disposeJellyButtons)

// Kick off auth restoration and workspace metadata without blocking first paint on public routes.
// Protected routes wait for bounded auth restoration inside router guards.
void restoreAuth()
void ensureWorkspaceMeta()

createApp(App).use(createPinia()).use(router).mount('#app')
