import { Navigate, Outlet, useLocation, useSearchParams } from 'react-router-dom';
import { FullPageLoading, ServerUnavailable } from '@/components/common/FullPageStatus';
import { ForbiddenPage } from '@/pages/ForbiddenPage';
import { useAuth } from './auth-context';
import { safeNext } from './redirect';

/** Everything behind it needs a signed-in user. */
export function RequireAuth() {
  const { status, endReason, retry, signOut } = useAuth();
  const location = useLocation();

  if (status === 'loading') {
    return <FullPageLoading />;
  }
  if (status === 'unavailable') {
    return <ServerUnavailable onRetry={retry} onSignOut={() => void signOut()} />;
  }
  if (status === 'unauthenticated') {
    // somebody who just signed out does not need to be brought back to this page later
    if (endReason === 'signedOut') {
      return <Navigate to="/login" replace />;
    }
    const target = `${location.pathname}${location.search}${location.hash}`;
    const next = target === '/' ? '' : `?next=${encodeURIComponent(target)}`;
    return <Navigate to={`/login${next}`} replace />;
  }
  return <Outlet />;
}

/** Only for administrators; anybody else gets an explanation instead of the page. */
export function RequireAdmin() {
  const { isAdmin } = useAuth();
  return isAdmin ? <Outlet /> : <ForbiddenPage />;
}

/** The sign-in and registration pages: somebody who is already signed in has no business there. */
export function GuestOnly() {
  const { status } = useAuth();
  const [params] = useSearchParams();

  if (status === 'loading') {
    return <FullPageLoading />;
  }
  if (status === 'authenticated') {
    return <Navigate to={safeNext(params.get('next'))} replace />;
  }
  return <Outlet />;
}