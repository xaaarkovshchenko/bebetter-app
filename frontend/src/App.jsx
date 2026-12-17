import { BrowserRouter, Routes, Route, Navigate, Link, useLocation } from 'react-router-dom';
import { AuthProvider, useAuth } from './context/AuthContext.jsx';
import { PlanProvider } from './context/PlanContext.jsx';
import { RequireAuth, GuestOnly } from './components/RouteGuards.jsx';
import LoginPage from './pages/LoginPage.jsx';
import RegisterPage from './pages/RegisterPage.jsx';
import OnboardingPage from './pages/OnboardingPage.jsx';
import HomePage from './pages/HomePage.jsx';
import TrainingPage from './pages/TrainingPage.jsx';
import SessionPage from './pages/SessionPage.jsx';
import ExercisePage from './pages/ExercisePage.jsx';
import '@fontsource-variable/archivo/wdth.css';
import './style.css';
import './liquid-glass.css';
import './light-designs.css';
import './motion.css';
import ProfilePage from './pages/ProfilePage.jsx';
import SettingsPage from './pages/SettingsPage.jsx';
import PhotoAlbumPage from './pages/PhotoAlbumPage.jsx';
import RecordsPage from './pages/RecordsPage.jsx';
import CatalogPage from './pages/CatalogPage.jsx';
import NutritionPage from './pages/NutritionPage.jsx';
import LegalPage from './pages/LegalPage.jsx';
import ConsentGate from './components/ConsentGate.jsx';
import { CalendarDays, Target, TrendingUp } from 'lucide-react';
import AppNav, { Brand } from './components/AppNav.jsx';
import heroImage from './assets/auth-hero.webp';
import { useTranslation } from 'react-i18next';
import LanguageSwitch from './components/LanguageSwitch.jsx';
// KI-Log Nr. 9, 10, 11, 13, 17
// Quellenhinweis der Übungs-GIFs (ExerciseDB V1 verlangt Attribution, bleibt sichtbar)
// und Links zu Impressum, Datenschutz und Nutzungsbedingungen (auf jeder Seite, auch vor dem Login)
function Attribution() {
  const { t } = useTranslation();
  return (
    <footer className="app-footer">
      <p>
        {t('footer.animations')}{' '}
        <a href="https://oss.exercisedb.dev/docs" target="_blank" rel="noreferrer">
          ExerciseDB / AscendAPI
        </a>
      </p>
      <nav className="legal-links" aria-label={t('legal:links.label')}>
        <Link to="/impressum">{t('legal:links.imprint')}</Link>
        <Link to="/datenschutz">{t('legal:links.privacy')}</Link>
        <Link to="/nutzungsbedingungen">{t('legal:links.terms')}</Link>
      </nav>
    </footer>
  );
}

// Angemeldet: App-Layout mit Navigation.
// Gäste (Login, Registrierung): Bildbereich und Formular, ohne App-Tabs.
// Ohne aktuelle Zustimmung zeigt die App nur die Abfrage; Rechtsseiten und Einstellungen bleiben offen
const CONSENT_FREE = ['/impressum', '/datenschutz', '/nutzungsbedingungen', '/profile/settings'];

function Shell({ children }) {
  const { isAuthenticated, user } = useAuth();
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const gated = isAuthenticated && user?.consentRequired === true && !CONSENT_FREE.includes(pathname);

  if (!isAuthenticated) {
    return (
      <div className="auth-shell">
        <section className="auth-hero">
          <img className="auth-hero-image" src={heroImage} alt="" />
          <Brand to="/login" />
          <div className="auth-hero-content">
            <h1 className="auth-headline">
              {t('hero.title')} <span>{t('hero.highlight')}</span>
            </h1>

            <ul className="auth-benefits">
              <li><CalendarDays size={24} aria-hidden="true" /> {t('hero.plan')}</li>
              <li><TrendingUp size={24} aria-hidden="true" /> {t('hero.progress')}</li>
              <li><Target size={24} aria-hidden="true" /> {t('hero.goals')}</li>
            </ul>
          </div>
        </section>
        <div className="auth-panel">
          <LanguageSwitch />
          <main className="auth-main">{children}</main>
          <Attribution />
        </div>
      </div>
    );
  }

  return (
    <div className="app-shell">
      <div className="app-backdrop" aria-hidden="true"><img src={heroImage} alt="" /></div>
      <AppNav />
      <div className="app-content">
        <main className="app-main">{gated ? <ConsentGate /> : children}</main>
        <Attribution />
      </div>
    </div>
  );
}

// key: beim Kontowechsel wird der Formularzustand neu aufgebaut
function OnboardingRoute() {
  const { user } = useAuth();
  return <OnboardingPage key={user.userId} />;
}

// key: beim Kontowechsel baut sich das Formular neu auf
function ProfileRoute() {
  const { user } = useAuth();
  return <ProfilePage key={user.userId} />;
}

// key: beim Kontowechsel bleibt kein alter Plan im Zustand
function WithPlans({ children }) {
  const { user } = useAuth();
  return <PlanProvider key={user?.userId ?? 'guest'}>{children}</PlanProvider>;
}

function NotFound() {
  const { t } = useTranslation();
  return <p>{t('notFound')}</p>;
}

export default function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <WithPlans>
          <Shell>
            <Routes>
              <Route path="/" element={<Navigate to="/login" replace />} />
              <Route path="/login" element={<GuestOnly><LoginPage /></GuestOnly>} />
              <Route path="/register" element={<GuestOnly><RegisterPage /></GuestOnly>} />
              <Route path="/onboarding" element={<RequireAuth><OnboardingRoute /></RequireAuth>} />
              <Route path="/profile" element={<RequireAuth><ProfileRoute /></RequireAuth>} />
              <Route path="/profile/settings" element={<RequireAuth><SettingsPage /></RequireAuth>} />
              <Route path="/profile/photos" element={<RequireAuth><PhotoAlbumPage /></RequireAuth>} />
              <Route path="/home" element={<RequireAuth><HomePage /></RequireAuth>} />
              <Route path="/training" element={<RequireAuth><TrainingPage /></RequireAuth>} />
              <Route path="/records" element={<RequireAuth><RecordsPage /></RequireAuth>} />
              <Route path="/catalog" element={<RequireAuth><CatalogPage /></RequireAuth>} />
              <Route path="/nutrition" element={<RequireAuth><NutritionPage /></RequireAuth>} />
              <Route path="/session/:id" element={<RequireAuth><SessionPage /></RequireAuth>} />
              <Route path="/session/:id/exercise/:exerciseId" element={<RequireAuth><ExercisePage /></RequireAuth>} />
              {/* Rechtsseiten: angemeldet und ohne Anmeldung erreichbar */}
              <Route path="/impressum" element={<LegalPage kind="imprint" />} />
              <Route path="/datenschutz" element={<LegalPage kind="privacy" />} />
              <Route path="/nutzungsbedingungen" element={<LegalPage kind="terms" />} />
              <Route path="*" element={<NotFound />} />
            </Routes>
          </Shell>
        </WithPlans>
      </AuthProvider>
    </BrowserRouter>
  );
}