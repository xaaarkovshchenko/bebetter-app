import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { BarChart3, ChevronRight, ClipboardList, Pencil, Settings, Star } from 'lucide-react';
import { Trans, useTranslation } from 'react-i18next';
import { tMessage } from '../i18n/index.js';
import { formatDate, unitLabel } from '../utils/locale.js';
import { useAuth } from '../context/AuthContext.jsx';
import { loadProfile, updateProfile } from '../api/profile.js';
import { loadAccount, loadTrainingSummary, updateAvatar } from '../api/account.js';
import { profileForm } from '../utils/profileForm.js';
import { formatVolume } from '../utils/units.js';
import Avatar, { AvatarDialog } from '../components/Avatar.jsx';
import EditDataDialog from '../components/EditDataDialog.jsx';
import StillImage from '../components/StillImage.jsx';
import InfoTip from '../components/InfoTip.jsx';
import CountUp from '../components/CountUp.jsx';
import { BodyWeightCard, DesignCard, ProgressPhotosCard } from '../components/BodyCards.jsx';
import { loadPhotos, loadWeights } from '../api/body.js';
import { loadProgress, loadRecords } from '../api/plan.js';
import { loadNutritionHistory, loadToday } from '../api/nutrition.js';
import { ConsistencyCard, MuscleBalanceCard, NutritionTrendCard, TopRecordsCard, WeekGoalCard } from '../components/ProfileInsights.jsx';
// KI-Log Nr. 17

const longDate = iso => formatDate(iso, { day: 'numeric', month: 'short', year: 'numeric' });

function Title({ icon: Icon, id, children, aside, tip }) {
  return (
    <div className="card-title">
      <Icon size={20} aria-hidden="true" />
      <h2 id={id}>{children}</h2>
      {tip}
      {aside}
    </div>
  );
}

// Lesen mit Lade- und Fehlerzustand
function useLoad(load, deps) {
  const [state, setState] = useState({ data: null, error: '', busy: true });
  useEffect(() => {
    let active = true;
    setState(s => ({ ...s, busy: true }));
    load()
      .then(data => { if (active) setState({ data, error: '', busy: false }); })
      .catch(e => { if (active) setState({ data: null, error: e.message, busy: false }); });   // englisch, übersetzt beim Anzeigen
    return () => { active = false; };
  }, deps);
  return [state, data => setState({ data, error: '', busy: false })];
}

function TrainingNumbers({ state }) {
  const { t } = useTranslation('profile');
  const s = state.data;
  const title = <Title icon={BarChart3} id="numbers-title"
    tip={s?.trainings > 0 ? <InfoTip id="numbers">{t('numbers.volumeNote', { count: s.weeksWithBeBetter })}</InfoTip> : null}
    aside={<span className="card-aside">{t('numbers.since')}</span>}>
    {t('numbers.title')}</Title>;
  if (state.busy) return <section className="dash-card numbers-card" aria-busy="true">{title}<p className="dash-empty">{t('common:loading')}</p></section>;
  if (!s) return <section className="dash-card numbers-card">{title}<p role="alert" className="dash-empty">{tMessage(state.error)}</p></section>;

  return (
    <section className="dash-card numbers-card" aria-labelledby="numbers-title">
      {title}
      {s.trainings === 0 ? (
        <>
          <ul className="stat-tiles">
            <li><strong>{s.weeksWithBeBetter}</strong><span>{t('numbers.weeksWith', { count: s.weeksWithBeBetter })}</span></li>
          </ul>
          <div className="profile-empty">
            <p>{t('numbers.empty')}</p>
            <Link className="card-link" to="/training">{t('numbers.goTraining')}<ChevronRight size={16} aria-hidden="true" /></Link>
          </div>
        </>
      ) : (
        <ul className="stat-tiles">
          <li><strong><CountUp value={s.trainings} format={Math.round} /></strong><span>{t('numbers.trainings', { count: s.trainings })}</span></li>
          <li><strong><CountUp value={s.weeksWithBeBetter} format={Math.round} /></strong><span>{t('numbers.weeksWith', { count: s.weeksWithBeBetter })}</span></li>
          <li><strong><CountUp value={s.volumeKg} format={formatVolume} /></strong><span>{t('numbers.volume')}</span></li>
        </ul>
      )}
      <div className="favorites-block">
        <h3><Star size={16} aria-hidden="true" />{t('favorites.title')}</h3>
        {s.favorites.length === 0 ? (
          <p className="dash-muted"><Trans t={t} i18nKey="favorites.empty"
            components={{ link: <Link className="card-link" to="/catalog" /> }} /></p>
        ) : (
          <ul className="favorite-list">
            {s.favorites.map(f => (
              <li key={f.exerciseId}>
                <span className="favorite-thumb"><StillImage url={f.gifUrl} /></span>{f.name}
              </li>
            ))}
            <li className="favorite-more">
              <Link className="card-link" to="/catalog">{t('favorites.all')}<ChevronRight size={16} aria-hidden="true" /></Link>
            </li>
          </ul>
        )}
      </div>
    </section>
  );
}

