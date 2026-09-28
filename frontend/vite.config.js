import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  // Keep Windows mapped-drive paths instead of resolving them to UNC paths.
  resolve: { preserveSymlinks: true },
  server: {
    watch: {
      usePolling: true,
    },
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
})
