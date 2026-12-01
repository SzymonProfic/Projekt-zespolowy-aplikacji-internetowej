import { useEffect, useState } from 'react';
import { ArrowUpRight, CalendarDays, MapPin, RefreshCw } from 'lucide-react';
import { Link, Navigate, useParams, useSearchParams } from 'react-router-dom';
import { useReportDetails } from '../hooks/useReportDetails';
import { ApiError } from '../services/apiClient';
import { login } from '../services/auth';
import { defaultReportFilters, getMyReports, getReportMatches, reportMatchScoreThreshold } from '../services/reports';
import type { PageResponse, ReportDetails, ReportMatch } from '../types/report';
import './ReportMatchesPage.css';

const dateFormatter = new Intl.DateTimeFormat('pl-PL', { dateStyle: 'medium', timeZone: 'UTC' });
const scoreFormatter = new Intl.NumberFormat('pl-PL', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const displayedScoreThreshold = scoreFormatter.format(reportMatchScoreThreshold);
const percentFormatter = new Intl.NumberFormat('pl-PL', { style: 'percent' });
const metersFormatter = new Intl.NumberFormat('pl-PL', { style: 'unit', unit: 'meter' });
const kilometersFormatter = new Intl.NumberFormat('pl-PL', { style: 'unit', unit: 'kilometer', maximumFractionDigits: 2 });

type MatchResult =
  | { status: 'ready'; data: PageResponse<ReportMatch> }
  | { status: 'error'; code?: number };

function pageSearchParams(report: string, page: number): Record<string, string> {
  return page === 0 ? { report } : { report, page: String(page + 1) };
}

function daysAfterLossLabel(days: number) {
  if (days === 0) return 'Znaleziono tego samego dnia';
  const gap = Math.abs(days);
  return `Znaleziono ${gap} ${gap === 1 ? 'dzień' : 'dni'} ${days > 0 ? 'po zgubieniu' : 'przed podaną datą zgubienia'}`;
}

function MatchReportSummary({ report, match }: {
  report: ReportMatch['report'];
  match?: Pick<ReportMatch, 'status' | 'finalScore'>;
}) {
  return (
    <>
      <div className="report-match__heading">
        <div>
          <p className="report-match__type">{report.type === 'lost' ? 'Zgubiono' : 'Znaleziono'} · {report.category}</p>
          <h2>
            <Link to={`/ogloszenia/${report.id}`}>{report.title} <ArrowUpRight size={16} aria-hidden="true" /></Link>
          </h2>
          {match?.status === 'CONFIRMED' && <p className="report-match__type">Potwierdzone dopasowanie</p>}
        </div>
        {match && (
          <div className="report-match__score">
            <span>Ocena dopasowania</span>
            <strong>{scoreFormatter.format(match.finalScore)} / 1</strong>
          </div>
        )}
      </div>

      <ul className="report-match__facts" aria-label="Dane zgłoszenia">
        <li><MapPin size={15} aria-hidden="true" /> {report.location}</li>
        <li><CalendarDays size={15} aria-hidden="true" /> <time dateTime={report.date}>{dateFormatter.format(new Date(report.date))}</time></li>
        <li>{report.color ? `Kolor ${report.color}` : 'Nie podano koloru'}</li>
      </ul>
    </>
  );
}

function MatchItem({ match }: { match: ReportMatch }) {
  const { report, scores, approximateDistanceMeters, daysAfterLoss } = match;
  const distance = approximateDistanceMeters === null ? null : approximateDistanceMeters < 1000
    ? metersFormatter.format(approximateDistanceMeters) : kilometersFormatter.format(approximateDistanceMeters / 1000);
  const scoreFactors = [
    { label: 'Podobieństwo treści', value: scores.semantic },
    { label: 'Bliskość miejsca', value: scores.location },
    { label: 'Zgodność dat', value: scores.date },
    { label: 'Kategoria', value: scores.category },
  ];

  return (
    <li className="report-match">
      <MatchReportSummary report={report} match={match} />
      {(distance !== null || daysAfterLoss !== null) && (
        <p className="report-match__comparison">
          {distance !== null && <span>Około {distance} od miejsca z Twojego zgłoszenia</span>}
          {daysAfterLoss !== null && <span>{daysAfterLossLabel(daysAfterLoss)}</span>}
        </p>
      )}

      <details className="report-match__breakdown">
        <summary>Skąd ta ocena?</summary>
        <dl>
          {scoreFactors.map(({ label, value }) => (
            <div key={label}>
              <dt>{label}</dt>
              <dd>{value === null ? 'Pominięto' : `${scoreFormatter.format(value)} / 1`}</dd>
            </div>
          ))}
          <div>
            <dt>Waga uwzględnionych danych</dt>
            <dd>{percentFormatter.format(scores.evidenceCoverage)}</dd>
          </div>
        </dl>
      </details>
    </li>
  );
}

function MatchResults({ reportId }: { reportId: string }) {
  const [searchParams, setSearchParams] = useSearchParams();
  const requestedPage = Number(searchParams.get('page') ?? '1');
  const page = Number.isInteger(requestedPage) && requestedPage >= 1 && requestedPage <= 2_147_483_647 ? requestedPage - 1 : 0;
  const [attempt, setAttempt] = useState(0);
  const [result, setResult] = useState<{ page: number; attempt: number; value: MatchResult }>();
  const current = result?.page === page && result.attempt === attempt ? result.value : undefined;
  const data = current?.status === 'ready' ? current.data : undefined;

  useEffect(() => {
    const controller = new AbortController();

    async function load() {
      try {
        const data = await getReportMatches(reportId, page, controller.signal);
        if (controller.signal.aborted) return;
        if (page > 0 && page >= data.totalPages) {
          setSearchParams(pageSearchParams(reportId, Math.max(0, data.totalPages - 1)), { replace: true });
          return;
        }
        setResult({ page, attempt, value: { status: 'ready', data } });
      } catch (error) {
        if (controller.signal.aborted) return;
        setResult({ page, attempt, value: { status: 'error', code: error instanceof ApiError ? error.status : undefined } });
      }
    }

    void load();
    return () => controller.abort();
  }, [reportId, page, attempt, setSearchParams]);

  return (
    <>
      <div className="report-matches__toolbar">
        {data && data.content.length > 0 && (
          <p className="report-page__muted">Pokazujemy sugestie z oceną powyżej {displayedScoreThreshold}.</p>
        )}
        <button className="report-action" type="button" disabled={!current} onClick={() => setAttempt((value) => value + 1)}>
          <RefreshCw size={15} aria-hidden="true" /> Odśwież
        </button>
      </div>
      <div aria-live="polite">
        {!current && <p className="report-page__muted">Ładowanie dopasowań…</p>}
        {current?.status === 'error' && (
          <div className="report-notice report-notice--error" role="alert">
            <span>{current.code === 401 ? 'Sesja wygasła. Zaloguj się ponownie.'
              : current.code === 403 ? 'Dopasowania może zobaczyć autor zgłoszenia.'
              : current.code === 404 ? 'To zgłoszenie mogło zostać usunięte.'
              : 'Nie udało się pobrać dopasowań. Odśwież, aby spróbować ponownie.'}</span>
            {current.code === 401 && <button className="report-action" type="button" onClick={() => void login()}>Zaloguj się</button>}
          </div>
        )}
        {data?.content.length === 0 && (
          <p className="report-notice">
            Na razie nie ma sugestii z oceną powyżej {displayedScoreThreshold}. Analiza może jeszcze trwać. Odśwież widok za chwilę.
          </p>
        )}
        {data && data.content.length > 0 && (
          <ul className="report-matches__list" aria-label="Sugestie dopasowań">
            {data.content.map((match) => <MatchItem key={match.id} match={match} />)}
          </ul>
        )}
      </div>
      {data && data.totalPages > 1 && (
        <nav className="pagination" aria-label="Stronicowanie dopasowań">
          <button type="button" disabled={page === 0} onClick={() => setSearchParams(pageSearchParams(reportId, page - 1))}>Poprzednia</button>
          <span>Strona {page + 1} z {data.totalPages}</span>
          <button type="button" disabled={page + 1 >= data.totalPages} onClick={() => setSearchParams(pageSearchParams(reportId, page + 1))}>Następna</button>
        </nav>
      )}
    </>
  );
}

function ReportMatchPicker({ selectedId, selectedReport, onSelect }: {
  selectedId: string;
  selectedReport?: ReportDetails;
  onSelect: (id: string) => void;
}) {
  const [reports, setReports] = useState<ReportDetails[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [status, setStatus] = useState<'loading' | 'ready' | 'error' | 'unauthorized'>('loading');
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    void getMyReports(defaultReportFilters, page, controller.signal).then((result) => {
      if (controller.signal.aborted) return;
      setReports((current) => {
        if (page === 0) return result.content;
        const byId = new Map(current.map((report) => [report.id, report]));
        for (const report of result.content) byId.set(report.id, report);
        return [...byId.values()];
      });
      setTotalPages(result.totalPages);
      setStatus('ready');
    }).catch((error: unknown) => {
      if (!controller.signal.aborted) {
        setStatus(error instanceof ApiError && error.status === 401 ? 'unauthorized' : 'error');
      }
    });
    return () => controller.abort();
  }, [page, attempt]);

  const options = selectedReport && !reports.some((report) => report.id === selectedReport.id)
    ? [selectedReport, ...reports] : reports;
  const value = options.some((report) => report.id === selectedId) ? selectedId : '';

  return (
    <div className="report-match-picker">
      {options.length > 0 && (
        <label className="filter-field">
          <span>Twoje aktywne zgłoszenie</span>
          <select value={value} onChange={(event) => onSelect(event.target.value)}>
            <option value="">Wybierz zgłoszenie</option>
            {options.map((report) => (
              <option key={report.id} value={report.id}>
                {report.type === 'lost' ? 'Zgubiono' : 'Znaleziono'} · {report.title} · {dateFormatter.format(new Date(report.date))}
              </option>
            ))}
          </select>
        </label>
      )}
      {status === 'loading' && <p className="report-page__muted" role="status">Ładowanie Twoich zgłoszeń…</p>}
      {status === 'ready' && options.length === 0 && (
        <div className="report-notice">
          <span>Nie masz aktywnych zgłoszeń.</span>
          <Link className="report-action" to="/ogloszenia/nowe">Dodaj zgłoszenie</Link>
        </div>
      )}
      {status === 'ready' && page + 1 < totalPages && (
        <button className="report-action" type="button" onClick={() => {
          setStatus('loading');
          setPage((current) => current + 1);
        }}>Wczytaj więcej zgłoszeń</button>
      )}
      {(status === 'error' || status === 'unauthorized') && (
        <div className="report-notice report-notice--error" role="alert">
          <span>{status === 'unauthorized' ? 'Sesja wygasła. Zaloguj się ponownie.' : 'Nie udało się pobrać Twoich zgłoszeń.'}</span>
          <button className="report-action" type="button" onClick={() => {
            if (status === 'unauthorized') void login();
            else {
              setStatus('loading');
              setAttempt((current) => current + 1);
            }
          }}>{status === 'unauthorized' ? 'Zaloguj się' : 'Spróbuj ponownie'}</button>
        </div>
      )}
    </div>
  );
}

