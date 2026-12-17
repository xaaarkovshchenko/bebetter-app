import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './i18n/index.js'
import App from './App.jsx'
import { applySavedDesign } from './utils/themes.js'
import { applySavedMotion } from './utils/motion.js'

applySavedDesign()
applySavedMotion()

createRoot(document.getElementById('root')).render(
  <StrictMode>
    <App />
  </StrictMode>,
)