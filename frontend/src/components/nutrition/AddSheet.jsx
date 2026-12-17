import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { loadRecent } from '../../api/nutrition.js';
import { Camera, Clock, ImagePlus, Type } from 'lucide-react';
import Sheet from './Sheet.jsx';
import Water from './Water.jsx';

// „Essen eintragen“ hinter dem Plus-Knopf: Kamera, Galerie, Text, Zuletzt gegessen und der Wasser-Zähler
export default function AddSheet({ authorized, water, noneLeft, onCamera, onGallery, onText, onRecent, onClose }) {
  const { t } = useTranslation('nutrition');
  const [recent, setRecent] = useState([]);
  useEffect(() => {
    let live = true;
    loadRecent(authorized).then(list => { if (live) setRecent(list.slice(0, 3).map(e => e.description)); }).catch(() => {});
    return () => { live = false; };
  }, [authorized]);
  const hint = key => (key === 'recent' && recent.length ? `${recent.slice(0, 2).join(', ')}${recent.length > 2 ? ' …' : ''}` : t(`add.${key}Hint`));
  const options = [
    [Camera, 'camera', onCamera, noneLeft],
    [ImagePlus, 'gallery', onGallery, noneLeft],
    [Type, 'text', onText, false],
    [Clock, 'recent', onRecent, false],
  ];
  return (
    <Sheet title={t('add.title')} closeButton={false} onClose={onClose}>
      <div className="add-options">
        {options.map(([Icon, key, action, disabled]) => (
          <button key={key} type="button" className="add-option" disabled={disabled} onClick={action}>
            <span className="add-option-icon"><Icon size={22} aria-hidden="true" /></span>
            <span><strong>{t(`add.${key}`)}</strong><small>{hint(key)}</small></span>
          </button>
        ))}
      </div>
      {noneLeft && <p className="usage">{t('photo.manualBelow')}</p>}
      <Water authorized={authorized} glasses={water} />
    </Sheet>
  );
}
