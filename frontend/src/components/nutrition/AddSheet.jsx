import { useTranslation } from 'react-i18next';
import { Camera, Clock, ImagePlus, Type } from 'lucide-react';
import Sheet from './Sheet.jsx';
import Water from './Water.jsx';

// „Essen eintragen“ hinter dem Plus-Knopf: Kamera, Galerie, Text, Zuletzt gegessen und der Wasser-Zähler
export default function AddSheet({ authorized, water, noneLeft, onCamera, onGallery, onText, onRecent, onClose }) {
  const { t } = useTranslation('nutrition');
  const options = [
    [Camera, 'camera', onCamera, noneLeft],
    [ImagePlus, 'gallery', onGallery, noneLeft],
    [Type, 'text', onText, false],
    [Clock, 'recent', onRecent, false],
  ];
  return (
    <Sheet title={t('add.title')} onClose={onClose}>
      <div className="add-options">
        {options.map(([Icon, key, action, disabled]) => (
          <button key={key} type="button" className="add-option" disabled={disabled} onClick={action}>
            <span className="add-option-icon"><Icon size={22} aria-hidden="true" /></span>
            <span><strong>{t(`add.${key}`)}</strong><small>{t(`add.${key}Hint`)}</small></span>
          </button>
        ))}
      </div>
      {noneLeft && <p className="usage">{t('photo.manualBelow')}</p>}
      <Water authorized={authorized} glasses={water} />
    </Sheet>
  );
}
