import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext.jsx';
import { profileErrors, profileBody } from '../utils/validation.js';
import { loadDraft, saveDraft, clearDraft } from '../utils/onboardingDraft.js';
import { Check, Dumbbell, Flame, HeartPulse } from 'lucide-react';
import FormErrors from '../components/FormErrors.jsx';
import Hint from '../components/Hint.jsx';
import { useTranslation } from 'react-i18next';
import { unitLabel } from '../utils/locale.js';
// KI-Log Nr. 11, 13, 17
const DAYS = ['MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT', 'SUN'];
// Werte je Auswahl; die Texte stehen in common.json (gender.*, goal.*, level.*, equipment.*, day.*)
const GENDERS = ['male', 'female', 'diverse'];
const GOALS = ['muscle_gain', 'fat_loss', 'health'];
const LEVELS = ['beginner', 'advanced'];
const EQUIPMENT = ['gym', 'home', 'bodyweight'];
const GOAL_ICONS = { muscle_gain: Dumbbell, fat_loss: Flame, health: HeartPulse };
const STEPS = ['steps.personal', 'steps.training', 'steps.review'];

// Übersicht der Profildaten (Schritt 3 und nach dem Speichern)
function Summary({ personal, training }) {
    const { t } = useTranslation();
    // Nur für die Anzeige: Tage in Wochenreihenfolge und ausgeschrieben
    const dayText = days => DAYS.filter(d => days.includes(d)).map(d => t(`day.${d}`)).join(', ');
    const rows = [
        [t('fields.age'), t('onboarding:years', { count: Number(personal.age) })],
        [t('fields.height'), `${personal.height} ${unitLabel('cm')}`],
        [t('fields.weight'), `${personal.weight} ${unitLabel('kg')}`],
        [t('fields.gender'), personal.gender ? t(`gender.${personal.gender}`) : ''],
        [t('fields.goal'), training.goal ? t(`goal.${training.goal}`) : ''],
        [t('fields.fitnessLevel'), training.fitnessLevel ? t(`level.${training.fitnessLevel}`) : ''],
        [t('fields.equipment'), t(`equipment.${training.equipment || 'gym'}`)],
        [t('fields.trainingDays'), dayText(training.trainingDays)],
    ];
    return (
        <dl className="summary">
            {rows.map(([term, value]) => (
                <div key={term}>
                    <dt>{term}</dt>
                    <dd>{value}</dd>
                </div>
            ))}
        </dl>
    );
}

