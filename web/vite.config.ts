import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vite'

export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: {
      '/api': process.env.TIHU_API_TARGET || 'http://127.0.0.1:22224',
    },
  },
})
