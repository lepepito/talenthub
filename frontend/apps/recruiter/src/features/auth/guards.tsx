import { Navigate, Outlet, useLocation } from 'react-router';
import { useAppSelector } from '../../app/store';
import { AppShell } from '../shell/AppShell';

export function RequireAuth() {
  const status = useAppSelector((s) => s.auth.status);
  const role = useAppSelector((s) => s.auth.user?.role);
  const location = useLocation();
  if (status !== 'authenticated') {
    return <Navigate to="/connexion" replace state={{ from: location.pathname }} />;
  }
  // La console est réservée à l'éditeur, qui n'a pas d'espace d'entreprise à lui.
  const console = /^\/plateforme(\/|$)/.test(location.pathname);
  if (role === 'SERVICE_ADMIN' && !console) return <Navigate to="/plateforme/entreprises" replace />;
  if (role !== 'SERVICE_ADMIN' && console) return <Navigate to="/" replace />;
  return <AppShell />;
}

/** Connexion et inscription ; une fois connecté, on retourne là où l'on voulait aller. */
export function PublicOnly() {
  const status = useAppSelector((s) => s.auth.status);
  const location = useLocation();
  if (status === 'authenticated') {
    const from = (location.state as { from?: string } | null)?.from ?? '/';
    return <Navigate to={from} replace />;
  }
  return <Outlet />;
}
