import { useEffect, useState } from 'react';
import { RouterProvider } from 'react-router';
import { useRestoreSessionMutation } from '../api/api';
import { FullPageLoading } from '../ui/FullPageLoading';
import { Providers } from './Providers';
import { createRouter } from './router';
import { createStore, useAppSelector } from './store';

/** Au démarrage, on tente de rouvrir la session précédente avant d'afficher quoi que ce soit. */
function Routes() {
  const status = useAppSelector((s) => s.auth.status);
  const [restoreSession] = useRestoreSessionMutation();
  const [router] = useState(createRouter);

  useEffect(() => {
    void restoreSession();
  }, [restoreSession]);

  if (status === 'unknown') {
    return <FullPageLoading />;
  }
  return <RouterProvider router={router} />;
}

export function App() {
  const [store] = useState(createStore);
  return (
    <Providers store={store}>
      <Routes />
    </Providers>
  );
}
