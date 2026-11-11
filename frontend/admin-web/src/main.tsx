import { AsgardeoProvider } from '@asgardeo/react'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import App from './App.tsx'
import { AuthProvider } from './auth/AuthProvider'
import { authConfig } from './auth/authConfig'

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <AsgardeoProvider {...authConfig}>
      <AuthProvider>
        <App />
      </AuthProvider>
    </AsgardeoProvider>
  </StrictMode>,
)
