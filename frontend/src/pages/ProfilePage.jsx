import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { BarChart3, ChevronRight, ClipboardList, Pencil, Settings, Star } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import { loadProfile, updateProfile } from '../api/profile.js';
import { loadAccount, loadTrainingSummary, updateAvatar } from '../api/account.js';
import { profileForm } from '../utils/profileForm.js';
import { formatVolume } from '../utils/units.js';
import Avatar, { AvatarDialog } from '../components/Avatar.jsx';
import EditDataDialog from '../components/EditDataDialog.jsx';
import StillImage from '../components/StillImage.jsx';
import { BodyWeightCard, DesignCard, ProgressPhotosCard } from '../components/BodyCards.jsx';
import { loadPhotos, loadWeights } from '../api/body.js';
// KI-Log Nr. 17

const LABELS = {
  gender: { male: 'Male', female: 'Female', diverse: 'Diverse' },
  goal: { muscle_gain: 'Muscle gain', fat_loss: 'Fat loss', health: 'Health' },
  fitnessLevel: { beginner: 'Beginner', advanced: 'Advanced' },
  equipment: { gym: 'Gym', home: 'Home (dumbbells)', bodyweight: 'Bodyweight only' },
};
const DAY_NAMES = { MON: 'Mon', TUE: 'Tue', WED: 'Wed', THU: 'Thu', FRI: 'Fri', SAT: 'Sat', SUN: 'Sun' };

const longDate = iso => new Date(`${iso}T12:00:00`).toLocaleDateString('en-GB',
  { day: 'numeric', month: 'short', year: 'numeric' });

function Title({ icon: Icon, id, children, aside }) {
  return (
    <div className="card-title">
      <Icon size={20} aria-hidden="true" />
      <h2 id={id}>{children}</h2>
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
      .catch(e => { if (active) setState({ data: null, error: e.message, busy: false }); });
    return () => { active = false; };
  }, deps);
  return [state, data => setState({ data, error: '', busy: false })];
}

function TrainingNumbers({ state, units }) {
  const s = state.data;
  const title = <Title icon={BarChart3} id="numbers-title" aside={<span className="card-aside">since you joined</span>}>
    Training in numbers</Title>;
  if (state.busy) return <section className="dash-card numbers-card" aria-busy="true">{title}<p className="dash-empty">Loading...</p></section>;
  if (!s) return <section className="dash-card numbers-card">{title}<p role="alert" className="dash-empty">{state.error}</p></section>;
  const weeks = `${s.weeksWithBeBetter} ${s.weeksWithBeBetter === 1 ? 'week' : 'weeks'}`;

  return (
    <section className="dash-card numbers-card" aria-labelledby="numbers-title">
      {title}
      {s.trainings === 0 ? (
        <>
          <ul className="stat-tiles">
            <li><strong>{s.weeksWithBeBetter}</strong><span>{s.weeksWithBeBetter === 1 ? 'Week' : 'Weeks'} with BeBetter</span></li>
          </ul>
          <div className="profile-empty">
            <p>Your numbers appear after your first training: trainings in total, longest streak and total volume.</p>
            <Link className="card-link" to="/training">Go to your training<ChevronRight size={16} aria-hidden="true" /></Link>
          </div>
        </>
      ) : (
        <ul className="stat-tiles">
          <li><strong>{s.trainings}</strong><span>Trainings in total</span></li>
          <li>
            <strong>{s.longestStreak} wk</strong><span>Longest streak</span>
            <Link className="card-link" to="/home">Current on Home<ChevronRight size={14} aria-hidden="true" /></Link>
          </li>
          <li><strong>{s.weeksWithBeBetter}</strong><span>{s.weeksWithBeBetter === 1 ? 'Week' : 'Weeks'} with BeBetter</span></li>
          <li><strong>{formatVolume(s.volumeKg, units)}</strong><span>Total volume lifted ≈</span></li>
        </ul>
      )}
      <div className="favorites-block">
        <h3><Star size={16} aria-hidden="true" />Favorite exercises</h3>
        {s.favorites.length === 0 ? (
          <p className="dash-muted">No favorites yet. Star exercises in the <Link className="card-link" to="/catalog">Catalog</Link>.</p>
        ) : (
          <ul className="favorite-list">
            {s.favorites.map(f => (
              <li key={f.exerciseId}>
                <span className="favorite-thumb"><StillImage url={f.gifUrl} /></span>{f.name}
              </li>
            ))}
            <li className="favorite-more">
              <Link className="card-link" to="/catalog">All in Catalog<ChevronRight size={16} aria-hidden="true" /></Link>
            </li>
          </ul>
        )}
      </div>
      {s.trainings > 0 && (
        <p className="chart-note">Volume = weight × reps × sets of exercises with extra weight (dumbbells counted per hand
          twice), an estimate. {weeks} since you joined.</p>
      )}
    </section>
  );
}

