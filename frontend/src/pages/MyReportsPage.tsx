import { useSyncExternalStore } from 'react';
import { ClipboardList, ScanSearch } from 'lucide-react';
import { NavLink, Outlet } from 'react-router-dom';
import { ReportMessage, ReportPage } from '../components/ReportPage/ReportPage';
import { getAuthSnapshot, login, retryProfile, subscribeAuth } from '../services/auth';
import './MyReportsPage.css';

export function MyReportsPage() {
  const session = useSyncExternalStore(subscribeAuth, getAuthSnapshot);
  if (session.signedIn) {
    return (
      <>
        <nav className="account-tabs" aria-label="Sekcje konta">
          <NavLink to="/moje-ogloszenia" end><ClipboardList size={17} aria-hidden="true" /> Moje ogłoszenia</NavLink>
          <NavLink to="/moje-ogloszenia/dopasowania"><ScanSearch size={17} aria-hidden="true" /> Dopasowania</NavLink>
        </nav>
        <Outlet />
      </>
    );
  }

  return (
    <ReportPage>
      <ReportMessage title="Moje ogłoszenia">
        {session.status === 'loading' ? (
          <p className="report-page__muted" role="status">Sprawdzanie sesji…</p>
        ) : (
          <>
            <p className="report-page__muted">Zaloguj się, aby zobaczyć swoje ogłoszenia.</p>
            {session.error && <p className="report-page__muted" role="alert">{session.error}</p>}
            <button className="report-action report-action--primary" type="button"
              onClick={() => void (session.status === 'error' ? retryProfile() : login())}>
              {session.status === 'error' ? 'Spróbuj ponownie' : 'Zaloguj się'}
            </button>
          </>
        )}
      </ReportMessage>
    </ReportPage>
  );
}
