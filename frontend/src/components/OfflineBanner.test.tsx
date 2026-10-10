import { afterEach, describe, expect, it, vi } from 'vitest';
import { act, render, screen } from '@testing-library/react';
import { OfflineBanner } from './ui';

describe('OfflineBanner', () => {
  afterEach(() => vi.restoreAllMocks());

  it('appears when the connection drops and goes away when it returns', () => {
    const online = vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(true);
    render(<OfflineBanner />);
    expect(screen.queryByText(/You’re offline/)).not.toBeInTheDocument();
    online.mockReturnValue(false);
    act(() => { window.dispatchEvent(new Event('offline')); });
    expect(screen.getByText(/You’re offline/)).toBeInTheDocument();
    online.mockReturnValue(true);
    act(() => { window.dispatchEvent(new Event('online')); });
    expect(screen.queryByText(/You’re offline/)).not.toBeInTheDocument();
  });
});
