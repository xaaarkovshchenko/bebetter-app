import { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { Info } from 'lucide-react';
import { useTranslation } from 'react-i18next';

// Erklärung zu einer Karte: kleines ⓘ neben dem Titel.
// Desktop: Sprechblase am ⓘ. Handy (< 600 px): Fenster von unten.
// firstOpen: beim ersten Mal steht der Text offen in der Karte; „Verstanden“ merkt es sich pro Gerät.

const STORE = 'bebetter.hint.';
const wasSeen = id => { try { return localStorage.getItem(STORE + id) === '1'; } catch { return false; } };
const markSeen = id => { try { localStorage.setItem(STORE + id, '1'); } catch { /* ohne Speicher: erscheint wieder */ } };

function useNarrow() {
  const query = '(max-width: 599px)';
  const [narrow, setNarrow] = useState(() => window.matchMedia?.(query).matches ?? false);
  useEffect(() => {
    const m = window.matchMedia?.(query);
    if (!m) return undefined;
    const update = () => setNarrow(m.matches);
    m.addEventListener('change', update);
    return () => m.removeEventListener('change', update);
  }, []);
  return narrow;
}

export default function InfoTip({ id, firstOpen = false, children }) {
  const { t } = useTranslation();
  const narrow = useNarrow();
  const [open, setOpen] = useState(false);
  const [seen, setSeen] = useState(() => !firstOpen || wasSeen(id));
  const [pos, setPos] = useState({ left: 12, top: 0 });
  const btn = useRef(null);
  const pop = useRef(null);
  const okBtn = useRef(null);

  const close = (restoreFocus = true) => {
    setOpen(false);
    if (restoreFocus) btn.current?.focus();
  };

  // Schließen: Esc, Tippen daneben, Scrollen/Größe ändern (nur Sprechblase)
  useEffect(() => {
    if (!open) return undefined;
    const onKey = e => {
      if (e.key === 'Escape') close();
      if (e.key === 'Tab' && narrow) { e.preventDefault(); okBtn.current?.focus(); }
    };
    const onDown = e => {
      if (narrow) return;
      if (pop.current?.contains(e.target) || btn.current?.contains(e.target)) return;
      close(false);
    };
    const onMove = () => close(false);
    document.addEventListener('keydown', onKey);
    document.addEventListener('pointerdown', onDown);
    if (!narrow) {
      window.addEventListener('scroll', onMove, true);
      window.addEventListener('resize', onMove);
    }
    return () => {
      document.removeEventListener('keydown', onKey);
      document.removeEventListener('pointerdown', onDown);
      window.removeEventListener('scroll', onMove, true);
      window.removeEventListener('resize', onMove);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, narrow]);

  useEffect(() => { if (open && narrow) okBtn.current?.focus(); }, [open, narrow]);

  if (!seen) {
    return (
      <div className="hint-first" role="note">
        <p>{children}</p>
        <button type="button" onClick={() => { markSeen(id); setSeen(true); }}>{t('common:gotIt')}</button>
      </div>
    );
  }

  const toggle = () => {
    if (open) { close(); return; }
    if (!narrow && btn.current) {
      const r = btn.current.getBoundingClientRect();
      const width = Math.min(320, window.innerWidth - 24);
      setPos({ left: Math.max(12, Math.min(r.left - 8, window.innerWidth - width - 12)), top: r.bottom + 6 });
    }
    setOpen(true);
  };

  return (
    <>
      <button ref={btn} type="button" className="info-tip-btn" aria-label={t('common:hint')}
        aria-expanded={open} aria-haspopup="dialog" onClick={toggle}>
        <Info aria-hidden="true" />
      </button>
      {open && createPortal(
        narrow ? (
          <div className="info-sheet-wrap">
            <div className="info-backdrop" onClick={() => close()} aria-hidden="true" />
            <div className="info-sheet" role="dialog" aria-modal="true" aria-label={t('common:hint')}>
              <span className="info-grab" aria-hidden="true" />
              <p>{children}</p>
              <button ref={okBtn} type="button" className="btn-secondary" onClick={() => close()}>{t('common:gotIt')}</button>
            </div>
          </div>
        ) : (
          <div ref={pop} className="info-pop" role="dialog" aria-label={t('common:hint')} style={pos}>{children}</div>
        ),
        document.body,
      )}
    </>
  );
}
