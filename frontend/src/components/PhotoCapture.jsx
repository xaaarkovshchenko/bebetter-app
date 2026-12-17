import { forwardRef, useEffect, useImperativeHandle, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { tMessage } from '../i18n/index.js';
import { formatNumber } from '../utils/locale.js';
import { Camera, Check, ImagePlus, Info, Pencil, RotateCw, Sparkles } from 'lucide-react';
import { estimatePhoto, addLogEntry } from '../api/nutrition.js';
import { shrinkPhoto, thumbnail } from '../utils/photo.js';
import {
  PORTIONS, SLOT_LABELS, SLOT_ORDER, photoEntry, portionLabel, scaleMacros, slotForHour,
} from '../utils/nutrition.js';
import Sheet from './nutrition/Sheet.jsx';
import SlotChips from './nutrition/SlotChips.jsx';

// Optionale Gramm-Angabe vor der Schätzung (gleiche Grenzen wie im Ernährungsdienst)
const MIN_GRAMS = 10;
const MAX_GRAMS = 3000;
const CONF_LEVEL = { low: 1, medium: 2, high: 3 };

// Hauptfunktion der Ernährungsseite: großer Knopf „Mahlzeit per Foto“ (mit Galerie, Text, Zuletzt gegessen) →
// Foto wählen → optional Gramm angeben → KI schätzt → Nutzer prüft im Fenster (Mahlzeit, Portion, Zahlen) → Tagebuch.
// Nach einem Fehler oder bei einer schlechten Schätzung kann dasselbe Foto erneut analysiert werden.
const PhotoCapture = forwardRef(function PhotoCapture({ authorized, today, onSaved }, apiRef) {
  const { t } = useTranslation('nutrition');
  const input = useRef(null);
  const library = useRef(null);
  const [file, setFile] = useState(null);
  const [grams, setGrams] = useState('');
  const [preview, setPreview] = useState('');
  const [thumb, setThumb] = useState('');
  const [estimate, setEstimate] = useState(null);
  const [factor, setFactor] = useState(1);
  const [gramsEdit, setGramsEdit] = useState(null);
  const [itemG, setItemG] = useState({});
  const [itemOpen, setItemOpen] = useState(null);
  const [slot, setSlot] = useState(slotForHour(new Date().getHours()));
  const [edit, setEdit] = useState(null);
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');
  const usage = today.usage;
  const noneLeft = usage.photosLeft === 0;

  useEffect(() => () => { if (preview) URL.revokeObjectURL(preview); }, [preview]);

  // Das Plus-Fenster der Seite öffnet Kamera oder Galerie über diese Funktionen
  useImperativeHandle(apiRef, () => ({
    openCamera() { input.current?.click(); },
    openLibrary() { library.current?.click(); },
  }));

  function reset() {
    setFile(null);
    setGrams('');
    setPreview('');
    setThumb('');
    setEstimate(null);
    setFactor(1);
    setGramsEdit(null);
    setItemG({});
    setItemOpen(null);
    setEdit(null);
    setError('');
    if (input.current) input.current.value = '';
    if (library.current) library.current.value = '';
  }

  function pick(e) {
    const chosen = e.target.files?.[0];
    if (!chosen) return;
    const keep = slot;
    reset();
    setSlot(keep);
    setFile(chosen);
    setPreview(URL.createObjectURL(chosen));
    thumbnail(chosen).then(setThumb);
  }

  const gramsValue = grams === '' ? null : Number(grams);
  const gramsInvalid = gramsValue !== null && (gramsValue < MIN_GRAMS || gramsValue > MAX_GRAMS);

  // Analysiert das gewählte Foto; auch für „Nochmal versuchen“
  async function analyse() {
    if (!file || gramsInvalid) return;
    setError('');
    setEstimate(null);
    setEdit(null);
    setFactor(1);
    setGramsEdit(null);
    setItemG({});
    setItemOpen(null);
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
      } : (changed ? shown : null);
      await addLogEntry(authorized, { ...photoEntry(estimate, factor, override), description: edit?.dish || estimate.dish,
        slot, ...(thumb ? { thumbnail: thumb } : {}) });
      reset();
      onSaved?.(true);
    } catch (err) {
      setError(tMessage(err.message));
    } finally {
      setBusy('');
    }
  }

  // Einzelne Bestandteile lassen sich ändern: die Summe wird um den Unterschied angepasst
  const changed = estimate ? estimate.items.some(i => itemG[i.name] !== undefined) : false;
  const itemGrams = i => (itemG[i.name] !== undefined ? Number(itemG[i.name]) || 0 : Math.round(i.grams * factor));
  const shown = estimate && (edit ? null : (() => {
    const base = scaleMacros(estimate.total, factor);
    if (!changed) return base;
    const sum = { ...base };
    estimate.items.forEach(i => {
      if (itemG[i.name] === undefined || !i.grams) return;
      const delta = Number(itemG[i.name] || 0) / i.grams - factor;
      sum.kcal += i.macros.kcal * delta; sum.proteinG += i.macros.proteinG * delta;
      sum.carbsG += i.macros.carbsG * delta; sum.fatG += i.macros.fatG * delta;
    });
    return Object.fromEntries(Object.entries(sum).map(([k, v]) => [k, Math.max(0, k === 'kcal' ? Math.round(v) : Math.round(v * 10) / 10)]));
  })());
  const totalGrams = estimate ? estimate.items.reduce((a, i) => a + i.grams, 0) : 0;
  const goalKcal = today.targets.daily.kcal;
  const kcalNow = edit ? Number(edit.kcal) || 0 : shown?.kcal ?? 0;
  const afterKcal = today.eaten.kcal + kcalNow;
  const nearest = PORTIONS.reduce((a, p) => (Math.abs(p - factor) < Math.abs(a - factor) ? p : a), PORTIONS[0]);

  function setGramsTotal(text) {
    const digits = text.replace(/\D/g, '').slice(0, 4);
    setGramsEdit(digits);
    setItemG({});
    const value = Number(digits);
    if (totalGrams > 0 && value >= MIN_GRAMS && value <= MAX_GRAMS) setFactor(Math.min(4, value / totalGrams));
  }

  return (
    <>
      <input ref={input} type="file" accept="image/*" capture="environment" className="sr-only"
        id="meal-photo" onChange={pick} disabled={Boolean(busy) || noneLeft} />
      <input ref={library} type="file" accept="image/*" className="sr-only"
        id="meal-library" onChange={pick} disabled={Boolean(busy) || noneLeft} />

      <label htmlFor="meal-photo" className={`snap-button snap-camera${noneLeft ? ' is-disabled' : ''}`}>
        <span className="snap-icon"><Camera size={22} aria-hidden="true" /></span>
        <span><strong>{t('photo.take')}</strong></span>
      </label>
      {noneLeft && <p className="usage">{t('photo.manualBelow')}</p>}

      {preview && (
        <Sheet title={t('review.title')} bare={Boolean(estimate)} onClose={() => { if (!busy) reset(); }}>
          {!estimate && (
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
                {!busy && (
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
                      <button type="button" className="btn-secondary" onClick={() => library.current?.click()}>
                        <ImagePlus size={16} aria-hidden="true" /> {t('photo.another')}
                      </button>
                    </div>
                  </form>
                )}
              </div>
            </div>
          )}

          {estimate && (
            <div className="review">
              <div className="review-head">
                <div className="photo-frame is-small"><img src={preview} alt={t('photo.alt')} className="photo-preview" /></div>
                <div className="review-title">
                  <h3>{estimate.dish}</h3>
                  <p className="review-conf">{t('review.confidence')}
                    <span className={`conf-bars level-${CONF_LEVEL[estimate.confidence] ?? 2}`} aria-hidden="true"><i /><i /><i /></span>
                    {t(`review.level.${estimate.confidence}`, { defaultValue: '' })}</p>
                  <p className="review-hint"><Info size={16} aria-hidden="true" /> <span>{t('review.checkHint')}</span></p>
                </div>
              </div>
              {error && <p role="alert" className="form-errors">{error}</p>}

              <SlotChips value={slot} onChange={setSlot} slots={SLOT_ORDER} labels={SLOT_LABELS} />

              {!edit && (
                <>
                  <div className="portion-head">
                    <label htmlFor="portion-range" className="portion-label">{t('review.portion')}</label>
                    {totalGrams > 0 && <span className="training-sub">{t('review.detected', { grams: Math.round(totalGrams) })}</span>}
                  </div>
                  <input id="portion-range" type="range" className="portion-range" min={0} max={PORTIONS.length - 1} step={1}
                    value={PORTIONS.indexOf(nearest)} aria-valuetext={portionLabel(nearest)}
                    style={{ '--fill': `${(PORTIONS.indexOf(nearest) / (PORTIONS.length - 1)) * 100}%` }}
                    onChange={e => { setFactor(PORTIONS[Number(e.target.value)]); setGramsEdit(null); setItemG({}); }} />
                  <div className="portion-ticks" aria-hidden="true">
                    {PORTIONS.map(p => <span key={p} className={p === nearest ? 'is-on' : ''}>{portionLabel(p)}</span>)}
                  </div>
                  {totalGrams > 0 && (
                    <label className="portion-grams">
                      <span>{t('review.orGrams')}</span>
                      <span className="grams-input">
                        <input inputMode="numeric" value={gramsEdit ?? String(Math.round(totalGrams * factor))}
                          onChange={e => setGramsTotal(e.target.value)} />
                        <span aria-hidden="true">{t('photo.gramsUnit')}</span>
                      </span>
                    </label>
                  )}
                </>
              )}

              <div className="portion-head">
                <p className="portion-label">{t('review.parts')}</p>
                {!edit && <span className="training-sub">{t('review.tapToEdit')}</span>}
              </div>
              <ul className="photo-items">
                {estimate.items.map(i => (
                  <li key={i.name}>
                    {edit
                      ? <><span>{i.name}</span><span>{Math.round(i.grams)} {t('common:gram')}</span></>
                      : itemOpen === i.name
                        ? (
                          <>
                            <span>{i.name}</span>
                            <span className="grams-input item-input">
                              <input inputMode="numeric" autoFocus aria-label={`${i.name} ${t('common:gram')}`}
                                value={itemG[i.name] ?? String(itemGrams(i))}
                                onChange={e => setItemG(v => ({ ...v, [i.name]: e.target.value.replace(/\D/g, '').slice(0, 4) }))}
                                onBlur={() => setItemOpen(null)}
                                onKeyDown={e => { if (e.key === 'Enter' || e.key === 'Escape') { e.stopPropagation(); setItemOpen(null); } }} />
                              <span aria-hidden="true">{t('photo.gramsUnit')}</span>
                            </span>
                          </>
                        )
                        : (
                          <button type="button" className="item-row" onClick={() => setItemOpen(i.name)}
                            aria-label={`${i.name}: ${itemGrams(i)} ${t('common:gram')}`}>
                            <span>{i.name}</span><span>{itemGrams(i)} {t('common:gram')}</span>
                          </button>
                        )}
                  </li>
                ))}
              </ul>
              {estimate.note && <p className="training-sub">{estimate.note}</p>}

              {!edit && (
                <ul className="review-sum">
                  <li className="sum-kcal"><small>{t('common:kcal')}</small><strong>{formatNumber(shown.kcal)}</strong></li>
                  <li className="sum-protein"><small>{t('macro.protein')}</small><strong>{formatNumber(shown.proteinG)} {t('common:gram')}</strong></li>
                  <li className="sum-carbs"><small>{t('macro.carbsShort')}</small><strong>{formatNumber(shown.carbsG)} {t('common:gram')}</strong></li>
                  <li className="sum-fat"><small>{t('macro.fat')}</small><strong>{formatNumber(shown.fatG)} {t('common:gram')}</strong></li>
                </ul>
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

              <p className="review-after">{afterKcal > goalKcal
                ? t('review.afterOver', { eaten: formatNumber(afterKcal), goal: formatNumber(goalKcal), over: formatNumber(afterKcal - goalKcal) })
                : t('review.after', { eaten: formatNumber(afterKcal), goal: formatNumber(goalKcal), left: formatNumber(goalKcal - afterKcal) })}</p>

              <div className="meal-actions review-actions">
                <button type="button" className="btn-secondary" disabled={Boolean(busy) || noneLeft} onClick={analyse}>
                  <RotateCw size={16} aria-hidden="true" /> {t('photo.retry')}
                </button>
                <button type="button" className="btn-primary" disabled={Boolean(busy)} onClick={save}>
                  <Check size={16} aria-hidden="true" /> {busy === 'save' ? t('common:saving') : t('review.save')}
                </button>
              </div>
              {!edit && (
                <button type="button" className="link-like review-numbers" onClick={() => setEdit({
                  dish: estimate.dish, ...Object.fromEntries(Object.entries(shown).map(([k, v]) => [k, String(Math.round(v))])),
                })}><Pencil size={14} aria-hidden="true" /> {t('photo.editNumbers')}</button>
              )}
              <p className="usage">{t('review.note', { left: usage.photosLeft })}</p>
            </div>
          )}
        </Sheet>
      )}
    </>
  );
});

export default PhotoCapture;
