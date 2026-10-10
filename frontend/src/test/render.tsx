import type { ReactElement } from 'react';
import { render } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider } from '../auth/AuthContext';
import { ToastHost } from '../components/ui';

export function renderApp(ui: ReactElement, route = '/') {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={[route]}>
        <AuthProvider>{ui}<ToastHost /></AuthProvider>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

type Handler = (url: string, init: RequestInit) => [number, unknown];
/** Routes fetch calls to a handler returning [status, body]. */
export function mockFetch(handler: Handler) {
  return async (input: RequestInfo | URL, init: RequestInit = {}) => {
    const [status, body] = handler(String(input), init);
    return new Response(status === 204 ? null : JSON.stringify(body), { status });
  };
}
