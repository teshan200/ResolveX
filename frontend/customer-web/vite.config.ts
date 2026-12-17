import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss()],
  // Always 5173 (the admin portal owns 5174). With strictPort it stops with an error instead of quietly moving to
  // another port, so a QR link and the backend's allowed origins always match.
  server: { port: 5173, strictPort: true },
})
