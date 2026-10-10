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
