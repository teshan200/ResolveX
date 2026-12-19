import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss()],
  // Always 5174, whatever is started first. With strictPort it stops with an error instead of quietly moving to
  // another port (the customer app owns 5173, and the backend's CORS list and the sign-in redirect use these ports).
  server: { port: 5174, strictPort: true },
})
