import { Fragment, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { legalDocument } from '../legal/content.js';
import { hasPlaceholder, LEGAL_DATE } from '../legal/operator.js';
import { formatDate } from '../utils/locale.js';

// Impressum, Datenschutzerklärung und Nutzungsbedingungen: ohne Anmeldung erreichbar (Link im Fuß jeder Seite).
// Deutsch ist rechtsverbindlich; andere Sprachen zeigen die englische Übersetzung mit Umschalter auf Deutsch.

const TOKEN = /(\[\[[^\]]+\]\]|https:\/\/[^\s,;)]+[^\s,;).])/g;

/** Text mit markierten [[Platzhaltern]] und klickbaren https-Links. */
function Rich({ text }) {
  return String(text).split(TOKEN).map((part, i) => {
    if (i % 2 === 0) return <Fragment key={i}>{part}</Fragment>;
    if (part.startsWith('[[')) return <mark key={i} className="legal-placeholder">{part.slice(2, -2)}</mark>;
    return <a key={i} href={part} target="_blank" rel="noreferrer">{part}</a>;
  });
}

function Section({ section }) {
  return (
    <section className="legal-section">
      <h2>{section.heading}</h2>
      {section.lines && (
        <p>{section.lines.map((line, i) => <Fragment key={i}>{i > 0 && <br />}<Rich text={line} /></Fragment>)}</p>
      )}
      {section.paragraphs?.map((p, i) => <p key={i}><Rich text={p} /></p>)}
      {section.items && <ul>{section.items.map((item, i) => <li key={i}><Rich text={item} /></li>)}</ul>}
      {section.after?.map((p, i) => <p key={i}><Rich text={p} /></p>)}
    </section>
  );
}

export default function LegalPage({ kind }) {
  const { t, i18n } = useTranslation('legal');
  const [german, setGerman] = useState(false);
  const isGerman = i18n.language === 'de' || german;
  const doc = legalDocument(kind, isGerman ? 'de' : 'en');
  const placeholders = hasPlaceholder(JSON.stringify(doc));

  return (
    <article className="card legal-page" lang={isGerman ? 'de' : 'en'}>
      <header className="legal-header">
        <h1>{doc.title}</h1>
        <p className="dash-muted">{t('updated', { date: formatDate(LEGAL_DATE, { day: 'numeric', month: 'long', year: 'numeric' }) })}</p>
        {i18n.language !== 'de' && (
          <p className="legal-translation">
            {!german && <span>{t('translationNote')} </span>}
            <button type="button" className="legal-toggle" onClick={() => setGerman(!german)}>
              {german ? t('showTranslation') : t('showGerman')}
            </button>
          </p>
        )}
        {placeholders && <p className="legal-placeholder-note" role="note">{t('placeholderNote')}</p>}
      </header>
      {doc.sections.map(section => <Section key={section.heading} section={section} />)}
    </article>
  );
}
