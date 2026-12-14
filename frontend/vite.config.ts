import { fileURLToPath, URL } from 'node:url'

import tailwindcss from '@tailwindcss/vite'
import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vite'

let brandBase = '/'

export default defineConfig({
  plugins: [vue(), tailwindcss(), {
    name: 'public-brand-base',
    apply: 'build',
    configResolved(config) { brandBase = config.base },
    renderChunk(code) {
      if (brandBase === '/') return null
      return code.replace(/(["'`])\/brand\//g, `$1${brandBase}brand/`)
    },
  }],
  server: { proxy: { '/api': 'http://127.0.0.1:8080' } },
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  build: {
    rollupOptions: {
      output: {
        manualChunks(id) {
          if (!id.includes('node_modules')) return
          if (id.includes('/vue/') || id.includes('/@vue/') || id.includes('/vue-router/') || id.includes('/pinia/')) {
            return 'vendor-vue'
          }
          if (id.includes('/reka-ui/') || id.includes('/@floating-ui/')) {
            return 'vendor-ui'
          }
          if (id.includes('/@lucide/vue/')) {
            return 'vendor-icons'
          }
          if (id.includes('/axios/')) {
            return 'vendor-http'
          }
        },
      },
    },
  },
})
