import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import { resolve } from 'path'

// Relative base: the pages land wherever the element's static tree is mounted
// (/app/static/streamknockerz/...), so asset URLs must not care about the prefix.
export default defineConfig({
  base: './',
  plugins: [react()],
  build: {
    rollupOptions: {
      input: {
        bar: resolve(__dirname, 'bar.html'),
        host: resolve(__dirname, 'host.html'),
        chat: resolve(__dirname, 'chat.html'),
      },
    },
  },
  server: {
    port: 5199,
  },
})
