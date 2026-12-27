import React from 'react'
import { createRoot } from 'react-dom/client'
import { ChatDisplay } from './ChatDisplay.jsx'
import './chat.css'

createRoot(document.getElementById('root')).render(<ChatDisplay />)
