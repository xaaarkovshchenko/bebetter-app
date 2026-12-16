import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { tMessage } from '../i18n/index.js';
import { formatNumber } from '../utils/locale.js';
import { Camera, Check, ImagePlus, Pencil, RotateCw, Sparkles, X } from 'lucide-react';
import { estimatePhoto, addLogEntry } from '../api/nutrition.js';
import { shrinkPhoto, thumbnail } from '../utils/photo.js';
import {
  CONFIDENCE_TEXT, PORTIONS, macroLine, photoEntry, portionLabel, scaleMacros, usageText,
} from '../utils/nutrition.js';

// Optionale Gramm-Angabe vor der Schätzung (gleiche Grenzen wie im Ernährungsdienst)
const MIN_GRAMS = 10;
const MAX_GRAMS = 3000;

// Hauptfunktion der Ernährungsseite: Foto wählen → optional Gramm angeben → KI schätzt → Nutzer prüft → Tagebuch.
// Nach einem Fehler kann dasselbe Foto erneut analysiert werden, ohne es neu auszuwählen.
export default function PhotoCapture({ authorized, usage, onSaved }) {
  const { t } = useTranslation('nutrition');
  const input = useRef(null);
  const library = useRef(null);
  const [file, setFile] = useState(null);
  const [grams, setGrams] = useState('');
  const [preview, setPreview] = useState('');
  const [thumb, setThumb] = useState('');
  const [estimate, setEstimate] = useState(null);
  const [factor, setFactor] = useState(1);
  const [edit, setEdit] = useState(null);
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');

  useEffect(() => () => { if (preview) URL.revokeObjectURL(preview); }, [preview]);

  function reset() {
    setFile(null);
    setGrams('');
    setPreview('');
    setThumb('');
    setEstimate(null);
    setFactor(1);
    setEdit(null);
    setError('');
    if (input.current) input.current.value = '';
    if (library.current) library.current.value = '';
  }

  function pick(e) {
    const chosen = e.target.files?.[0];
    if (!chosen) return;
    reset();
    setFile(chosen);
    setPreview(URL.createObjectURL(chosen));
    thumbnail(chosen).then(setThumb);
  }

  const gramsValue = grams === '' ? null : Number(grams);
  const gramsInvalid = gramsValue !== null && (gramsValue < MIN_GRAMS || gramsValue > MAX_GRAMS);

  // Analysiert das gewählte Foto; auch für "Nochmal versuchen" nach einem Fehler
  async function analyse() {
    if (!file || gramsInvalid) return;
    setError('');
    setBusy('analyse');
    try {
      const blob = await shrinkPhoto(file);
      setEstimate(await estimatePhoto(authorized, blob, gramsValue));
    } catch (err) {
      setError(tMessage(err.message));
    } finally {
      setBusy('');
      onSaved?.(false);
    }
  }

  async function save() {
    setBusy('save');
    setError('');
    try {
      const override = edit ? {
        kcal: Number(edit.kcal) || 0, proteinG: Number(edit.proteinG) || 0,
        carbsG: Number(edit.carbsG) || 0, fatG: Number(edit.fatG) || 0,
      } : null;
      await addLogEntry(authorized, { ...photoEntry(estimate, factor, override), description: edit?.dish || estimate.dish,
        ...(thumb ? { thumbnail: thumb } : {}) });
      reset();
      onSaved?.(true);
    } catch (err) {
      setError(tMessage(err.message));
    } finally {
      setBusy('');
    }
  }

  const shown = estimate && (edit ? null : scaleMacros(estimate.total, factor));
  const noneLeft = usage.photosLeft === 0;

  return (
    <section className="card photo-capture" aria-label={t('photo.aria')}>
      <input ref={input} type="file" accept="image/*" capture="environment" className="sr-only"
        id="meal-photo" onChange={pick} disabled={Boolean(busy) || noneLeft} />
      <input ref={library} type="file" accept="image/*" className="sr-only"
        id="meal-library" onChange={pick} disabled={Boolean(busy) || noneLeft} />

      {!preview && (
        <>
          <label htmlFor="meal-photo" className={`snap-button snap-camera${noneLeft ? ' is-disabled' : ''}`}>
            <Camera size={28} aria-hidden="true" />
            <span>
              <strong>{t('photo.take')}</strong>
              <small>{t('photo.takeHint')}</small>
            </span>
          </label>
          <label htmlFor="meal-library" className={`snap-button snap-library${noneLeft ? ' is-disabled' : ''}`}>
            <ImagePlus size={28} aria-hidden="true" />
            <span>
              <strong><span className="touch-only">{t('photo.library')}</span><span className="desktop-only">{t('photo.choose')}</span></strong>
              <small>{t('photo.libraryHint')}</small>
            </span>
          </label>
          <p className="usage">{usageText(usage.photosLeft, usage.photosPerDay, 'photos')}
            {noneLeft && ` ${t('photo.manualBelow')}`}</p>
          <p className="usage">{t('photo.privacy')}</p>
        </>
      )}

      {preview && (
        <div className={`photo-result${busy === 'analyse' ? ' is-analysing' : ''}`}>
          <div className={`photo-frame${busy === 'analyse' ? ' is-scanning' : ''}`}>
            <img src={preview} alt={t('photo.alt')} className="photo-preview" />
            {busy === 'analyse' && <span className="scan-line" aria-hidden="true" />}
          </div>
          <div className="photo-body">
            {busy === 'analyse' && (
              <div role="status" className="analysing">
                <Sparkles size={20} aria-hidden="true" className="analysing-icon" />
                <span>{t('photo.analysing')}<span className="dots" aria-hidden="true"><i>.</i><i>.</i><i>.</i></span></span>
                <small>{t('photo.analysingHint')}</small>
              </div>
            )}
            {error && <p role="alert" className="form-errors">{error}</p>}
            {!estimate && !busy && (
              <form className="photo-ready" onSubmit={e => { e.preventDefault(); analyse(); }}>
                <label className="diary-field photo-grams">
                  <span>{t('photo.gramsLabel')}</span>
                  <span className="grams-input">
                    <input inputMode="numeric" enterKeyHint="go" value={grams} maxLength={4}
                      placeholder={t('photo.gramsPlaceholder')} aria-invalid={gramsInvalid}
                      aria-describedby="photo-grams-hint"
                      onChange={e => setGrams(e.target.value.replace(/\D/g, ''))} />
                    <span aria-hidden="true">{t('photo.gramsUnit')}</span>
                  </span>
                  <small id="photo-grams-hint" className={gramsInvalid ? 'grams-hint is-invalid' : 'grams-hint'}>
                    {gramsInvalid ? t('photo.gramsRange', { min: MIN_GRAMS, max: MAX_GRAMS }) : t('photo.gramsHint')}
                  </small>
                </label>
                <div className="meal-actions">
                  <button type="submit" className="btn-primary" disabled={gramsInvalid || noneLeft}>
                    {error
                      ? <><RotateCw size={16} aria-hidden="true" /> {t('photo.retry')}</>
                      : <><Sparkles size={16} aria-hidden="true" /> {t('photo.analyse')}</>}
                  </button>
                  <button type="button" className="btn-secondary" onClick={reset}>
                    <ImagePlus size={16} aria-hidden="true" /> {t('photo.another')}
                  </button>
                </div>
              </form>
            )}
            {estimate && (
              <>
                <h3>{estimate.dish}</h3>
                <p className="ai-note"><span className="ai-badge">{t('legal:ai.badge')}</span> {t('legal:ai.estimate')}</p>
                <p className={`confidence confidence-${estimate.confidence}`}>{CONFIDENCE_TEXT[estimate.confidence]}</p>
                <ul className="photo-items">
                  {estimate.items.map(i => (
                    <li key={i.name}><span>{i.name}</span><span>{t('photo.itemLine', { grams: Math.round(i.grams * factor), kcal: Math.round(i.macros.kcal * factor) })}</span></li>
                  ))}
                </ul>
                {estimate.note && <p className="training-sub">{estimate.note}</p>}

                {!edit && (
                  <>
                    <p className="portion-label">{t('photo.howMuch')}</p>
                    <div className="option-chips" role="radiogroup" aria-label={t('photo.portion')}>
                      {PORTIONS.map(p => (
                        <button key={p} type="button" role="radio" aria-checked={factor === p}
                          className={`sort-chip${factor === p ? ' is-active' : ''}`} onClick={() => setFactor(p)}>
                          {portionLabel(p)}
                        </button>
                      ))}
                    </div>
                    <p className="photo-total"><strong>{formatNumber(shown.kcal)} {t('common:kcal')}</strong> · {t('photo.totalRest', {
                      protein: formatNumber(shown.proteinG), carbs: formatNumber(shown.carbsG), fat: formatNumber(shown.fatG) })}</p>
                  </>
                )}

                {edit && (
                  <div className="photo-edit">
                    <label className="diary-field"><span>{t('photo.name')}</span>
                      <input value={edit.dish} maxLength={120} onChange={e => setEdit(v => ({ ...v, dish: e.target.value }))} /></label>
                    <div className="diary-numbers">
                      {[['kcal', t('common:kcal')], ['proteinG', t('diary.protein')], ['carbsG', t('diary.carbs')], ['fatG', t('diary.fat')]].map(([k, l]) => (
                        <label key={k} className="diary-field"><span>{l}</span>
                          <input inputMode="numeric" value={edit[k]}
                            onChange={e => setEdit(v => ({ ...v, [k]: e.target.value.replace(/\D/g, '') }))} /></label>
                      ))}
                    </div>
                  </div>
                )}

                <div className="meal-actions">
                  <button type="button" className="btn-primary" disabled={Boolean(busy)} onClick={save}>
                    <Check size={16} aria-hidden="true" /> {busy === 'save' ? t('common:saving') : t('diary.add')}
                  </button>
                  {!edit && (
                    <button type="button" className="btn-secondary" onClick={() => setEdit({
                      dish: estimate.dish, ...Object.fromEntries(Object.entries(scaleMacros(estimate.total, factor))
                        .map(([k, v]) => [k, String(v)])),
                    })}><Pencil size={16} aria-hidden="true" /> {t('photo.editNumbers')}</button>
                  )}
                  <button type="button" className="btn-secondary" disabled={Boolean(busy)} onClick={reset}>
                    <X size={16} aria-hidden="true" /> {t('photo.discard')}
                  </button>
                </div>
              </>
            )}
          </div>
        </div>
      )}
    </section>
  );
}
