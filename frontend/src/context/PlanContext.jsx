import { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import i18n from '../i18n/index.js';
import { useAuth } from './AuthContext.jsx';
import { loadPlan, createPlan } from '../api/plan.js';
// KI-Log Nr. 13, 16
const Context = createContext(null);

export function PlanProvider({ children }) {
  const { authorized } = useAuth();
  // Ref hält refresh stabil, auch wenn authorized bei jedem Rendern neu entsteht
  const authorizedRef = useRef(authorized);
  authorizedRef.current = authorized;

  const [plan, setPlan] = useState(null);
  const planRef = useRef(null);
  planRef.current = plan;
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const running = useRef(null);

  // afterSave = true: auf laufende Anfrage warten und danach sicher NEU laden
  const refresh = useCallback(async (afterSave = false) => {
    while (running.current) {
      if (!afterSave) return running.current;
      try { await running.current; } catch { /* danach folgt ein neuer Ladeversuch */ }
    }
    const work = async () => {
      setBusy(true);
      setError('');
      try {
        const call = authorizedRef.current;
        let data;
        try {
          data = await loadPlan(call);
        } catch (e) {
          if (e.message !== 'No plan found.') throw e;
          await createPlan(call);
          data = await loadPlan(call);
        }
        setPlan(data);
        return data;
      } catch (e) {
        setError(e.message);
        throw e; // Aufrufer (z. B. MarkForm) erfährt vom Fehler
      } finally {
        setBusy(false);
      }
    };
    running.current = work();
    try { return await running.current; } finally { running.current = null; }
  }, []);

  // Sprache gewechselt: Übungsnamen des geladenen Plans neu holen
  useEffect(() => {
    const reload = () => { if (planRef.current) refresh(true).catch(() => {}); };
    i18n.on('languageChanged', reload);
    return () => i18n.off('languageChanged', reload);
  }, [refresh]);

  return (
    <Context.Provider value={{ plan, busy, error, refresh }}>
      {children}
    </Context.Provider>
  );
}

export function usePlan() {
  return useContext(Context);
}