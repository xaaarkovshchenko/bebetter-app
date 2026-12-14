import { useTranslation } from 'react-i18next'
import { tMessage } from '../i18n/index.js'
// KI-Log Nr. 11

// Zeigt eine allgemeine Meldung und Feldfehler (vom Frontend oder Backend) in der Sprache der App.
// Feldnamen kommen aus common.json (fields.*); labels nur für Felder, die dort fehlen.
export default function FormErrors({ message, fields = {}, labels = {} }) {
  const { t } = useTranslation()
  const entries = Object.entries(fields)
  if (!message && entries.length === 0) return null
  return (
    <div role="alert" className="form-errors">
      {message && <p>{tMessage(message)}</p>}
      {entries.length > 0 && (
        <ul>
          {entries.map(([field, text]) => (
            <li key={field}>{t(`fields.${field}`, { defaultValue: labels[field] ?? field })}: {tMessage(text)}</li>
          ))}
        </ul>
      )}
    </div>
  )
}
