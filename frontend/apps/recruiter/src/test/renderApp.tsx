import { render } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { Providers } from '../app/Providers';
import { routes } from '../app/router';
import { createStore } from '../app/store';
import { sessionClosed } from '../api/session';

/** L'application complète, à partir d'une adresse, sans session ouverte. */
export function renderApp(path: string) {
  const store = createStore();
  store.dispatch(sessionClosed());
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  const view = render(
    <Providers store={store}>
      <RouterProvider router={router} />
    </Providers>,
  );
  return { ...view, store, router };
}
