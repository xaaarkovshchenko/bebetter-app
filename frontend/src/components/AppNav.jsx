import { Link, useLocation, useNavigate } from 'react-router-dom';
import { Apple, BookOpen, Dumbbell, House, LogOut, Trophy, User } from 'lucide-react';
import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { changeLanguage, takeLanguageChosenBeforeLogin } from '../i18n/index.js';
import { useAuth } from '../context/AuthContext.jsx';
import { loadAccount, updateSettings } from '../api/account.js';
import { applyDesign } from '../utils/themes.js';
import Avatar from './Avatar.jsx';

// Hauptbereiche der App
const ITEMS = [
  { to: '/home', label: 'nav.home', icon: House },
  { to: '/nutrition', label: 'nav.nutrition', icon: Apple },
  { to: '/training', label: 'nav.training', icon: Dumbbell, alsoActive: '/session/' },
  // Auf dem Handy nur fünf Punkte in der Leiste; die Rekorde stehen dort oben in der Kopfleiste
  { to: '/catalog', label: 'nav.catalog', icon: BookOpen },
  { to: '/records', label: 'nav.bests', icon: Trophy, desktopOnly: true },
  { to: '/profile', label: 'nav.profile', icon: User },
];

function isActive(item, path) {
  return path === item.to
    || path.startsWith(`${item.to}/`)
    || Boolean(item.alsoActive && path.startsWith(item.alsoActive));
}

// Logo
export function Brand({ to, compact = false }) {
  return (
    <Link to={to} className="brand">
      <Dumbbell className="brand-mark icon-dumbbell" size={compact ? 26 : 32}
        strokeWidth={2.5} aria-hidden="true" />
      <span className="brand-text">
        <span className="brand-name">BeBetter</span>
      </span>
    </Link>
  );
}

function NavLinks({ path }) {
  const { t } = useTranslation();
  return ITEMS.map(item => {
    const Icon = item.icon;
    const active = isActive(item, path);
    return (
      <Link key={item.to} to={item.to} aria-current={active ? 'page' : undefined}
        className={item.desktopOnly ? 'nav-desktop-only' : undefined}>
        <Icon size={20} aria-hidden="true"
          className={Icon === Dumbbell ? 'icon-dumbbell' : undefined} />
        <span>{t(item.label)}</span>
      </Link>
    );
  });
}

// Desktop
export default function AppNav() {
  const { user, logout, authorized, avatar, setAvatar } = useAuth();
  const { t } = useTranslation();

  // Eigener Avatar (Bild oder gezeichneter Avatar) einmal je Anmeldung laden
  useEffect(() => {
    if (!user) return undefined;
    let active = true;
    loadAccount(authorized)
      .then(a => {
        if (!active) return;
        setAvatar({ userId: user.userId, avatarPreset: a.avatarPreset, avatarImage: a.avatarImage });
        if (a.design) applyDesign(a.design);          // gewähltes Design gilt auf jedem Gerät
        // Vor dem Login gewählte Sprache ist die neueste Wahl: ins Konto übernehmen (gilt dann auch im Telegram-Bot).
        // Sonst gilt die im Konto gespeicherte Sprache auf jedem Gerät; ohne Wahl bleibt es bei Gerät/Telegram.
        const chosen = takeLanguageChosenBeforeLogin();
        if (chosen && chosen !== a.language) updateSettings(authorized, { language: chosen }).catch(() => {});
        else if (a.language) changeLanguage(a.language);
      })
      .catch(() => {});
    return () => { active = false; };
  }, [user?.userId]);
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const initial = (user?.name || '').trim().charAt(0).toUpperCase() || '?';

  async function signOut() {
    try { await logout(); } finally { navigate('/login'); }
  }

  const logoutButton = (
    <button type="button" className="icon-button" onClick={signOut}
      aria-label={t('nav.logout')} title={t('nav.logout')}>
      <LogOut size={20} aria-hidden="true" />
    </button>
  );

  return (
    <>
      <aside className="sidebar">
        <Brand to="/home" />
        <nav className="side-nav" aria-label={t('nav.main')}>
          <NavLinks path={pathname} />
        </nav>
        <div className="sidebar-user">
          {avatar?.userId === user?.userId && (avatar.avatarPreset || avatar.avatarImage)
            ? <Link to="/profile" className="sidebar-avatar" aria-label={t('nav.profile')}><Avatar account={avatar} name={user?.name} size={40} /></Link>
            : <span className="avatar" aria-hidden="true">{initial}</span>}
          <span className="sidebar-user-name">{user?.name}</span>
          {logoutButton}
        </div>
      </aside>

      <header className="mobile-bar">
        <Brand to="/home" compact />
        <div className="mobile-bar-actions">
          <Link to="/records" className="icon-button" aria-label={t('nav.bests')} title={t('nav.bests')}
            aria-current={pathname.startsWith('/records') ? 'page' : undefined}>
            <Trophy size={20} aria-hidden="true" />
          </Link>
          {logoutButton}
        </div>
      </header>

      <nav className="tab-bar" aria-label={t('nav.main')}>
        <NavLinks path={pathname} />
      </nav>
    </>
  );
}