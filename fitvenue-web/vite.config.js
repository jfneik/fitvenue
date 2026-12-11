import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// 后端接口路径本身带 /api 前缀（如 /api/user/login），故不做 rewrite
export default defineConfig({
  plugins: [vue()],
  build: {
    chunkSizeWarningLimit: 900,
    rolldownOptions: {
      output: {
        codeSplitting: {
          groups: [
            { name: 'vendor-icons', test: /node_modules[\\/](lucide-vue-next|@element-plus[\\/]icons-vue)/, priority: 30 },
            { name: 'vendor-fonts', test: /node_modules[\\/]@fontsource-variable/, priority: 25 },
            { name: 'vendor-ep', test: /node_modules[\\/]element-plus/, priority: 20 },
            { name: 'vendor-vue', test: /node_modules[\\/](vue|@vue|pinia|vue-router|axios)/, priority: 15 }
          ]
        }
      }
    }
  },
  server: {
    port: 5173,
    open: false,
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true
      }
    }
  }
})
