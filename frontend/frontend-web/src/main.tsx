import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'

import App from './App'
import { registrarServiceWorker } from './aviso/registrarServiceWorker'
import './index.css'

void registrarServiceWorker()

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
