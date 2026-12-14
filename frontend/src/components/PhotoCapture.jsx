import { useEffect, useRef, useState } from 'react';
import { Camera, Check, ImagePlus, Pencil, Sparkles, X } from 'lucide-react';
import { estimatePhoto, addLogEntry } from '../api/nutrition.js';
import { shrinkPhoto, thumbnail } from '../utils/photo.js';
import {
  CONFIDENCE_TEXT, PORTIONS, macroLine, photoEntry, portionLabel, scaleMacros, usageText,
} from '../utils/nutrition.js';

// Hauptfunktion der Ernährungsseite: Foto machen → KI schätzt → Nutzer prüft → Tagebuch
export default function PhotoCapture({ authorized, usage, onSaved }) {
  const input = useRef(null);
  const library = useRef(null);
  const [preview, setPreview] = useState('');
  const [thumb, setThumb] = useState('');
  const [estimate, setEstimate] = useState(null);
  const [factor, setFactor] = useState(1);
  const [edit, setEdit] = useState(null);
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');

  useEffect(() => () => { if (preview) URL.revokeObjectURL(preview); }, [preview]);

  function reset() {
    setPreview('');
    setThumb('');
    setEstimate(null);
    setFactor(1);
    setEdit(null);
    setError('');
    if (input.current) input.current.value = '';
    if (library.current) library.current.value = '';
  }

  async function pick(e) {
    const file = e.target.files?.[0];
    if (!file) return;
    reset();
    setPreview(URL.createObjectURL(file));
    thumbnail(file).then(setThumb);
    setBusy('analyse');
    try {
      const blob = await shrinkPhoto(file);
      setEstimate(await estimatePhoto(authorized, blob));
    } catch (err) {
      setError(err.message);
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
      setError(err.message);
    } finally {
      setBusy('');
    }
  }

  const shown = estimate && (edit ? null : scaleMacros(estimate.total, factor));
  const noneLeft = usage.photosLeft === 0;

  return (
    <section className="card photo-capture" aria-label="Log a meal with a photo">
      <input ref={input} type="file" accept="image/*" capture="environment" className="sr-only"
        id="meal-photo" onChange={pick} disabled={Boolean(busy) || noneLeft} />
      <input ref={library} type="file" accept="image/*" className="sr-only"
        id="meal-library" onChange={pick} disabled={Boolean(busy) || noneLeft} />

      {!preview && (
        <>
          <label htmlFor="meal-photo" className={`snap-button snap-camera${noneLeft ? ' is-disabled' : ''}`}>
            <Camera size={28} aria-hidden="true" />
            <span>
              <strong>Take photo</strong>
              <small>Use the camera. The AI estimates calories and macros.</small>
            </span>
          </label>
          <label htmlFor="meal-library" className={`snap-button snap-library${noneLeft ? ' is-disabled' : ''}`}>
            <ImagePlus size={28} aria-hidden="true" />
            <span>
              <strong><span className="touch-only">Choose from library</span><span className="desktop-only">Choose a photo</span></strong>
              <small>Pick a photo you already took.</small>
            </span>
          </label>
          <p className="usage">{usageText(usage.photosLeft, usage.photosPerDay, 'photo estimates')}
            {noneLeft && ' You can still add food manually below.'}</p>
          <p className="usage">Only the photo you pick is used. BeBetter never sees the rest of your library.</p>
        </>
      )}

      {preview && (
        <div className={`photo-result${busy === 'analyse' ? ' is-analysing' : ''}`}>
          <div className={`photo-frame${busy === 'analyse' ? ' is-scanning' : ''}`}>
            <img src={preview} alt="Your meal" className="photo-preview" />
            {busy === 'analyse' && <span className="scan-line" aria-hidden="true" />}
          </div>
          <div className="photo-body">
            {busy === 'analyse' && (
              <div role="status" className="analysing">
                <Sparkles size={20} aria-hidden="true" className="analysing-icon" />
                <span>Analysing your meal<span className="dots" aria-hidden="true"><i>.</i><i>.</i><i>.</i></span></span>
                <small>Recognising food, portions and calories. This can take a few seconds.</small>
              </div>
            )}
            {error && (
              <>
                <p role="alert" className="form-errors">{error}</p>
                <button type="button" className="btn-secondary" onClick={reset}>
                  <ImagePlus size={16} aria-hidden="true" /> Try another photo
                </button>
              </>
            )}
            {estimate && (
              <>
                <h3>{estimate.dish}</h3>
                <p className={`confidence confidence-${estimate.confidence}`}>{CONFIDENCE_TEXT[estimate.confidence]}</p>
                <ul className="photo-items">
                  {estimate.items.map(i => (
                    <li key={i.name}><span>{i.name}</span><span>~{Math.round(i.grams * factor)} g · {Math.round(i.macros.kcal * factor)} kcal</span></li>
                  ))}
                </ul>
                {estimate.note && <p className="training-sub">{estimate.note}</p>}

                {!edit && (
                  <>
                    <p className="portion-label">How much did you eat?</p>
                    <div className="option-chips" role="radiogroup" aria-label="Portion">
                      {PORTIONS.map(p => (
                        <button key={p} type="button" role="radio" aria-checked={factor === p}
                          className={`sort-chip${factor === p ? ' is-active' : ''}`} onClick={() => setFactor(p)}>
                          {portionLabel(p)}
                        </button>
                      ))}
                    </div>
                    <p className="photo-total"><strong>{shown.kcal} kcal</strong> · {shown.proteinG} g protein ·
                      {' '}{shown.carbsG} g carbs · {shown.fatG} g fat</p>
                  </>
                )}

                {edit && (
                  <div className="photo-edit">
                    <label className="diary-field"><span>Name</span>
                      <input value={edit.dish} maxLength={120} onChange={e => setEdit(v => ({ ...v, dish: e.target.value }))} /></label>
                    <div className="diary-numbers">
                      {[['kcal', 'kcal'], ['proteinG', 'Protein g'], ['carbsG', 'Carbs g'], ['fatG', 'Fat g']].map(([k, l]) => (
                        <label key={k} className="diary-field"><span>{l}</span>
                          <input inputMode="numeric" value={edit[k]}
                            onChange={e => setEdit(v => ({ ...v, [k]: e.target.value.replace(/\D/g, '') }))} /></label>
                      ))}
                    </div>
                  </div>
                )}

                <div className="meal-actions">
                  <button type="button" className="btn-primary" disabled={Boolean(busy)} onClick={save}>
                    <Check size={16} aria-hidden="true" /> {busy === 'save' ? 'Saving...' : 'Add to diary'}
                  </button>
                  {!edit && (
                    <button type="button" className="btn-secondary" onClick={() => setEdit({
                      dish: estimate.dish, ...Object.fromEntries(Object.entries(scaleMacros(estimate.total, factor))
                        .map(([k, v]) => [k, String(v)])),
                    })}><Pencil size={16} aria-hidden="true" /> Edit numbers</button>
                  )}
                  <button type="button" className="btn-secondary" disabled={Boolean(busy)} onClick={reset}>
                    <X size={16} aria-hidden="true" /> Discard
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
