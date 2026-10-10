import { useCallback } from 'react';
import { useSearchParams } from 'react-router-dom';

/** Filter state stored in the URL query string, so filtered views can be bookmarked and shared. */
export function useUrlFilters<K extends string>(keys: readonly K[]) {
  const [params, setParams] = useSearchParams();
  const values = Object.fromEntries(keys.map((k) => [k, params.get(k) ?? ''])) as Record<K, string>;
  const page = Math.max(0, Number(params.get('page') ?? 0) || 0);

  const set = useCallback((key: K | 'page', value: string) => {
    setParams((prev) => {
      const next = new URLSearchParams(prev);
      if (value) next.set(key, value); else next.delete(key);
      if (key !== 'page') next.delete('page');
      return next;
    }, { replace: true });
  }, [setParams]);

  const clear = useCallback(() => setParams(new URLSearchParams(), { replace: true }), [setParams]);
  const active = keys.some((k) => values[k]);
  return { values, page, set, setPage: (p: number) => set('page', p ? String(p) : ''), clear, active };
}
