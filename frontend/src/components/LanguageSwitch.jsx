import { Globe } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { changeLanguage } from '../i18n/index.js';
import { LANGUAGES } from '../utils/locale.js';

// Sprachwahl vor dem Login (Login, Registrierung). Nach dem Login gilt die Sprache aus den Settings.
export default function LanguageSwitch() {
  const { t, i18n } = useTranslation();
  return (
    <div className="language-switch" role="group" aria-label={t('fields.language')}>
      <Globe size={16} aria-hidden="true" />
      {LANGUAGES.map(l => (
        <button key={l.code} type="button" lang={l.code} aria-pressed={i18n.language === l.code}
          className={`sort-chip${i18n.language === l.code ? ' is-active' : ''}`}
          onClick={() => changeLanguage(l.code)}>{l.name}</button>
      ))}
    </div>
  );
}
