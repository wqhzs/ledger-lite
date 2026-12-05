import { env } from 'node:process'
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

const proxy = {
  '^/api(?:/|$)': {
    target: env.LEDGER_API_TARGET || 'http://127.0.0.1:8080',
  },
}

export default defineConfig({
  plugins: [vue()],
  server: { proxy },
  preview: { proxy },
})
