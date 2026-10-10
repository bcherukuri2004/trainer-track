import { afterEach, describe, expect, it, vi } from 'vitest';
import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { App } from '../App';
import { renderApp } from '../test/render';

describe('startup with a saved sign-in', () => {
  afterEach(() => { vi.unstubAllGlobals(); localStorage.clear(); });

  it('keeps the token and offers a retry when the server is unreachable', async () => {
    localStorage.setItem('tt.token', 'saved');
    let up = false;
    vi.stubGlobal('fetch', vi.fn().mockImplementation(async (url: string) => {
      if (!up) throw new TypeError('Failed to fetch');
      if (url.includes('/auth/me')) {
        return new Response(JSON.stringify({ id: 1, fullName: 'Asha', email: 'a@x.io', role: 'ADMIN' }), { status: 200 });
      }
      return new Response(JSON.stringify({}), { status: 500 });
    }));
    renderApp(<App />, '/admin/trainers');
    expect(await screen.findByText('Can’t reach TrainerTrack')).toBeInTheDocument();
    expect(localStorage.getItem('tt.token')).toBe('saved');
    up = true;
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByRole('heading', { name: 'Trainers' })).toBeInTheDocument();
  });

  it('signs out when the saved token is rejected', async () => {
    localStorage.setItem('tt.token', 'revoked');
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(
      new Response(JSON.stringify({ code: 'UNAUTHORIZED', message: 'x' }), { status: 401 })));
    renderApp(<App />, '/admin');
    expect(await screen.findByRole('heading', { name: 'Sign in to TrainerTrack' })).toBeInTheDocument();
    expect(localStorage.getItem('tt.token')).toBeNull();
  });
});

describe('sign-in expiring mid-use', () => {
  afterEach(() => { vi.unstubAllGlobals(); localStorage.clear(); sessionStorage.clear(); });

  it('explains the expiry and returns the admin to the same page', async () => {
    localStorage.setItem('tt.token', 'old');
    let expired = false;
    vi.stubGlobal('fetch', vi.fn().mockImplementation(async (url: string) => {
      const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status });
      if (url.includes('/auth/login')) {
        expired = false;
        return json(200, { token: 'new', expiresAt: '2030-01-01T00:00:00Z', user: { id: 1, fullName: 'A', email: 'a@x.io', role: 'ADMIN' } });
      }
      if (expired) return json(401, { code: 'UNAUTHORIZED', message: 'x' });
      if (url.includes('/auth/me')) return json(200, { id: 1, fullName: 'A', email: 'a@x.io', role: 'ADMIN' });
      if (url.includes('/admin/trainers')) return json(200, { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
      return json(200, []);
    }));
    window.history.replaceState({}, '', '/admin/trainers');
    renderApp(<App />, '/admin/trainers');
    expect(await screen.findByRole('heading', { name: 'Trainers' })).toBeInTheDocument();
    expired = true;
    await userEvent.type(screen.getByLabelText('Search'), 'x'); // triggers a request that now gets 401
    expect(await screen.findByText(/Your sign-in expired/)).toBeInTheDocument();
    await userEvent.type(screen.getByLabelText('Email'), 'a@x.io');
    await userEvent.type(screen.getByLabelText('Password'), 'pw');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('heading', { name: 'Trainers' })).toBeInTheDocument();
  });

  it('a deliberate log-out shows no expiry message', async () => {
    sessionStorage.clear();
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({}), { status: 200 })));
    renderApp(<App />, '/login');
    expect(await screen.findByText('Trainers and administrators use the same sign-in.')).toBeInTheDocument();
    expect(screen.queryByText(/Your sign-in expired/)).not.toBeInTheDocument();
  });
});

describe('signing out in another tab', () => {
  afterEach(() => { vi.unstubAllGlobals(); localStorage.clear(); sessionStorage.clear(); });

  it('sends this tab to the sign-in page too', async () => {
    localStorage.setItem('tt.token', 'shared');
    vi.stubGlobal('fetch', vi.fn().mockImplementation(async (url: string) => {
      const json = (body: unknown) => new Response(JSON.stringify(body), { status: 200 });
      if (url.includes('/auth/me')) return json({ id: 1, fullName: 'A', email: 'a@x.io', role: 'ADMIN' });
      if (url.includes('/admin/trainers')) return json({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
      return json([]);
    }));
    renderApp(<App />, '/admin/trainers');
    expect(await screen.findByRole('heading', { name: 'Trainers' })).toBeInTheDocument();
    localStorage.removeItem('tt.token');
    window.dispatchEvent(new StorageEvent('storage', { key: 'tt.token', oldValue: 'shared', newValue: null }));
    expect(await screen.findByRole('heading', { name: 'Sign in to TrainerTrack' })).toBeInTheDocument();
  });
});
