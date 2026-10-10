import { afterEach, describe, expect, it, vi } from 'vitest';
import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { LoginPage } from './LoginPage';
import { mockFetch, renderApp } from '../test/render';

describe('LoginPage', () => {
  afterEach(() => { vi.unstubAllGlobals(); localStorage.clear(); });

  it('keeps sign-in disabled until both fields are filled', async () => {
    renderApp(<LoginPage />, '/login');
    const button = screen.getByRole('button', { name: 'Sign in' });
    expect(button).toBeDisabled();
    await userEvent.type(screen.getByLabelText('Email'), 'a@b.c');
    expect(button).toBeDisabled();
    await userEvent.type(screen.getByLabelText('Password'), 'x');
    expect(button).toBeEnabled();
  });

  it('shows the server message on bad credentials and stores no token', async () => {
    vi.stubGlobal('fetch', mockFetch(() => [401, { code: 'INVALID_CREDENTIALS', message: 'Invalid email or password' }]));
    renderApp(<LoginPage />, '/login');
    await userEvent.type(screen.getByLabelText('Email'), 'a@b.c');
    await userEvent.type(screen.getByLabelText('Password'), 'wrong');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid email or password');
    expect(localStorage.getItem('tt.token')).toBeNull();
  });

  it('stores the token on success and trims the email', async () => {
    let sent: unknown;
    vi.stubGlobal('fetch', mockFetch((_url, init) => {
      sent = JSON.parse(String(init.body));
      return [200, { token: 'tok', expiresAt: '2030-01-01T00:00:00Z', user: { id: 1, fullName: 'T', email: 'a@b.c', role: 'TRAINER' } }];
    }));
    renderApp(<LoginPage />, '/login');
    await userEvent.type(screen.getByLabelText('Email'), '  a@b.c  ');
    await userEvent.type(screen.getByLabelText('Password'), 'pw');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    await vi.waitFor(() => expect(localStorage.getItem('tt.token')).toBe('tok'));
    expect(sent).toEqual({ email: 'a@b.c', password: 'pw' });
  });
});
