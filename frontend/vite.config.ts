/// <reference types="vitest/config" />
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// In dev, /api is proxied to the Spring Boot backend so no CORS setup is needed.
// Set BACKEND_URL when the backend runs on another port (e.g. 8080 is taken by another project).
// In production, VITE_API_BASE_URL points at the deployed backend instead.
export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    proxy: {
      '/api': process.env.BACKEND_URL ?? 'http://localhost:8080',
    },
  },
  test: {
    environment: 'jsdom',
    // The page tests render whole routes with charts, which is slow on a busy machine or CI runner.
    testTimeout: 20_000,
    setupFiles: ['./src/test/setup.ts'],
  },
})
