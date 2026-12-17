import { useEffect, useRef } from 'react';
import { createPortal } from 'react-dom';
import { useTranslation } from 'react-i18next';
import { X } from 'lucide-react';

// Fenster von unten (Handy) bzw. in der Mitte (Desktop): Foto prüfen, Text eintragen, Zuletzt gegessen.
// Escape und Klick daneben schließen; der Fokus startet im Fenster, die Seite dahinter scrollt nicht.
export default function Sheet({ title, onClose, bare = false, closeButton = true, children }) {
  const { t } = useTranslation('nutrition');
  const ref = useRef(null);
  const close = useRef(onClose);
  close.current = onClose;

  useEffect(() => {
    const previous = document.activeElement;
    ref.current?.focus();
    const onKey = e => { if (e.key === 'Escape') close.current(); };
    document.addEventListener('keydown', onKey);
    const overflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    return () => {
      document.removeEventListener('keydown', onKey);
      document.body.style.overflow = overflow;
      if (previous instanceof HTMLElement) previous.focus();
    };
  }, []);

  return createPortal(
    <div className="sheet-scrim" onMouseDown={e => { if (e.target === e.currentTarget) onClose(); }}>
      <section className="sheet" role="dialog" aria-modal="true" aria-label={title} tabIndex={-1} ref={ref}>
        <div className="sheet-grab" aria-hidden="true" />
        {!bare && (
          <header className="sheet-head">
            <h2>{title}</h2>
            {closeButton && (
              <button type="button" className="icon-button sheet-close" aria-label={t('sheet.close')} onClick={onClose}>
                <X size={18} aria-hidden="true" /></button>
            )}
          </header>
        )}
        {children}
      </section>
    </div>,
    document.body,
  );
}
