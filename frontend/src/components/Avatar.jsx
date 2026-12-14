import { useEffect, useRef, useState } from 'react';
import { Upload, X } from 'lucide-react';
import { avatarImage } from '../utils/photo.js';
import { useTranslation } from 'react-i18next';
import { tMessage } from '../i18n/index.js';

// Gezeichnete Avatare der App (Namen wie AccountService.PRESETS im Backend)
const SHAPES = {
  flame: <path d="M50 14C62 32 74 42 72 62C70 78 60 86 50 86C38 86 28 77 28 62C28 50 36 42 40 34C42 44 46 48 50 50C52 38 50 26 50 14Z" />,
  dumbbell: (
    <>
      <rect x="14" y="44" width="72" height="12" rx="3" /><rect x="18" y="30" width="12" height="40" rx="4" />
      <rect x="70" y="30" width="12" height="40" rx="4" /><rect x="8" y="38" width="8" height="24" rx="3" />
      <rect x="84" y="38" width="8" height="24" rx="3" />
    </>
  ),
  bolt: <path d="M56 10L26 56H48L42 90L74 42H52Z" />,
  mountain: <><path d="M10 80L38 36L52 56L64 42L90 80Z" /><path d="M38 36L46 48L38 46L32 50Z" fill="#fff" opacity=".8" /></>,
  leaf: <><path d="M22 78C22 40 46 20 80 20C80 56 60 78 22 78Z" /><path d="M26 74L62 38" stroke="var(--av-bg)" strokeWidth="4" opacity=".35" /></>,
  heart: (
    <>
      <path d="M50 82L18 50C8 38 14 20 30 20C40 20 46 28 50 34C54 28 60 20 70 20C86 20 92 38 82 50Z" />
      <path d="M22 52H38L44 42L52 62L58 50H78" fill="none" stroke="var(--av-bg)" strokeWidth="5" strokeLinejoin="round" />
    </>
  ),
  kettlebell: <><path d="M36 40a14 14 0 0 1 28 0" fill="none" strokeWidth="8" stroke="var(--av-fg)" /><circle cx="50" cy="60" r="22" /></>,
  runner: (
    <g fill="none" stroke="var(--av-fg)" strokeLinecap="round" strokeLinejoin="round">
      <circle cx="60" cy="22" r="9" fill="var(--av-fg)" stroke="none" />
      <path d="M56 34L42 52L54 60L46 84" strokeWidth="8" />
      <path d="M54 36L70 48L80 44M42 52L28 50M54 60L68 70L72 84" strokeWidth="7" />
    </g>
  ),
};

export const PRESETS = [
  // Namen der Avatare: profile.json avatar.presets.<id>
  { id: 'flame', bg: '#a3ff12', fg: '#0a1203' },
  { id: 'dumbbell', bg: '#ff9f43', fg: '#1a0e02' },
  { id: 'bolt', bg: '#2f7cf6', fg: '#eaf2ff' },
  { id: 'mountain', bg: '#c86bff', fg: '#1b0726' },
  { id: 'leaf', bg: '#22c3a6', fg: '#03201b' },
  { id: 'heart', bg: '#ff6b81', fg: '#2a0710' },
  { id: 'kettlebell', bg: '#ffd166', fg: '#241a02' },
  { id: 'runner', bg: '#9ba8b5', fg: '#0b1117' },
];

function PresetArt({ id }) {
  const p = PRESETS.find(x => x.id === id) ?? PRESETS[0];
  return (
    <svg viewBox="0 0 100 100" aria-hidden="true" style={{ '--av-bg': p.bg, '--av-fg': p.fg }}>
      <rect width="100" height="100" fill={p.bg} />
      <g fill={p.fg}>{SHAPES[p.id]}</g>
    </svg>
  );
}

/** Avatar: eigenes Bild, gezeichneter Avatar oder (noch nichts gewählt) der Anfangsbuchstabe. */
export default function Avatar({ account, name, size = 96 }) {
  const initial = (name || '').trim().charAt(0).toUpperCase() || '?';
  return (
    <span className="profile-avatar" style={{ width: size, height: size, fontSize: size * 0.42 }}>
      {account?.avatarImage
        ? <img src={account.avatarImage} alt="" />
        : account?.avatarPreset ? <PresetArt id={account.avatarPreset} /> : initial}
    </span>
  );
}

/** Fenster: eigenes Foto hochladen oder einen gezeichneten Avatar wählen. */
export function AvatarDialog({ account, name, save, close }) {
  const { t } = useTranslation('profile');
  const dialog = useRef(null);
  const file = useRef(null);
  const [choice, setChoice] = useState(
    account?.avatarImage ? { image: account.avatarImage } : { preset: account?.avatarPreset ?? null });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    const el = dialog.current;
    const opener = document.activeElement;
    if (!el.open) el.showModal();
    return () => {
      if (el.open) el.close();
      if (opener instanceof HTMLElement && opener.isConnected) opener.focus();
    };
  }, []);

  async function pick(e) {
    const f = e.target.files?.[0];
    e.target.value = '';
    if (!f) return;
    setError('');
    const image = await avatarImage(f);
    if (!image) setError('This image could not be read. Please choose a JPG or PNG.');   // übersetzt beim Anzeigen
    else setChoice({ image });
  }

  async function submit() {
    setBusy(true);
    setError('');
    try {
      await save(choice);
      close();
    } catch (err) {
      setError(Object.values(err.fields || {})[0] || err.message);
      setBusy(false);
    }
  }

  const ready = Boolean(choice.image || choice.preset);
  return (
    <dialog ref={dialog} className="exercise-modal avatar-modal" onCancel={close} aria-labelledby="avatar-title">
      <div className="modal-head">
        <h2 id="avatar-title">{t('avatar.title')}</h2>
        <button type="button" className="icon-button" onClick={close} aria-label={t('common:close')}><X size={20} aria-hidden="true" /></button>
      </div>
      <div className="avatar-body">
        <button type="button" className="avatar-upload" onClick={() => file.current?.click()}>
          {choice.image
            ? <Avatar account={{ avatarImage: choice.image }} name={name} size={56} />
            : <Upload size={24} aria-hidden="true" />}
          <span>
            <strong>{choice.image ? t('avatar.photoSelected') : t('avatar.upload')}</strong>
            <small>{t('avatar.uploadHint')} {choice.image ? t('avatar.another') : ''}</small>
          </span>
        </button>
        <input ref={file} type="file" accept="image/jpeg,image/png,image/webp" hidden style={{ display: 'none' }} onChange={pick} />
        <p className="dash-muted">{t('avatar.pickOurs')}</p>
        <div className="avatar-grid" role="radiogroup" aria-label={t('avatar.suggested')}>
          {PRESETS.map(p => (
            <button key={p.id} type="button" role="radio" aria-checked={choice.preset === p.id}
              aria-label={t(`avatar.presets.${p.id}`)} className={`avatar-option${choice.preset === p.id ? ' is-active' : ''}`}
              onClick={() => setChoice({ preset: p.id })}>
              <PresetArt id={p.id} />
            </button>
          ))}
        </div>
        {error && <p role="alert">{tMessage(error)}</p>}
      </div>
      <div className="modal-foot">
        <button type="button" className="btn-secondary" onClick={close}>{t('common:cancel')}</button>
        <button type="button" className="btn-primary" disabled={!ready || busy} onClick={submit}>
          {busy ? t('common:saving') : t('common:save')}
        </button>
      </div>
    </dialog>
  );
}