function MyData({ state, edit }) {
  const { t } = useTranslation('profile');
  const title = <Title icon={ClipboardList} id="data-title"
    tip={state.data ? <InfoTip id="data">{t('data.note')}</InfoTip> : null}
    aside={state.data && <button type="button" className="btn-secondary card-button" onClick={edit}>{t('data.edit')}</button>}>
    {t('data.title')}</Title>;
  if (state.busy) return <section className="dash-card data-card" aria-busy="true">{title}<p className="dash-empty">{t('common:loading')}</p></section>;
  if (!state.data) {
    return (
      <section className="dash-card data-card">
        {title}
        {state.error === 'Profile not found.'
          ? <div className="profile-empty"><p>{t('data.none')}</p>
              <Link className="btn-primary link-button" to="/onboarding">{t('data.create')}</Link></div>
          : <p role="alert" className="dash-empty">{tMessage(state.error)}</p>}
      </section>
    );
  }
  const { personal, training } = state.data;
  const rows = [
    [t('common:fields.age'), personal.age], [t('common:fields.gender'), t(`common:gender.${personal.gender}`)],
    [t('common:fields.height'), `${personal.height} ${unitLabel('cm')}`],
    [t('common:fields.goal'), t(`common:goal.${training.goal}`)],
    [t('data.level'), t(`common:level.${training.fitnessLevel}`)],
    [t('common:fields.equipment'), t(`common:equipment.${training.equipment || 'gym'}`)],
    [t('common:fields.trainingDays'), training.trainingDays.map(d => t(`common:dayShort.${d}`)).join(' · ')],
  ];
  return (
    <section className="dash-card data-card" aria-labelledby="data-title">
      {title}
      <dl className="data-grid">
        {rows.map(([k, v]) => <div key={k}><dt>{k}</dt><dd>{v}</dd></div>)}
      </dl>
      {state.data.nextPlanFrom && <p className="dash-muted">{t('data.newPlanFrom', { date: longDate(state.data.nextPlanFrom) })}</p>}
    </section>
  );
}

export default function ProfilePage() {
  const { user, authorized, setAvatar } = useAuth();
  const { t } = useTranslation('profile');
  const [account, setAccount] = useLoad(() => loadAccount(authorized), [user.userId]);
  const [profile, setProfile] = useLoad(() => loadProfile(authorized), [user.userId]);
  const [summary] = useLoad(() => loadTrainingSummary(authorized), [user.userId]);
  const [weights, setWeights] = useLoad(() => loadWeights(authorized), [user.userId]);
  const [photos, setPhotos] = useLoad(() => loadPhotos(authorized), [user.userId]);
  const [progress] = useLoad(() => loadProgress(authorized, 12), [user.userId]);   // wie Startseite
  const [records] = useLoad(() => loadRecords(authorized), [user.userId]);
  const [foodHistory] = useLoad(() => loadNutritionHistory(authorized, 30), [user.userId]);
  const [foodToday] = useLoad(() => loadToday(authorized), [user.userId]);
  const [dialog, setDialog] = useState(null); // 'avatar' | 'edit'
  const [notice, setNotice] = useState('');
  const name = account.data?.name ?? user.name;

  async function saveAvatar(choice) {
    const data = await updateAvatar(authorized, choice);
    setAccount(data);
    setAvatar({ userId: user.userId, avatarPreset: data.avatarPreset, avatarImage: data.avatarImage });
  }

  async function saveData(body) {
    const data = await updateProfile(authorized, body);
    setProfile(data);
    setNotice(data.nextPlanFrom ? { key: 'data.savedFrom', date: data.nextPlanFrom } : { key: 'common:saved' });
  }

  return (
    <div className="dashboard profile-page">
      <header className="dash-card profile-head">
        <button type="button" className="avatar-button" onClick={() => setDialog('avatar')}
          aria-label={t('avatar.change')} disabled={!account.data}>
          <Avatar account={account.data} name={name} />
          <span className="avatar-edit" aria-hidden="true"><Pencil size={14} /></span>
        </button>
        <div className="profile-name">
          <h1 className={`dash-title${name.length > 20 ? ' dash-title--long' : ''}`}>{name}</h1>
          {account.data && <p className="dash-sub">{t('memberSince', { date: longDate(account.data.memberSince) })}</p>}
          {account.error && <p role="alert">{tMessage(account.error)}</p>}
        </div>
        <Link className="btn-secondary link-button profile-settings" to="/profile/settings">
          <Settings size={18} aria-hidden="true" />{t('settings:title')}
        </Link>
      </header>
      {notice && <p role="status" className="dash-status profile-notice">
        {t(notice.key, { date: notice.date && longDate(notice.date) })}</p>}

      <BodyWeightCard state={weights} profileWeight={profile.data?.personal.weight}
        setData={data => {
          setWeights(data);
          loadProfile(authorized).then(setProfile).catch(() => {});   // Profilgewicht folgt dem Eintrag von heute
        }} />
      <ProgressPhotosCard state={photos} setData={setPhotos} />
      <TopRecordsCard progress={progress} records={records} />
      <WeekGoalCard progress={progress} />
      <ConsistencyCard progress={progress} summary={summary} />
      <NutritionTrendCard history={foodHistory} today={foodToday} />
      <TrainingNumbers state={summary} />
      <MuscleBalanceCard progress={progress} />
      <MyData state={profile} edit={() => setDialog('edit')} />
      {account.data && <DesignCard design={account.data.design} setAccount={setAccount} />}

      {dialog === 'avatar' && (
        <AvatarDialog account={account.data} name={name} save={saveAvatar} close={() => setDialog(null)} />
      )}
      {dialog === 'edit' && profile.data && (
        <EditDataDialog initial={profileForm(profile.data)} nextPlanFrom={profile.data.nextPlanFrom}
          save={saveData} close={() => setDialog(null)} />
      )}
    </div>
  );
}