export function ReportMatchesPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const id = (searchParams.get('report') ?? '').toLowerCase();
  const { state, retry } = useReportDetails(id);
  const report = state.status === 'found' ? state.report : undefined;
  const activeReport = report?.owner && report.status === 'ACTIVE' ? report : undefined;

  return (
    <section className="report-page report-matches-page" aria-labelledby="report-matches-heading">
      <div className="report-panel">
        <h1 id="report-matches-heading">Dopasowania</h1>
        <ReportMatchPicker selectedId={id} selectedReport={activeReport} onSelect={(nextId) => {
          setSearchParams(nextId ? pageSearchParams(nextId, 0) : new URLSearchParams());
        }} />
        {id && state.status === 'loading' && <p className="report-page__muted" role="status">Ładowanie zgłoszenia…</p>}
        {id && state.status === 'not-found' && <p className="report-notice">Nie znaleziono zgłoszenia.</p>}
        {id && state.status === 'error' && (
          <div className="report-notice report-notice--error" role="alert">
            <span>Nie udało się pobrać wybranego zgłoszenia.</span>
            <button className="report-action" type="button" onClick={retry}>Spróbuj ponownie</button>
          </div>
        )}
        {report && !report.owner && <p className="report-notice">Dopasowania może zobaczyć autor zgłoszenia.</p>}
        {report?.owner && report.status === 'RESOLVED' && (
          <p className="report-notice">To zgłoszenie jest zakończone. Sugestie są dostępne dla aktywnych ogłoszeń.</p>
        )}
        {activeReport && (
          <>
            <article className="report-match report-match--own" aria-label="Twoje zgłoszenie">
              <p className="report-match__own-label">Twoje zgłoszenie</p>
              <MatchReportSummary report={activeReport} />
            </article>
            <MatchResults key={id} reportId={id} />
          </>
        )}
      </div>
    </section>
  );
}

export function ReportMatchesRedirect() {
  const { id = '' } = useParams();
  const [searchParams] = useSearchParams();
  const params = new URLSearchParams(searchParams);
  params.set('report', id);
  return <Navigate to={{ pathname: '/moje-ogloszenia/dopasowania', search: params.toString() }} replace />;
}