export default function OnboardingPage() {
    const { user, authorized, markProfileCompleted } = useAuth();
    const navigate = useNavigate();
    const { t } = useTranslation('onboarding');

    const [form, setForm] = useState(() => loadDraft(user.userId));
    const [step, setStep] = useState(1);
    const [fields, setFields] = useState({});
    const [message, setMessage] = useState('');
    const [warning, setWarning] = useState('');
    const [saved, setSaved] = useState(null);
    const [busy, setBusy] = useState(true);
    const [ready, setReady] = useState(false);

    // Vorhandenes Profil aus der Datenbank laden.
    useEffect(() => {
        let active = true;

        authorized('/profile')
            .then(data => {
                if (active) {
                    setSaved(data);
                    setReady(true);
                }
            })
            .catch(e => {
                if (!active) return;

                if (e.message === 'Profile not found.') {
                    setReady(true);
                } else {
                    setMessage(e.message);
                }
            })
            .finally(() => {
                if (active) setBusy(false);
            });

        return () => {
            active = false;
        };
    }, [user.userId]);

    function change(name, value) {
        const next = { ...form, [name]: value };
        setForm(next);

        if (!saveDraft(user.userId, next)) {
            setWarning(t('draftWarning'));
        }
    }

    function next() {
        const errors = profileErrors(form);

        const names =
            step === 1
                ? ['age', 'gender', 'height', 'weight']
                : ['goal', 'fitnessLevel', 'trainingDays'];

        const current = Object.fromEntries(
            Object.entries(errors).filter(([k]) => names.includes(k))
        );

        setFields(current);

        if (!Object.keys(current).length) {
            setStep(step + 1);
        }
    }

    async function submit(event) {
        event.preventDefault();

        if (step !== 3) {
            next();
            return;
        }

        const errors = profileErrors(form);
        setFields(errors);
        setMessage('');

        if (Object.keys(errors).length) return;

        setBusy(true);

        try {
            const data = await authorized('/profile', {
                method: 'POST',
                body: profileBody(form),
            });

            // Den Entwurf erst nach erfolgreichem Speichern löschen.
            clearDraft(user.userId);

            // Den Profilstatus im AuthContext aktualisieren.
            markProfileCompleted();

            // Die gespeicherten Profildaten anzeigen.
            setSaved(data);

            // Nach erfolgreichem Speichern zur Trainingsseite wechseln.
            // Dort wird der Trainingsplan erstellt.
            navigate('/training');
        } catch (e) {
            // Bei einem Fehler bleiben die Eingaben erhalten.
            setMessage(e.message);
            setFields(e.fields || {});
        } finally {
            setBusy(false);
        }
    }

    function select(name, label, values, textKey) {
        return (
            <label>
                {label}
                <select
                    value={form[name]}
                    onChange={e => change(name, e.target.value)}
                >
                    <option value="">{t('pleaseSelect')}</option>
                    {values.map(value => (
                        <option key={value} value={value}>
                            {t(`common:${textKey}.${value}`)}
                        </option>
                    ))}
                </select>
            </label>
        );
    }

    // Auswahlkarten (Radio-Buttons): gleiche Werte wie die bisherigen Auswahllisten
    function choices(name, label, values, textKey, icons = {}, extra = null) {
        return (
            <fieldset className="choice-group">
                <legend>{label}</legend>
                <div className="choice-grid">
                    {values.map(value => {
                        const Icon = icons[value];
                        return (
                            <label key={value} className="choice">
                                <input
                                    type="radio"
                                    name={name}
                                    value={value}
                                    checked={form[name] === value}
                                    onChange={() => change(name, value)}
                                />
                                {Icon && (
                                    <Icon
                                        size={22}
                                        aria-hidden="true"
                                        className={Icon === Dumbbell ? 'icon-dumbbell' : undefined}
                                    />
                                )}
                                <span>{t(`common:${textKey}.${value}`)}</span>
                            </label>
                        );
                    })}
                </div>
                {extra}
            </fieldset>
        );
    }

    if (saved) {
        return (
            <section className="card onboarding">
                <h2>{t('saved')}</h2>

                <Summary personal={saved.personal} training={saved.training} />

                {/*Link zur Trainingsseite */}
                <div className="form-actions">
                    <Link className="link-button" to="/profile">{t('editProfile')}</Link>
                    <Link className="link-button btn-primary" to="/training">{t('goTraining')}</Link>
                </div>
            </section>
        );
    }

    return (
        <section className="card onboarding">
            <header className="onboarding-header">
                <h2>{t('title')}</h2>
                <ol className="steps" aria-label={t('stepOf', { step, total: 3 })}>
                    {STEPS.map((label, i) => {
                        const number = i + 1;
                        return (
                            <li
                                key={label}
                                className={number < step ? 'done' : undefined}
                                aria-current={number === step ? 'step' : undefined}
                            >
                                <span className="step-number">
                                    {number < step ? <Check size={14} aria-hidden="true" /> : number}
                                </span>
                                <span className="step-label">{t(label)}</span>
                            </li>
                        );
                    })}
                </ol>
            </header>

            <FormErrors
                message={message}
                fields={fields}
            />

            {warning && <p role="alert">{warning}</p>}

            {!ready && !busy && (
                <p>
                    {t('loadFailed')}{' '}
                    <button
                        type="button"
                        onClick={() => window.location.reload()}
                    >
                        {t('reload')}
                    </button>
                </p>
            )}

            <form onSubmit={submit} noValidate>
                <fieldset disabled={busy || !ready}>
                    {step === 1 && (
                        <div className="form-grid">
                            {['age', 'height', 'weight'].map(name => (
                                <label key={name}>
                                    {t(`common:fields.${name}${name === 'age' ? 'Years' : name === 'height' ? 'Cm' : 'Kg'}`)}

                                    <input
                                        inputMode={name === 'weight' ? 'decimal' : 'numeric'}
                                        value={form[name]}
                                        onChange={e => change(name, e.target.value)}
                                    />
                                </label>
                            ))}

                            {select('gender', t('common:fields.gender'), GENDERS, 'gender')}
                        </div>
                    )}

                    {step === 2 && (
                        <>
                            {choices('goal', t('common:fields.goal'), GOALS, 'goal', GOAL_ICONS)}
                            {choices('fitnessLevel', t('common:fields.fitnessLevel'), LEVELS, 'level', {},
                                // Aufklappbarer Hinweis: was Anfänger (noch) nicht vorgeschlagen bekommen
                                <Hint className="level-hint" label={t('levelHint.label')}>
                                    <p>{t('levelHint.body')}</p>
                                    <p>{t('levelHint.later')}</p>
                                </Hint>
                            )}
                            {choices('equipment', t('common:fields.equipment'), EQUIPMENT, 'equipment')}

                            <fieldset className="choice-group">
                                <legend>{t('common:fields.trainingDays')}</legend>
                                <p className="hint">
                                    {t('daysHint')}
                                </p>

                                <div className="day-options">
                                    {DAYS.map(day => (
                                        <label key={day}>
                                            <input
                                                type="checkbox"
                                                checked={form.trainingDays.includes(day)}
                                                onChange={e =>
                                                    change(
                                                        'trainingDays',
                                                        e.target.checked
                                                            ? [...form.trainingDays, day]
                                                            : form.trainingDays.filter(d => d !== day)
                                                    )
                                                }
                                            />
                                            {t(`common:day.${day}`)}
                                        </label>
                                    ))}
                                </div>
                            </fieldset>
                        </>
                    )}

                    {step === 3 && (
                        <>
                            <p>{t('check')}</p>
                            <Summary
                                personal={form}
                                training={form}
                            />
                        </>
                    )}

                    <div className="form-actions">
                        {step > 1 && (
                            <button
                                type="button"
                                onClick={() => {
                                    setFields({});
                                    setStep(step - 1);
                                }}
                            >
                                {t('common:back')}
                            </button>
                        )}

                        {/* key: getrennte Buttons, damit der Klick auf "Next" nie als "Save profile" gilt */}
                        {step < 3 ? (
                            <button key="next" type="button" className="btn-primary" onClick={next}>
                                {t('common:next')}
                            </button>
                        ) : (
                            <button key="save" type="submit" className="btn-primary">
                                {busy ? t('common:saving') : t('save')}
                            </button>
                        )}
                    </div>
                </fieldset>
            </form>

            {message === 'Profile already exists.' && (
                <button
                    type="button"
                    onClick={() => window.location.reload()}
                >
                    {t('loadSaved')}
                </button>
            )}
        </section>
    );
}