function MyData({ state, units, edit }) {
  const title = <Title icon={ClipboardList} id="data-title"
    aside={state.data && <button type="button" className="btn-secondary card-button" onClick={edit}>Edit data</button>}>
    My data</Title>;
  if (state.busy) return <section className="dash-card data-card" aria-busy="true">{title}<p className="dash-empty">Loading...</p></section>;
  if (!state.data) {
    return (
      <section className="dash-card data-card">
        {title}
        {state.error === 'Profile not found.'
          ? <div className="profile-empty"><p>You have no profile yet.</p>
              <Link className="btn-primary link-button" to="/onboarding">Create your profile</Link></div>
          : <p role="alert" className="dash-empty">{state.error}</p>}
      </section>
    );
  }
  const { personal, training } = state.data;
  const rows = [
    ['Age', personal.age], ['Gender', LABELS.gender[personal.gender]], ['Height', `${personal.height} cm`],
    ['Goal', LABELS.goal[training.goal]],
    ['Level', LABELS.fitnessLevel[training.fitnessLevel]],
    ['Equipment', LABELS.equipment[training.equipment || 'gym']],
    ['Training days', training.trainingDays.map(d => DAY_NAMES[d]).join(' · ')],
  ];
  return (
    <section className="dash-card data-card" aria-labelledby="data-title">
      {title}
      <dl className="data-grid">
        {rows.map(([k, v]) => <div key={k}><dt>{k}</dt><dd>{v}</dd></div>)}
      </dl>
      {state.data.nextPlanFrom && <p className="dash-muted">New plan from {state.data.nextPlanFrom}.</p>}
      <p className="chart-note">Weight is kept in Body weight. Changes update your calorie target right away and your
        training plan from next week.</p>
    </section>
  );
}

export default function ProfilePage() {
  const { user, authorized, setAvatar } = useAuth();
  const [account, setAccount] = useLoad(() => loadAccount(authorized), [user.userId]);
  const [profile, setProfile] = useLoad(() => loadProfile(authorized), [user.userId]);
  const [summary] = useLoad(() => loadTrainingSummary(authorized), [user.userId]);
  const [weights, setWeights] = useLoad(() => loadWeights(authorized), [user.userId]);
  const [photos, setPhotos] = useLoad(() => loadPhotos(authorized), [user.userId]);
  const [dialog, setDialog] = useState(null); // 'avatar' | 'edit'
  const [notice, setNotice] = useState('');
  const units = account.data?.units ?? 'kg';
  const name = account.data?.name ?? user.name;

  async function saveAvatar(choice) {
    const data = await updateAvatar(authorized, choice);
    setAccount(data);
    setAvatar({ userId: user.userId, avatarPreset: data.avatarPreset, avatarImage: data.avatarImage });
  }

  async function saveData(body) {
    const data = await updateProfile(authorized, body);
    setProfile(data);
    setNotice(data.nextPlanFrom ? `Saved. Your new plan starts on ${data.nextPlanFrom}.` : 'Saved.');
  }

  return (
    <div className="dashboard profile-page">
      <header className="dash-card profile-head">
        <button type="button" className="avatar-button" onClick={() => setDialog('avatar')}
          aria-label="Change avatar" disabled={!account.data}>
          <Avatar account={account.data} name={name} />
          <span className="avatar-edit" aria-hidden="true"><Pencil size={14} /></span>
        </button>
        <div className="profile-name">
          <h1 className={`dash-title${name.length > 20 ? ' dash-title--long' : ''}`}>{name}</h1>
          {account.data && <p className="dash-sub">Member since {longDate(account.data.memberSince)}</p>}
          {account.error && <p role="alert">{account.error}</p>}
        </div>
        <Link className="btn-secondary link-button profile-settings" to="/profile/settings">
          <Settings size={18} aria-hidden="true" />Settings
        </Link>
      </header>
      {notice && <p role="status" className="dash-status profile-notice">{notice}</p>}

      <BodyWeightCard state={weights} units={units} profileWeight={profile.data?.personal.weight}
        setData={data => {
          setWeights(data);
          loadProfile(authorized).then(setProfile).catch(() => {});   // Profilgewicht folgt dem Eintrag von heute
        }} />
      <ProgressPhotosCard state={photos} setData={setPhotos} />
      <TrainingNumbers state={summary} units={units} />
      <MyData state={profile} units={units} edit={() => setDialog('edit')} />
      {account.data && <DesignCard design={account.data.design} />}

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
